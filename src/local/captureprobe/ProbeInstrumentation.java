package local.captureprobe;

import android.app.Instrumentation;
import android.os.Bundle;
import android.util.Log;

public final class ProbeInstrumentation extends Instrumentation {
    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        String session = arguments == null ? "" : arguments.getString("privacySession", "");
        if (session.matches("[0-9a-f]{32}")) {
            String state = ProbeActivity.findSkipScreenshotMethod() != null ? "ready" : "unavailable";
            Log.i("PrivacySession", state + " " + session);
        }
        // Keep instrumentation attached. The desktop launcher opens the Activity separately.
    }
}
