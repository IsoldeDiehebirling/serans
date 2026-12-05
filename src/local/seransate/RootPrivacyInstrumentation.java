package local.seransate;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

public final class RootPrivacyInstrumentation extends Instrumentation {
    enum PendingOpen { NONE, READY, UNSUPPORTED }

    private static PendingOpen pending = PendingOpen.NONE;
    private static PrivacyBackend.Kind verifiedBackend;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        Context app = getTargetContext();
        PrivacyBackend.Kind backend = arguments == null ? null : RootPrivacySession.consume(app,
                arguments.getString(RootPrivacySession.EXTRA_REQUEST));
        if (backend == null) {
            return;
        }
        pending = ProbeActivity.findSkipScreenshotMethod() == null ? PendingOpen.UNSUPPORTED : PendingOpen.READY;
        verifiedBackend = pending == PendingOpen.READY ? backend : null;
        Log.i("SeransPrivacySession", pending == PendingOpen.READY ? "Own privacy session ready" : "Layer exclusion unavailable");
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                app.startActivity(new Intent(app, ProbeActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            } catch (RuntimeException error) {
                Log.w("SeransPrivacySession", "Start of Serans-ATE Activity deferred", error);
            }
        });
    }

    static PendingOpen takePendingOpen() {
        PendingOpen result = pending;
        pending = PendingOpen.NONE;
        return result;
    }

    static boolean hasSession(PrivacyBackend.Kind backend) {
        return verifiedBackend != null && backend == verifiedBackend;
    }

    static void invalidateSession() {
        verifiedBackend = null;
        pending = PendingOpen.NONE;
    }
}
