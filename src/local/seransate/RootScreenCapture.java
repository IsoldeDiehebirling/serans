package local.seransate;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

final class RootScreenCapture {
    private static final int CAPTURE_TIMEOUT_MS = 30_000;
    private static final int MAX_PNG_BYTES = 32 * 1024 * 1024;
    private static final int MAX_SOURCE_EDGE = 8192;
    private static final String SHELL_CONTEXT = "u:r:shell:s0";
    private static final String SHELL_UID = "2000";
    private static final int UNRESTRICTED_CAPTURE = 45;
    private static final int SCREENSHOT_REJECTED = 46;
    private static final String CAPTURE_COMMAND =
            "if [ \"$(/system/bin/id -u)\" != " + SHELL_UID
                    + " ] || [ \"$(/system/bin/id -Z)\" != " + SHELL_CONTEXT
                    + " ]; then exit " + UNRESTRICTED_CAPTURE + "; fi; "
                    + "/system/bin/screencap -p || exit " + SCREENSHOT_REJECTED;

    private RootScreenCapture() {}

    static byte[] capture(Context context, AnalysisProvider.RequestScope request) throws IOException {
        request.check();
        File su = RootPrivacySession.findSu();
        if (su == null) {
            throw new IOException(context.getString(R.string.capture_root_missing));
        }
        byte[] png;
        try {
            png = capturePng(context, su, request);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            request.check();
            throw new IOException(context.getString(R.string.capture_root_interrupted), error);
        }
        request.check();
        return encodeFrame(context, png);
    }

    private static byte[] capturePng(Context context, File su, AnalysisProvider.RequestScope request)
            throws IOException, InterruptedException {
        Process process;
        try {
            // Root dispatches the process, but the system screenshot runs as Android shell.
            String captureAsShell = "exec '" + su.getAbsolutePath().replace("'", "'\\''") + "' -Z "
                    + SHELL_CONTEXT + " -d " + SHELL_UID + " -c '" + CAPTURE_COMMAND + "'";
            process = new ProcessBuilder(su.getAbsolutePath(), "-c", captureAsShell)
                    .redirectError(new File("/dev/null"))
                    .start();
        } catch (IOException error) {
            throw new IOException(context.getString(R.string.capture_root_start_failed), error);
        }
        long deadline = SystemClock.elapsedRealtime() + CAPTURE_TIMEOUT_MS;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (InputStream input = process.getInputStream()) {
            byte[] buffer = new byte[8192];
            while (SystemClock.elapsedRealtime() < deadline) {
                request.check();
                int available = input.available();
                if (available > 0) {
                    int read = input.read(buffer, 0, Math.min(available, buffer.length));
                    if (read > MAX_PNG_BYTES - output.size()) {
                        throw new IOException(context.getString(R.string.capture_root_frame_too_large));
                    }
                    if (read > 0) output.write(buffer, 0, read);
                } else if (process.waitFor(40, TimeUnit.MILLISECONDS) && input.available() == 0) {
                    int exitCode = process.exitValue();
                    if (exitCode == UNRESTRICTED_CAPTURE) {
                        throw new IOException(context.getString(R.string.capture_root_shell_unavailable));
                    }
                    if (exitCode == SCREENSHOT_REJECTED) {
                        throw new IOException(context.getString(R.string.capture_root_frame_rejected));
                    }
                    if (exitCode != 0) {
                        throw new IOException(context.getString(R.string.capture_root_failed));
                    }
                    return output.toByteArray();
                }
            }
            throw new IOException(context.getString(R.string.capture_root_timeout));
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static byte[] encodeFrame(Context context, byte[] png) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png, 0, png.length, options);
        int width = options.outWidth;
        int height = options.outHeight;
        if (!"image/png".equals(options.outMimeType) || width <= 0 || height <= 0
                || Math.max(width, height) > MAX_SOURCE_EDGE) {
            throw new IOException(context.getString(R.string.capture_root_frame_unavailable));
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(width, height) / options.inSampleSize > 2 * ScreenCaptureService.MAX_IMAGE_EDGE) {
            options.inSampleSize *= 2;
        }
        Bitmap decoded = BitmapFactory.decodeByteArray(png, 0, png.length, options);
        if (decoded == null) throw new IOException(context.getString(R.string.capture_root_decode_failed));
        Bitmap frame = decoded;
        try {
            float scale = Math.min(1f,
                    ScreenCaptureService.MAX_IMAGE_EDGE / (float) Math.max(decoded.getWidth(), decoded.getHeight()));
            if (scale < 1f) {
                frame = Bitmap.createScaledBitmap(decoded, Math.max(1, Math.round(decoded.getWidth() * scale)),
                        Math.max(1, Math.round(decoded.getHeight() * scale)), true);
            }
            width = frame.getWidth();
            height = frame.getHeight();
            int[] pixels = new int[width * height];
            frame.getPixels(pixels, 0, width, 0, 0, width, height);
            if (CaptureFrameVisibility.mostlyBlack(pixels)) {
                throw new IOException(ScreenCaptureService.OBSCURED_FRAME);
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!frame.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                throw new IOException(context.getString(R.string.capture_root_encode_failed));
            }
            return output.toByteArray();
        } finally {
            if (frame != decoded) frame.recycle();
            decoded.recycle();
        }
    }
}
