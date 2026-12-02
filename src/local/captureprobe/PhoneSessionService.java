package local.captureprobe;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shizuku UserService for relaunching this package in a scoped test session. */
public final class PhoneSessionService extends Binder {
    public static final String DESCRIPTOR = "local.captureprobe.PhoneSessionService";
    public static final int TRANSACTION_START = IBinder.FIRST_CALL_TRANSACTION;
    public static final int TRANSACTION_DESTROY = 16777115; // Shizuku UserService lifecycle.

    private static final String PACKAGE_NAME = "local.captureprobe";
    private static final String ACTIVITY = PACKAGE_NAME + "/.ProbeActivity";
    private static final String INSTRUMENTATION = PACKAGE_NAME + "/.ProbeInstrumentation";
    private static final String TAG = "PhonePrivacySession";
    private static final String AM = "/system/bin/am";
    private static final int SHELL_UID = 2000;
    private static final int PER_USER_RANGE = 100_000;
    private static final int MAX_COMMAND_OUTPUT = 65_536;

    private final int appUid;
    private final String user;
    private final AtomicBoolean launching = new AtomicBoolean();

    public PhoneSessionService(Context context) {
        if (!PACKAGE_NAME.equals(context.getPackageName())) {
            throw new IllegalArgumentException("Unexpected package context");
        }
        appUid = context.getApplicationInfo().uid;
        if (appUid % PER_USER_RANGE < 10_000) {
            throw new IllegalArgumentException("Unexpected application UID");
        }
        user = Integer.toString(appUid / PER_USER_RANGE);
        attachInterface(null, DESCRIPTOR);
    }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == TRANSACTION_START) {
            if (Binder.getCallingUid() != appUid) {
                throw new SecurityException("Only the owning application can start its privacy session");
            }
            data.enforceInterface(DESCRIPTOR);
            if (data.dataAvail() != 0 || reply == null) {
                throw new IllegalArgumentException("This request accepts no parameters");
            }
            boolean queued = launching.compareAndSet(false, true);
            reply.writeNoException();
            reply.writeInt(queued ? 1 : 0);
            if (queued) {
                new Thread(this::launch, "PrivacySessionLauncher").start();
            }
            return true;
        }
        if (code == TRANSACTION_DESTROY) {
            int caller = Binder.getCallingUid();
            if (caller != appUid && caller != SHELL_UID && caller != 0) {
                throw new SecurityException("Unexpected service controller");
            }
            if (reply != null) {
                reply.writeNoException();
            }
            if (!launching.get()) {
                exitAfterReply();
            }
            return true;
        }
        return super.onTransact(code, data, reply, flags);
    }

    private void launch() {
        // The caller is replaced by instrumentation. Give its Binder reply time to arrive.
        SystemClock.sleep(350);
        try {
            String session = UUID.randomUUID().toString().replace("-", "");
            run(4, AM, "force-stop", "--user", user, PACKAGE_NAME);
            run(5, AM, "instrument", "--user", user, "--no-hidden-api-checks",
                    "-e", "privacySession", session, INSTRUMENTATION);
            String process = waitUntilReady(session);
            String status = open("skip");
            if (!status.contains("Status: ok") || !isRunning(process)) {
                throw new IOException("The verified app process did not open");
            }
            Log.i(TAG, "Privacy session opened");
        } catch (IOException | InterruptedException | RuntimeException error) {
            Log.w(TAG, "Privacy session could not be opened", error);
            try {
                open("phone-session-failed");
            } catch (IOException | InterruptedException | RuntimeException ignored) {
                Log.w(TAG, "Could not reopen the setup activity");
            }
        } finally {
            launching.set(false);
            System.exit(0);
        }
    }

    private String waitUntilReady(String session) throws IOException, InterruptedException {
        long deadline = SystemClock.elapsedRealtime() + 12_000;
        do {
            for (String pid : processes()) {
                if (!pid.matches("[0-9]+")) {
                    continue;
                }
                String log = run(3, "/system/bin/logcat", "-d", "-t", "100", "--pid=" + pid,
                        "-s", "PrivacySession:I");
                if (log.contains("unavailable " + session)) {
                    throw new IOException("Privacy support is unavailable on this Android build");
                }
                if (log.contains("ready " + session)) {
                    return pid;
                }
            }
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new IOException("Application did not confirm the privacy session");
    }

    private boolean isRunning(String expectedPid) throws IOException, InterruptedException {
        for (String pid : processes()) {
            if (expectedPid.equals(pid)) {
                return true;
            }
        }
        return false;
    }

    private String[] processes() throws IOException, InterruptedException {
        return execute(3, "/system/bin/pidof", PACKAGE_NAME).output.trim().split("\\s+");
    }

    private String open(String mode) throws IOException, InterruptedException {
        return run(8, AM, "start", "-W", "--user", user, "-a", "android.intent.action.MAIN",
                "-c", "android.intent.category.LAUNCHER", "-n", ACTIVITY, "--es", "mode", mode);
    }

    private static String run(int seconds, String... args) throws IOException, InterruptedException {
        CommandResult result = execute(seconds, args);
        if (result.status != 0) {
            throw new IOException("Android command failed: " + args[0] + " " + args[1]);
        }
        return result.output;
    }

    private static CommandResult execute(int seconds, String... args) throws IOException, InterruptedException {
        Process child = new ProcessBuilder(args).redirectErrorStream(true).start();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread drain = new Thread(() -> copyOutput(child, output), "PrivacySessionCommandOutput");
        drain.setDaemon(true);
        drain.start();
        try {
            if (!child.waitFor(seconds, TimeUnit.SECONDS)) {
                throw new IOException("Android command timed out");
            }
            drain.join(500);
            return new CommandResult(child.exitValue(), new String(output.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            child.destroyForcibly();
        }
    }

    private static void copyOutput(Process child, ByteArrayOutputStream output) {
        try (InputStream input = child.getInputStream()) {
            byte[] chunk = new byte[2048];
            int count;
            while ((count = input.read(chunk)) != -1) {
                int remaining = MAX_COMMAND_OUTPUT - output.size();
                if (remaining > 0) {
                    output.write(chunk, 0, Math.min(remaining, count));
                }
            }
        } catch (IOException ignored) {
            // The command may have timed out and closed the stream.
        }
    }

    private static void exitAfterReply() {
        new Thread(() -> {
            SystemClock.sleep(150);
            System.exit(0);
        }, "PrivacySessionShutdown").start();
    }

    private static final class CommandResult {
        final int status;
        final String output;

        CommandResult(int status, String output) {
            this.status = status;
            this.output = output;
        }
    }
}
