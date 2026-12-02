package local.captureprobe;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.SSLException;

final class AnalysisProvider {
    static final String DEFAULT_PROMPT = "请用简体中文概括当前屏幕，并说明最值得关注的信息。";
    static final String DASHSCOPE_ENDPOINT = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    private static final String STORE_NAME = "analysis_profile";
    private static final String VALUE_KEY = "encrypted_profile";
    private static final String KEY_ALIAS = "screen_analysis_profile_v1";
    private static final String USER_AGENT = "local.captureprobe/0.9 (Android)";
    private static final int GCM_IV_LENGTH = 12;
    private static final int MAX_JPEG_SIZE = 6 * 1024 * 1024;
    // 8 MB 音频经 Base64 膨胀约三分之一，留在多数兼容接口 10 MB 的请求体上限内。
    private static final int MAX_AUDIO_SIZE = 8 * 1024 * 1024;
    private static final int MAX_RESPONSE_SIZE = 512 * 1024;
    private static final int MAX_TOKEN_LIMIT = 8000;
    private static final int CONNECT_TIMEOUT_MS = 12000;
    private static final int READ_TIMEOUT_MS = 60000;

    private AnalysisProvider() {}

    static final class Profile {
        final String endpoint;
        final String model;
        final String apiKey;
        final String prompt;
        final boolean imageInput;
        final boolean audioInput;
        final int maxTokens;

        Profile(String endpoint, String model, String apiKey, String prompt,
                boolean imageInput, boolean audioInput, int maxTokens) {
            this.endpoint = endpoint.trim();
            this.model = model.trim();
            this.apiKey = apiKey.trim();
            this.prompt = prompt.trim().isEmpty() ? DEFAULT_PROMPT : prompt;
            this.imageInput = imageInput;
            this.audioInput = audioInput;
            // 0 表示请求里不下发 max_tokens，负数没有意义；过大的上限接口侧会直接拒绝。
            this.maxTokens = Math.max(0, Math.min(maxTokens, MAX_TOKEN_LIMIT));
        }
    }

    static synchronized Profile load(Context context) throws IOException {
        String encoded = storage(context).getString(VALUE_KEY, null);
        if (encoded == null) {
            return new Profile(DASHSCOPE_ENDPOINT, "", "", DEFAULT_PROMPT, true, false, 0);
        }

        try {
            byte[] stored = Base64.decode(encoded, Base64.NO_WRAP);
            if (stored.length <= GCM_IV_LENGTH) {
                throw new GeneralSecurityException();
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, storedKey(false),
                    new GCMParameterSpec(128, stored, 0, GCM_IV_LENGTH));
            byte[] unsealed = cipher.doFinal(stored, GCM_IV_LENGTH, stored.length - GCM_IV_LENGTH);
            JSONObject profile = new JSONObject(new String(unsealed, StandardCharsets.UTF_8));
            return new Profile(profile.getString("endpoint"), profile.getString("model"),
                    profile.getString("apiKey"), profile.getString("prompt"),
                    profile.optBoolean("imageInput", true),
                    profile.optBoolean("audioInput", false),
                    profile.optInt("maxTokens", 0));
        } catch (GeneralSecurityException | JSONException | IllegalArgumentException | IOException ex) {
            throw new IOException("无法读取本机保存的接口配置，请重新填写并保存。");
        }
    }

    static synchronized void save(Context context, Profile profile) throws IOException {
        validate(profile);
        try {
            JSONObject data = new JSONObject()
                    .put("endpoint", profile.endpoint)
                    .put("model", profile.model)
                    .put("apiKey", profile.apiKey)
                    .put("prompt", profile.prompt)
                    .put("imageInput", profile.imageInput)
                    .put("audioInput", profile.audioInput)
                    .put("maxTokens", profile.maxTokens);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, storedKey(true));
            byte[] iv = cipher.getIV();
            if (iv.length != GCM_IV_LENGTH) {
                throw new GeneralSecurityException();
            }
            byte[] sealed = cipher.doFinal(data.toString().getBytes(StandardCharsets.UTF_8));
            byte[] stored = new byte[iv.length + sealed.length];
            System.arraycopy(iv, 0, stored, 0, iv.length);
            System.arraycopy(sealed, 0, stored, iv.length, sealed.length);
            String encoded = Base64.encodeToString(stored, Base64.NO_WRAP);
            if (!storage(context).edit().putString(VALUE_KEY, encoded).commit()) {
                throw new IOException();
            }
        } catch (GeneralSecurityException | JSONException | IOException ex) {
            throw new IOException("无法加密保存接口配置，请稍后再试。");
        }
    }

    static String analyze(Profile profile, byte[] jpeg, RequestScope scope) throws IOException {
        if (!profile.imageInput) {
            throw new RequestError("当前模型没有开启图片输入。");
        }
        URL target = validate(profile);
        if (jpeg == null || jpeg.length == 0) {
            throw new RequestError("未能获取屏幕画面。");
        }
        if (jpeg.length > MAX_JPEG_SIZE) {
            throw new RequestError("屏幕图片过大，请重新获取画面。");
        }

        byte[] request;
        try {
            // Base64 只编码一次，重试时直接复用同一份请求体。
            request = imageRequestBody(profile, jpeg);
        } catch (JSONException ex) {
            throw new IOException("无法组装模型请求，请稍后再试。");
        }
        return request(target, profile, request, scope);
    }

    static String transcribe(Profile profile, byte[] wav, RequestScope scope) throws IOException {
        if (!profile.audioInput) {
            throw new RequestError("当前模型没有开启音频输入。");
        }
        URL target = validate(profile);
        if (wav == null || wav.length == 0) {
            throw new RequestError("没有录到声音。");
        }
        if (wav.length > MAX_AUDIO_SIZE) {
            throw new RequestError("声音文件过大，请缩短时长。");
        }

        byte[] request;
        try {
            request = audioRequestBody(profile, wav, target);
        } catch (JSONException ex) {
            throw new IOException("无法组装模型请求，请稍后再试。");
        }
        return request(target, profile, request, scope);
    }

    static String transcribeChunk(Profile profile, byte[] wav, String context, RequestScope scope) throws IOException {
        if (!profile.audioInput) {
            throw new RequestError("当前模型没有开启音频输入。");
        }
        URL target = validate(profile);
        if (wav == null || wav.length == 0) {
            throw new RequestError("没有录到声音。");
        }
        if (wav.length > MAX_AUDIO_SIZE) {
            throw new RequestError("这一段声音过大。");
        }
        byte[] request;
        try {
            request = audioRequestBody(profile, wav, target, chunkInstruction(context));
        } catch (JSONException ex) {
            throw new IOException("无法组装模型请求，请稍后再试。");
        }
        return request(target, profile, request, scope);
    }

    private static String chunkInstruction(String context) {
        StringBuilder text = new StringBuilder();
        if (context != null && !context.trim().isEmpty()) {
            text.append("已转写的前文（仅供衔接，不要重复输出）：\n")
                    .append(context.trim()).append("\n\n");
        }
        text.append("把这段音频里的语音转写并翻译成简体中文，只输出这一段新增的字幕文本，")
                .append("不要重复前文，不要解释，不要加引号。");
        return text.toString();
    }

    static final class RequestScope {
        private volatile boolean cancelled;
        private HttpURLConnection connection;

        boolean isCancelled() {
            return cancelled;
        }

        synchronized void attach(HttpURLConnection next) throws IOException {
            check();
            connection = next;
        }

        synchronized void detach(HttpURLConnection previous) {
            if (connection == previous) {
                connection = null;
            }
        }

        void check() throws RequestError {
            if (cancelled || Thread.currentThread().isInterrupted()) {
                throw new RequestError("请求已取消。");
            }
        }

        void cancel() {
            HttpURLConnection active;
            synchronized (this) {
                cancelled = true;
                active = connection;
            }
            if (active != null) {
                active.disconnect();
            }
        }
    }

    private static String request(URL target, Profile profile, byte[] body, RequestScope scope)
            throws IOException {
        try {
            return requestOnce(target, profile, body, scope);
        } catch (RequestError ex) {
            throw ex;
        } catch (SocketTimeoutException ex) {
            throw new IOException("模型请求超时，请稍后再试。");
        } catch (SSLException ex) {
            throw new IOException("无法验证接口的 HTTPS 连接，请检查服务地址。");
        } catch (JSONException ex) {
            throw new IOException("接口返回的格式与 Chat Completions 不兼容。");
        } catch (IOException | RuntimeException ex) {
            scope.check();
            throw new IOException("无法连接模型接口，请检查网络和服务地址。");
        }
    }

    private static String requestOnce(URL target, Profile profile, byte[] request, RequestScope scope)
            throws IOException, JSONException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) ("http".equals(target.getProtocol())
                    ? target.openConnection(Proxy.NO_PROXY) : target.openConnection());
            scope.attach(connection);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Accept-Encoding", "gzip");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            if (!profile.apiKey.isEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer " + profile.apiKey);
            }
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(request.length);
            scope.check();
            try (OutputStream output = connection.getOutputStream()) {
                scope.check();
                output.write(request);
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new RequestError(httpError(status));
            }
            try (InputStream raw = connection.getInputStream();
                    InputStream body = decodedBody(connection, raw)) {
                String text = responseText(readResponse(body));
                scope.check();
                return text;
            }
        } finally {
            if (connection != null) {
                scope.detach(connection);
                connection.disconnect();
            }
        }
    }

    private static InputStream decodedBody(HttpURLConnection connection, InputStream raw)
            throws IOException {
        String encoding = connection.getHeaderField("Content-Encoding");
        if (encoding != null && encoding.toLowerCase(Locale.US).contains("gzip")) {
            return new GZIPInputStream(raw);
        }
        return raw;
    }

    private static SharedPreferences storage(Context context) {
        return context.getSharedPreferences(STORE_NAME, Context.MODE_PRIVATE);
    }

    private static SecretKey storedKey(boolean create) throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        SecretKey key = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        if (key != null) {
            return key;
        }
        if (!create) {
            throw new GeneralSecurityException();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    private static URL validate(Profile profile) throws RequestError {
        if (profile.endpoint.isEmpty()) {
            throw new RequestError("请填写接口地址。");
        }
        if (profile.model.isEmpty()) {
            throw new RequestError("请填写模型名称。");
        }
        if (profile.endpoint.length() > 4096 || profile.model.length() > 512
                || profile.apiKey.length() > 4096 || profile.prompt.length() > 8000) {
            throw new RequestError("接口配置过长，请缩短后再试。");
        }
        if (profile.apiKey.indexOf('\r') >= 0 || profile.apiKey.indexOf('\n') >= 0) {
            throw new RequestError("API 密钥不能包含换行。");
        }

        try {
            URI uri = new URI(profile.endpoint);
            String host = uri.getHost();
            if (host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                    || uri.getPort() == 0 || uri.getPort() > 65535) {
                throw new RequestError("请输入有效的接口地址。");
            }
            boolean https = "https".equalsIgnoreCase(uri.getScheme());
            boolean loopbackHttp = "http".equalsIgnoreCase(uri.getScheme())
                    && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));
            if (!https && !loopbackHttp) {
                throw new RequestError("接口地址需要使用 HTTPS。");
            }
            String path = uri.getRawPath();
            if (path.isEmpty() || "/".equals(path)) {
                path = isDashScopeHost(host) ? "/compatible-mode/v1/chat/completions"
                        : "/v1/chat/completions";
            } else if (path.endsWith("/v1/")) {
                path += "chat/completions";
            } else if (path.endsWith("/v1")) {
                path += "/chat/completions";
            }
            String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
            return new URL((https ? "https://" : "http://") + uri.getRawAuthority() + path + query);
        } catch (URISyntaxException | java.net.MalformedURLException ex) {
            throw new RequestError("请输入有效的接口地址。");
        }
    }

    private static boolean isDashScopeHost(String host) {
        String domain = host.toLowerCase(Locale.ROOT);
        return "dashscope.aliyuncs.com".equals(domain)
                || "dashscope-intl.aliyuncs.com".equals(domain)
                || "dashscope-us.aliyuncs.com".equals(domain)
                || domain.endsWith(".maas.aliyuncs.com");
    }

    private static byte[] imageRequestBody(Profile profile, byte[] jpeg) throws JSONException {
        String imageUrl = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP);
        JSONArray content = new JSONArray()
                .put(new JSONObject().put("type", "text").put("text", profile.prompt))
                .put(new JSONObject().put("type", "image_url")
                        .put("image_url", new JSONObject().put("url", imageUrl)));
        return requestBody(profile, content);
    }

    private static byte[] audioRequestBody(Profile profile, byte[] wav, URL target) throws JSONException {
        // 听音这条路径的产出必须是中文：先转写，再翻译，最后按用户提示整理。
        return audioRequestBody(profile, wav, target,
                "把这段音频里的语音转写出来并翻译成简体中文，"
                        + "已经是中文的直接整理成通顺的文字。只输出结果，不要复述这段要求。\n\n"
                        + profile.prompt);
    }

    private static byte[] audioRequestBody(Profile profile, byte[] wav, URL target, String instruction)
            throws JSONException {
        String audio = Base64.encodeToString(wav, Base64.NO_WRAP);
        if (isDashScopeHost(target.getHost())) {
            audio = "data:audio/wav;base64," + audio;
        }
        JSONArray content = new JSONArray()
                .put(new JSONObject().put("type", "text").put("text", instruction))
                .put(new JSONObject().put("type", "input_audio")
                        .put("input_audio", new JSONObject()
                                .put("data", audio)
                                .put("format", "wav")));
        return requestBody(profile, content);
    }

    // 图片和音频只有 content 的形状不同，请求结构与重试前的组装共用一份，避免两条路径行为走偏。
    private static byte[] requestBody(Profile profile, JSONArray content) throws JSONException {
        JSONArray messages = new JSONArray()
                .put(new JSONObject().put("role", "user").put("content", content));
        JSONObject body = new JSONObject().put("model", profile.model)
                .put("messages", messages).put("stream", false);
        if (profile.maxTokens > 0) {
            // max_tokens 为 0 时接口会视为非法值，未配置就不下发这个键。
            body.put("max_tokens", profile.maxTokens);
        }
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String readResponse(InputStream response) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = response.read(chunk)) != -1) {
            if (body.size() + read > MAX_RESPONSE_SIZE) {
                throw new RequestError("模型返回内容过长，请缩短分析提示。");
            }
            body.write(chunk, 0, read);
        }
        return new String(body.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String responseText(String body) throws JSONException, RequestError {
        JSONObject payload = new JSONObject(body);
        JSONArray choices = payload.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new RequestError("模型没有返回分析结果，请稍后再试。");
        }
        JSONObject choice = choices.optJSONObject(0);
        JSONObject message = choice == null ? null : choice.optJSONObject("message");
        if (message == null) {
            throw new RequestError("模型返回的结果缺少内容，请稍后再试或更换模型。");
        }
        Object content = message.opt("content");
        String result = content instanceof String ? ((String) content).trim() : "";
        if (content instanceof JSONArray) {
            JSONArray parts = (JSONArray) content;
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < parts.length(); index++) {
                JSONObject part = parts.optJSONObject(index);
                if (part != null && "text".equals(part.optString("type")) && part.opt("text") instanceof String) {
                    text.append(part.getString("text"));
                }
            }
            result = text.toString().trim();
        }
        if (result.isEmpty() && message.opt("refusal") instanceof String) {
            result = message.getString("refusal").trim();
        }
        if (result.isEmpty()) {
            throw new RequestError("模型返回了空的分析内容，请稍后再试或更换模型。");
        }
        return result;
    }

    private static String httpError(int status) {
        String message;
        switch (status) {
            case 400:
                message = "接口拒绝了请求（400），请确认模型支持该输入类型。";
                break;
            case 401:
            case 403:
                message = "接口认证失败（" + status + "），请检查 API 密钥和权限。";
                break;
            case 404:
                message = "接口或模型不存在（404），请检查服务地址和模型名称。";
                break;
            case 408:
                message = "接口处理请求超时（408），请稍后再试。";
                break;
            case 413:
                message = "输入超出接口大小限制（413）。";
                break;
            case 429:
                message = "接口暂时限流或配额不足（429），请稍后再试。";
                break;
            default:
                if (status >= 500 && status <= 599) {
                    message = "模型服务暂时不可用（" + status + "），请稍后再试。";
                } else if (status >= 300 && status < 400) {
                    message = "接口返回重定向，请填写最终的接口地址。";
                } else {
                    message = "模型接口请求失败（" + status + "）。";
                }
        }
        return message;
    }

    private static final class RequestError extends IOException {
        private static final long serialVersionUID = 1L;
        RequestError(String message) {
            super(message);
        }
    }
}
