package local.seransate;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.regex.Pattern;

final class UpdateReleases {
    static final long MAX_APK_BYTES = 64L * 1024 * 1024;
    private static final long MAX_FEED_BYTES = 512L * 1024;
    private static final String REPOSITORY = "/IsoldeDiehebirling/serans";
    private static final String RELEASE_API = "/repos" + REPOSITORY + "/releases";
    private static final String FEED = "https://api.github.com" + RELEASE_API + "/latest";
    private static final Pattern VERSION = Pattern.compile("(0|[1-9][0-9]{0,8})(\\.(0|[1-9][0-9]{0,8})){2}");
    private static final Pattern SHA256 = Pattern.compile("sha256:[a-f0-9]{64}");
    private static final Pattern ASSET_PATH = Pattern.compile(Pattern.quote(RELEASE_API) + "/assets/[1-9][0-9]*");

    private UpdateReleases() {}

    static final class Offer {
        final String version;
        final long size;
        private final URL browserUrl;
        private final URL apiUrl;
        private final String digest;

        private Offer(String version, long size, URL browserUrl, URL apiUrl, String digest) {
            this.version = version;
            this.size = size;
            this.browserUrl = browserUrl;
            this.apiUrl = apiUrl;
            this.digest = digest;
        }
    }

    static final class NoAssetException extends IOException {}

    static final class InvalidAssetException extends IOException {}

    static Offer check(String installedVersion) throws IOException {
        HttpURLConnection connection = connect(new URL(FEED), false);
        try (InputStream input = connection.getInputStream();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            copy(input, output, MAX_FEED_BYTES, null);
            JSONObject release = new JSONObject(output.toString(StandardCharsets.UTF_8.name()));
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null;
            String tag = release.optString("tag_name");
            String latest = tag.startsWith("v") ? tag.substring(1) : tag;
            if (!VERSION.matcher(installedVersion).matches() || !VERSION.matcher(latest).matches()) {
                throw new IOException("Unrecognized release version");
            }
            if (compare(latest, installedVersion) <= 0) return null;
            return findOffer(release.optJSONArray("assets"), tag, latest);
        } catch (JSONException malformed) {
            throw new IOException("Unrecognized release metadata", malformed);
        } finally {
            connection.disconnect();
        }
    }

    private static Offer findOffer(JSONArray assets, String tag, String version) throws IOException {
        if (assets == null) throw new NoAssetException();
        String expected = "serans-ate-" + version + ".apk";
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name");
            if (!name.equalsIgnoreCase(expected)) continue;
            long size = asset.optLong("size", -1);
            if (size <= 0 || size > MAX_APK_BYTES) throw new InvalidAssetException();
            URL url = new URL(asset.optString("browser_download_url"));
            if (!trusted(url, true) || !url.getHost().equalsIgnoreCase("github.com")
                    || !url.getPath().equals(REPOSITORY + "/releases/download/" + tag + "/" + name)
                    || url.getQuery() != null) throw new InvalidAssetException();
            String digest = asset.optString("digest", "").toLowerCase(Locale.ROOT);
            if (!digest.isEmpty() && !"null".equals(digest) && !SHA256.matcher(digest).matches()) {
                throw new InvalidAssetException();
            }
            long assetId = asset.optLong("id", -1);
            URL api = assetId > 0 ? new URL("https://api.github.com" + RELEASE_API + "/assets/" + assetId) : null;
            return new Offer(version, size, url, api, SHA256.matcher(digest).matches() ? digest.substring(7) : "");
        }
        throw new NoAssetException();
    }

    static void download(Offer offer, File target) throws IOException {
        if (offer.apiUrl != null) {
            try {
                downloadFrom(offer, target, offer.apiUrl);
                return;
            } catch (InvalidAssetException invalid) {
                throw invalid;
            } catch (IOException unavailable) {
                if (Thread.currentThread().isInterrupted()) throw unavailable;
            }
        }
        downloadFrom(offer, target, offer.browserUrl);
    }

    private static void downloadFrom(Offer offer, File target, URL url) throws IOException {
        MessageDigest digest = sha256();
        HttpURLConnection connection = connect(url, true);
        String contentType = connection.getContentType();
        try (InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(target)) {
            if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("json")) {
                throw new IOException("Binary download unavailable");
            }
            long length = connection.getContentLengthLong();
            if (length >= 0 && length != offer.size) throw new InvalidAssetException();
            long downloaded = copy(input, output, offer.size, digest);
            if (downloaded != offer.size) throw new InvalidAssetException();
            if (!offer.digest.isEmpty() && !offer.digest.equals(hex(digest.digest()))) {
                throw new InvalidAssetException();
            }
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection connect(URL initial, boolean asset) throws IOException {
        URL next = initial;
        for (int hop = 0; hop < 5; hop++) {
            if (!trusted(next, asset)) throw new InvalidAssetException();
            HttpURLConnection connection = (HttpURLConnection) next.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(12_000);
            connection.setReadTimeout(20_000);
            connection.setRequestProperty("User-Agent", "SERANS-ATE-Updater");
            connection.setRequestProperty("Accept", asset ? "application/octet-stream" : "application/vnd.github+json");
            if ("api.github.com".equalsIgnoreCase(next.getHost())) {
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            }
            try {
                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK) return connection;
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("Missing redirect");
                    next = new URL(next, location);
                } else {
                    throw new IOException("HTTP " + status);
                }
            } catch (IOException failure) {
                connection.disconnect();
                throw failure;
            }
            connection.disconnect();
        }
        throw new IOException("Too many redirects");
    }

    private static boolean trusted(URL url, boolean asset) {
        if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null || url.getRef() != null
                || (url.getPort() != -1 && url.getPort() != 443)) return false;
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if (!asset) return "api.github.com".equals(host)
                && (RELEASE_API + "/latest").equalsIgnoreCase(url.getPath());
        return ("api.github.com".equals(host) && ASSET_PATH.matcher(url.getPath()).matches())
                || ("github.com".equals(host) && url.getPath().startsWith(REPOSITORY + "/releases/download/"))
                || "release-assets.githubusercontent.com".equals(host) || "objects.githubusercontent.com".equals(host);
    }

    private static long copy(InputStream input, OutputStream output, long limit, MessageDigest digest) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        long total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            total += count;
            if (total > limit) throw new InvalidAssetException();
            output.write(buffer, 0, count);
            if (digest != null) digest.update(buffer, 0, count);
        }
        return total;
    }

    private static int compare(String first, String second) {
        String[] left = first.split("\\.");
        String[] right = second.split("\\.");
        for (int i = 0; i < left.length; i++) {
            int comparison = Integer.compare(Integer.parseInt(left[i]), Integer.parseInt(right[i]));
            if (comparison != 0) return comparison;
        }
        return 0;
    }

    private static MessageDigest sha256() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException("SHA-256 unavailable", unavailable);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(Character.forDigit((value & 0xff) >>> 4, 16));
            result.append(Character.forDigit(value & 0xf, 16));
        }
        return result.toString();
    }
}
