package local.seransate;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.system.ErrnoException;
import android.system.Os;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class AppUpdates {
    private static final int OPEN_APK = 35;
    private static final int INSTALL_PERMISSION = 37;

    private final Activity activity;
    private final Runnable changed;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final File verifiedFile;
    private final String installedVersion;
    private final long installedCode;
    private final String installedFingerprint;
    private volatile String snapshot;
    private String status = "idle";
    private String readyVersion = "";
    private boolean permissionPending;
    private UpdateReleases.Offer offer;

    AppUpdates(Activity activity, Runnable changed, String version, long code, String fingerprint,
            Bundle savedState) {
        this.activity = activity;
        this.changed = changed;
        installedVersion = version == null ? "" : version;
        installedCode = code;
        installedFingerprint = fingerprint;
        verifiedFile = UpdateFileProvider.apk(activity);
        if (savedState != null) {
            String pending = savedState.getString("appUpdateExternal", "idle");
            permissionPending = savedState.getBoolean("appUpdatePermissionPending");
            if ("selecting".equals(pending) || "installing".equals(pending)
                    || "permission_required".equals(pending)) status = pending;
        }
        writeSnapshot();
    }

    void restore() {
        if (!"idle".equals(status) || !verifiedFile.isFile()) return;
        change("verifying");
        worker.execute(() -> {
            PackageInfo archive = inspect(verifiedFile);
            post(() -> {
                if (archive == null) {
                    clearReady();
                    change("idle");
                } else {
                    readyVersion = archive.versionName;
                    change("ready");
                }
            });
        });
    }

    void save(Bundle state) {
        state.putString("appUpdateExternal", status);
        state.putBoolean("appUpdatePermissionPending", permissionPending);
    }

    String snapshot() {
        return snapshot;
    }

    void check() {
        if (busy()) return;
        change("checking");
        worker.execute(() -> {
            try {
                UpdateReleases.Offer next = UpdateReleases.check(installedVersion);
                post(() -> {
                    offer = next;
                    change(next == null ? "current" : "available");
                });
            } catch (UpdateReleases.NoAssetException unavailable) {
                checkFailed("no_asset");
            } catch (IOException unavailable) {
                checkFailed("network_error");
            }
        });
    }

    void download() {
        if (busy() || offer == null) return;
        UpdateReleases.Offer requested = offer;
        change("downloading");
        worker.execute(() -> stage(null, requested));
    }

    void chooseFile() {
        if (busy()) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents", "primary:Download"));
        change("selecting");
        launch(intent, OPEN_APK, "reading_error");
    }

    void install() {
        if (busy() || readyVersion.isEmpty()) return;
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            permissionPending = true;
            change("permission_required");
            launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.fromParts("package", activity.getPackageName(), null)),
                    INSTALL_PERMISSION, "installer_error");
            return;
        }
        change("verifying");
        worker.execute(() -> {
            PackageInfo archive = inspect(verifiedFile);
            post(() -> {
                if (archive == null) {
                    clearReady();
                    change("invalid_apk");
                    return;
                }
                Uri uri = UpdateFileProvider.uri(activity);
                Intent intent = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, UpdateFileProvider.APK_TYPE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri(activity.getString(R.string.app_update_package_label), uri));
                change("installing");
                try {
                    activity.startActivity(intent);
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    change("installer_error");
                }
            });
        });
    }

    boolean onResult(int request, int result, Intent data) {
        if (request == OPEN_APK) {
            Uri source = data == null ? null : data.getData();
            if (result != Activity.RESULT_OK || source == null) {
                restoreAfterExternal("cancelled");
            } else if (!"content".equals(source.getScheme())) {
                restoreAfterExternal("reading_error");
            } else {
                change("verifying");
                worker.execute(() -> stage(source, null));
            }
        } else if (request == INSTALL_PERMISSION) {
            permissionPending = false;
            restoreAfterExternal(activity.getPackageManager().canRequestPackageInstalls()
                    ? "ready" : "permission_required");
        } else {
            return false;
        }
        return true;
    }

    void resumed() {
        if ("installing".equals(status)) restoreAfterExternal("ready");
    }

    void close() {
        worker.shutdownNow();
    }

    private void restoreAfterExternal(String nextStatus) {
        if (!readyVersion.isEmpty() || !verifiedFile.isFile()) {
            change(nextStatus);
            return;
        }
        change("verifying");
        worker.execute(() -> {
            PackageInfo archive = inspect(verifiedFile);
            post(() -> {
                if (archive == null) {
                    clearReady();
                    change("invalid_apk");
                } else {
                    readyVersion = archive.versionName;
                    change(nextStatus);
                }
            });
        });
    }

    private void stage(Uri source, UpdateReleases.Offer requested) {
        File temp = null;
        try {
            temp = File.createTempFile("serans-update-", ".apk", activity.getCacheDir());
            if (requested == null) {
                copyLocal(source, temp);
            } else {
                UpdateReleases.download(requested, temp);
                post(() -> change("verifying"));
            }
            PackageInfo archive = inspect(temp);
            if (archive == null || (requested != null && !requested.version.equals(archive.versionName))) {
                post(() -> change("invalid_apk"));
                return;
            }
            File staged = temp;
            temp = null;
            activity.runOnUiThread(() -> promote(staged, archive.versionName));
        } catch (UpdateReleases.InvalidAssetException invalid) {
            post(() -> change("invalid_apk"));
        } catch (IOException | SecurityException failure) {
            post(() -> change(requested == null ? "reading_error" : "network_error"));
        } finally {
            if (temp != null) temp.delete();
        }
    }

    private void copyLocal(Uri source, File temp) throws IOException {
        try (InputStream input = activity.getContentResolver().openInputStream(source);
                FileOutputStream output = new FileOutputStream(temp)) {
            if (input == null) throw new IOException("No document stream");
            byte[] buffer = new byte[32768];
            long size = 0;
            for (int count; (count = input.read(buffer)) != -1;) {
                size += count;
                if (size > UpdateReleases.MAX_APK_BYTES || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Update document is too large or interrupted");
                }
                output.write(buffer, 0, count);
            }
        }
    }

    private PackageInfo inspect(File apk) {
        if (!apk.isFile() || apk.length() == 0 || apk.length() > UpdateReleases.MAX_APK_BYTES
                || installedCode <= 0 || installedFingerprint.isEmpty()) return null;
        try {
            PackageInfo archive = activity.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            if (archive != null && activity.getPackageName().equals(archive.packageName)
                    && archive.getLongVersionCode() > installedCode
                    && archive.versionName != null && !archive.versionName.isEmpty()
                    && installedFingerprint.equals(ReleaseIdentity.fingerprints(archive))) return archive;
        } catch (RuntimeException malformed) {
            // PackageManager can reject malformed archives before returning package metadata.
        }
        return null;
    }

    private void promote(File staged, String version) {
        try {
            if (activity.isDestroyed()) return;
            Os.rename(staged.getAbsolutePath(), verifiedFile.getAbsolutePath());
            readyVersion = version;
            change("ready");
        } catch (ErrnoException failure) {
            change("reading_error");
        } finally {
            staged.delete();
        }
    }

    private void clearReady() {
        verifiedFile.delete();
        readyVersion = "";
    }

    private void launch(Intent intent, int request, String failure) {
        try {
            activity.startActivityForResult(intent, request);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            if (request == INSTALL_PERMISSION) permissionPending = false;
            change(failure);
        }
    }

    private void checkFailed(String failure) {
        post(() -> {
            offer = null;
            change(failure);
        });
    }

    private void post(Runnable task) {
        activity.runOnUiThread(() -> {
            if (!activity.isDestroyed()) task.run();
        });
    }

    private boolean busy() {
        return permissionPending || "checking".equals(status) || "selecting".equals(status) || "downloading".equals(status)
                || "verifying".equals(status) || "installing".equals(status);
    }

    private void change(String next) {
        status = next;
        writeSnapshot();
        changed.run();
    }

    private void writeSnapshot() {
        try {
            JSONObject result = new JSONObject();
            result.put("status", status);
            result.put("installedVersion", installedVersion);
            boolean showOffer = offer != null && ("available".equals(status) || "downloading".equals(status));
            result.put("version", showOffer ? offer.version : readyVersion);
            result.put("size", showOffer ? offer.size : 0);
            result.put("canInstall", !readyVersion.isEmpty() && !busy());
            snapshot = result.toString();
        } catch (JSONException impossible) {
            snapshot = "{}";
        }
    }
}
