package local.seransate;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.Button;

import java.util.function.BooleanSupplier;

/** An application-owned entry point below the status bar, scoped to its window owner. */
final class FloatingIsland {
    private static final String TAG = "SeransFloatingIsland";
    private static final int INK = 0xfff5ede0;
    private static final int ACCENT = 0xffedbc87;
    private static final PathInterpolator EASE_OUT = new PathInterpolator(0.20f, 0.75f, 0.25f, 1f);

    private final Activity owner;
    private final WindowManager windows;
    private final KeyguardManager keyguard;
    private final PowerManager power;
    private final BooleanSupplier reduceMotion;
    private final Runnable openWindow;
    private final BroadcastReceiver lockChanges = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            screenOff = Intent.ACTION_SCREEN_OFF.equals(intent.getAction());
            refresh();
        }
    };

    private Button capsule;
    private boolean enabled;
    private boolean receiverRegistered;
    private boolean screenOff;
    private boolean windowOpen;
    private boolean suspended;
    private boolean opening;

    FloatingIsland(Activity owner, BooleanSupplier reduceMotion, Runnable openWindow) {
        this.owner = owner;
        this.windows = owner.getSystemService(WindowManager.class);
        this.keyguard = owner.getSystemService(KeyguardManager.class);
        this.power = owner.getSystemService(PowerManager.class);
        this.reduceMotion = reduceMotion;
        this.openWindow = openWindow;
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (enabled) {
            registerLockChanges();
        } else {
            unregisterLockChanges();
        }
        refresh();
    }

    void setWindowOpen(boolean windowOpen) {
        this.windowOpen = windowOpen;
        refresh();
    }

    void setSuspended(boolean suspended) {
        this.suspended = suspended;
        refresh();
    }

    void refresh() {
        if (!canShow()) {
            removeCapsule();
            return;
        }
        if (!opening && capsule == null) {
            showCapsule();
        }
    }

    void release() {
        setEnabled(false);
    }

    private boolean canShow() {
        return enabled && !windowOpen && !suspended && !screenOff && !owner.isFinishing() && !owner.isDestroyed()
                && power.isInteractive() && !keyguard.isKeyguardLocked() && Settings.canDrawOverlays(owner);
    }

    private void registerLockChanges() {
        if (receiverRegistered) {
            return;
        }
        screenOff = !power.isInteractive();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) {
            owner.registerReceiver(lockChanges, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            owner.registerReceiver(lockChanges, filter);
        }
        receiverRegistered = true;
    }

    private void unregisterLockChanges() {
        if (receiverRegistered) {
            owner.unregisterReceiver(lockChanges);
            receiverRegistered = false;
        }
    }

    private void showCapsule() {
        Button view = createCapsule();
        boolean animate = animationsEnabled();
        if (animate) {
            view.setAlpha(0f);
            view.setTranslationY(-dp(5));
        }
        WindowManager.LayoutParams layout = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, dp(48),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        layout.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        layout.y = dp(7);
        layout.setFitInsetsTypes(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()
                | WindowInsets.Type.navigationBars());
        layout.setFitInsetsIgnoringVisibility(true);
        layout.setTitle("Serans-ATE 隐私小窗入口");
        try {
            windows.addView(view, layout);
            capsule = view;
            if (animate) {
                view.animate().alpha(1f).translationY(0f).setDuration(175L).setInterpolator(EASE_OUT).start();
            }
        } catch (WindowManager.BadTokenException | SecurityException ex) {
            Log.w(TAG, "Could not attach capsule", ex);
        }
    }

    private Button createCapsule() {
        Button view = new Button(owner);
        view.setText("隐私小窗");
        view.setTextColor(INK);
        view.setTextSize(13);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setLetterSpacing(0.035f);
        view.setAllCaps(false);
        view.setSingleLine(true);
        view.setGravity(Gravity.CENTER);
        view.setMinimumWidth(dp(108));
        view.setPaddingRelative(dp(14), 0, dp(14), 0);
        view.setBackgroundTintList(null);
        view.setStateListAnimator(null);
        view.setForceDarkAllowed(false);
        view.setContentDescription("打开 Serans-ATE 隐私小窗");

        GradientDrawable shell = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff3b2c26, 0xff211915});
        shell.setCornerRadius(dp(24));
        shell.setStroke(dp(1), 0xff755846);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x42edbc87), shell, null));
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(new WindowMark(dp(17)), null, null, null);
        view.setCompoundDrawablePadding(dp(7));
        view.setOnClickListener(clicked -> animateOpen(view));
        return view;
    }

    private void animateOpen(Button view) {
        if (view != capsule || opening || !canShow()) {
            refresh();
            return;
        }
        opening = true;
        if (!animationsEnabled()) {
            completeOpen(view);
            return;
        }
        view.animate()
                .alpha(0f).scaleX(0.91f).scaleY(0.91f).translationY(dp(7))
                .setDuration(145L).setInterpolator(EASE_OUT)
                .withEndAction(() -> completeOpen(view))
                .start();
    }

    private boolean animationsEnabled() {
        return !reduceMotion.getAsBoolean() && ValueAnimator.areAnimatorsEnabled();
    }

    private void completeOpen(Button view) {
        if (view != capsule || !canShow()) {
            refresh();
            return;
        }
        detachCapsule();
        try {
            openWindow.run();
        } finally {
            opening = false;
            refresh();
        }
    }

    private void removeCapsule() {
        opening = false;
        detachCapsule();
    }

    private void detachCapsule() {
        Button view = capsule;
        if (view == null) {
            return;
        }
        capsule = null;
        view.animate().cancel();
        try {
            windows.removeViewImmediate(view);
        } catch (IllegalArgumentException ex) {
            Log.d(TAG, "Capsule already detached", ex);
        }
    }

    private int dp(int value) {
        return Math.round(value * owner.getResources().getDisplayMetrics().density);
    }

    private static final class WindowMark extends Drawable {
        private final int size;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path glint = new Path();

        WindowMark(int size) {
            this.size = size;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int checkpoint = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 18f, bounds.height() / 18f);
            line.setColor(ACCENT);
            line.setStrokeWidth(1.25f);
            line.setStyle(Paint.Style.STROKE);
            canvas.drawRoundRect(1.8f, 4.2f, 14.1f, 15.2f, 3.5f, 3.5f, line);
            glint.reset();
            glint.moveTo(13.75f, 0.75f);
            glint.quadTo(14.25f, 3.4f, 17.2f, 3.9f);
            glint.quadTo(14.2f, 4.4f, 13.75f, 7.1f);
            glint.quadTo(13.3f, 4.4f, 10.35f, 3.9f);
            glint.quadTo(13.35f, 3.4f, 13.75f, 0.75f);
            line.setStyle(Paint.Style.FILL);
            canvas.drawPath(glint, line);
            canvas.restoreToCount(checkpoint);
        }

        @Override
        public int getIntrinsicWidth() {
            return size;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {}

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
