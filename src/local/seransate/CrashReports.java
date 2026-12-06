package local.seransate;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Looper;
import android.os.Process;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Keeps the most recent Java crash without serializing exception text or raw stack frames. */
final class CrashReports {
    private static final int SCHEMA = 1;
    private static final int MAX_BYTES = 4096;
    private static final int MAX_FRAMES = 8;
    private static final int MAX_INSPECTED_FRAMES = 96;
    private static final int MAX_LINE = 20_000;
    private static final String REPORT_FILE = "last-crash.json";
    private static final String SEEN_FILE = "last-crash-seen";
    private static final Object ACK_LOCK = new Object();
    private static boolean installed;

    private CrashReports() {}

    static synchronized void install(Context context) {
        if (installed) return;
        File directory = context.getNoBackupFilesDir();
        if (directory == null) return;
        File target = new File(directory, REPORT_FILE);
        long appVersionCode = getVersionCode(context);
        Thread main = Looper.getMainLooper().getThread();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            private boolean captured;

            @Override
            public void uncaughtException(Thread thread, Throwable failure) {
                try {
                    captureOnce(thread, failure);
                } catch (Throwable ignored) {
                    // Keep Android's crash handling even if storage cannot be written.
                } finally {
                    if (previous != null) {
                        previous.uncaughtException(thread, failure);
                    } else {
                        Process.killProcess(Process.myPid());
                    }
                }
            }

            private synchronized void captureOnce(Thread thread, Throwable failure) throws IOException {
                if (captured) return;
                captured = true;
                List<Frame> frames = new ArrayList<>(MAX_FRAMES);
                StackTraceElement[] stack = failure.getStackTrace();
                for (int index = 0; index < Math.min(stack.length, MAX_INSPECTED_FRAMES); index++) {
                    StackTraceElement frame = stack[index];
                    Component component = Component.forClass(frame.getClassName());
                    int line = frame.getLineNumber();
                    if (component == null || line < 1 || line > MAX_LINE) continue;
                    frames.add(new Frame(component, line));
                    if (frames.size() == MAX_FRAMES) break;
                }
                Record record = new Record(UUID.randomUUID().toString(), System.currentTimeMillis(),
                        Kind.of(failure), thread == main, Build.VERSION.SDK_INT, appVersionCode, frames, true);
                write(target, record.toJson().toString());
            }
        });
        installed = true;
    }

    static Record read(Context context) {
        File directory = context.getNoBackupFilesDir();
        if (directory == null) return null;
        try {
            String stored = readSmallFile(new File(directory, REPORT_FILE));
            if (stored == null) return null;
            JSONObject json = new JSONObject(stored);
            String id = json.optString("id");
            Kind kind = Kind.fromName(json.optString("kind"));
            long at = json.optLong("at");
            if (json.optInt("schema") != SCHEMA || !isReportId(id) || kind == null || at <= 0) return null;

            List<Frame> frames = new ArrayList<>(MAX_FRAMES);
            JSONArray source = json.optJSONArray("frames");
            if (source != null) {
                for (int index = 0; index < Math.min(source.length(), MAX_FRAMES); index++) {
                    JSONObject item = source.optJSONObject(index);
                    if (item == null) continue;
                    Component component = Component.fromName(item.optString("component"));
                    int line = item.optInt("line");
                    if (component != null && line >= 1 && line <= MAX_LINE) frames.add(new Frame(component, line));
                }
            }
            String seen = readSmallFile(new File(directory, SEEN_FILE));
            return new Record(id, at, kind, json.optBoolean("mainThread"),
                    Math.max(0, json.optInt("sdk")), Math.max(0L, json.optLong("versionCode")), frames, !id.equals(seen));
        } catch (IOException | JSONException error) {
            return null;
        }
    }

    static boolean markSeen(Context context, String id) {
        synchronized (ACK_LOCK) {
            Record current = read(context);
            if (current == null || !current.id.equals(id)) return false;
            if (!current.isUnread()) return true;
            try {
                File seen = new File(context.getNoBackupFilesDir(), SEEN_FILE);
                write(seen, current.id);
                return current.id.equals(readSmallFile(seen));
            } catch (IOException error) {
                return false;
            }
        }
    }

    private static long getVersionCode(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException error) {
            return 0L;
        }
    }

    private static boolean isReportId(String id) {
        return id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    private static String readSmallFile(File source) throws IOException {
        // Do not open through AtomicFile: its read recovery could delete a concurrent crash write.
        if (!source.isFile()) return null;
        try (FileInputStream stream = new FileInputStream(source)) {
            ByteArrayOutputStream contents = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (contents.size() + count > MAX_BYTES) return null;
                contents.write(buffer, 0, count);
            }
            return new String(contents.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void write(File target, String contents) throws IOException {
        byte[] bytes = contents.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IOException("Crash record exceeds its bound");
        AtomicFile file = new AtomicFile(target);
        FileOutputStream stream = file.startWrite();
        try {
            stream.write(bytes);
            file.finishWrite(stream);
        } catch (IOException | RuntimeException error) {
            file.failWrite(stream);
            throw error;
        }
    }

    static final class Record {
        final String id;
        private final long at;
        private final Kind kind;
        private final boolean mainThread;
        private final int sdk;
        private final long versionCode;
        private final List<Frame> frames;
        private final boolean unread;

        private Record(String id, long at, Kind kind, boolean mainThread, int sdk, long versionCode,
                List<Frame> frames, boolean unread) {
            this.id = id;
            this.at = at;
            this.kind = kind;
            this.mainThread = mainThread;
            this.sdk = sdk;
            this.versionCode = versionCode;
            this.frames = frames;
            this.unread = unread;
        }

        boolean isUnread() {
            return unread;
        }

        JSONObject toJson() {
            JSONObject result = new JSONObject();
            try {
                JSONArray encodedFrames = new JSONArray();
                for (Frame frame : frames) {
                    encodedFrames.put(new JSONObject().put("component", frame.component.name()).put("line", frame.line));
                }
                result.put("schema", SCHEMA).put("id", id).put("at", at).put("kind", kind.name())
                        .put("mainThread", mainThread).put("sdk", sdk).put("versionCode", versionCode)
                        .put("frames", encodedFrames);
            } catch (JSONException impossible) {
                throw new IllegalStateException(impossible);
            }
            return result;
        }
    }

    private static final class Frame {
        final Component component;
        final int line;

        Frame(Component component, int line) {
            this.component = component;
            this.line = line;
        }
    }

    private enum Component {
        ACTIVITY("ProbeActivity", "ProbeActivity$ShellBridge", "SplashActivity"),
        OVERLAY("ProbeActivity$FloatingCard", "ProbeActivity$FloatingCard$CardAccessibility", "FloatingIsland"),
        CAPTURE("ScreenCaptureService"),
        ANALYSIS("AnalysisProvider"),
        BACKEND("PrivacyBackendController", "WirelessBackend", "RootBackend", "ShizukuBackend", "RootPrivacyInstrumentation"),
        STORAGE("AnalysisHistory", "SubtitleStore", "WorkspaceAccess"),
        APP("CrashReportingApplication");

        private static final String PACKAGE = "local.seransate.";
        private final String[] classes;

        Component(String... classes) {
            this.classes = classes;
        }

        static Component forClass(String candidate) {
            if (!candidate.startsWith(PACKAGE)) return null;
            String relative = candidate.substring(PACKAGE.length());
            for (Component component : values()) {
                for (String name : component.classes) {
                    if (name.equals(relative)) return component;
                }
            }
            return null;
        }

        static Component fromName(String value) {
            for (Component component : values()) {
                if (component.name().equals(value)) return component;
            }
            return null;
        }
    }

    private enum Kind {
        OUT_OF_MEMORY, STACK_OVERFLOW, SECURITY, INVALID_STATE, INVALID_ARGUMENT, NULL_REFERENCE,
        IO, LINKAGE, RUNTIME, ERROR, OTHER;

        static Kind of(Throwable failure) {
            if (failure instanceof OutOfMemoryError) return OUT_OF_MEMORY;
            if (failure instanceof StackOverflowError) return STACK_OVERFLOW;
            if (failure instanceof SecurityException) return SECURITY;
            if (failure instanceof IllegalStateException) return INVALID_STATE;
            if (failure instanceof IllegalArgumentException) return INVALID_ARGUMENT;
            if (failure instanceof NullPointerException) return NULL_REFERENCE;
            if (failure instanceof IOException) return IO;
            if (failure instanceof LinkageError) return LINKAGE;
            if (failure instanceof RuntimeException) return RUNTIME;
            return failure instanceof Error ? ERROR : OTHER;
        }

        static Kind fromName(String value) {
            for (Kind kind : values()) {
                if (kind.name().equals(value)) return kind;
            }
            return null;
        }
    }
}
