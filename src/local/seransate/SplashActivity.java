package local.seransate;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Hands off the Android launch screen to the main interface. */
public final class SplashActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        startActivity(new Intent(this, ProbeActivity.class));
        finish();
    }
}
