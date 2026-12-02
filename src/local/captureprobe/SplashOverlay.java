package local.captureprobe;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 应用内开屏覆盖层：不切 Activity，直接盖在主界面上，等 WebView 首帧完成后再淡出。
 * 这样不会出现两个窗口之间的转场闪烁或壁纸透出。
 */
final class SplashOverlay {

    private static final int PAPER = 0xfff1f3ed;
    private static final int CARD = 0xfff8f9f3;
    private static final int INK = 0xff20251e;
    private static final int MUTED = 0xff72786d;
    private static final int MOSS = 0xff8a9464;

    private final Activity activity;
    private final FrameLayout root;
    private final FrameLayout card;
    private View progress;
    private boolean dismissed;

    private SplashOverlay(Activity activity) {
        this.activity = activity;
        root = new FrameLayout(activity);
        root.setBackgroundColor(PAPER);
        root.setClickable(true);
        card = buildCard();
    }

    static SplashOverlay show(Activity activity, ViewGroup parent) {
        SplashOverlay overlay = new SplashOverlay(activity);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, -1);
        parent.addView(overlay.root, params);
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
                overlay.dp(300), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.root.addView(overlay.card, cardParams);
        overlay.animateIn();
        return overlay;
    }

    void dismiss(long delayMs) {
        if (dismissed) {
            return;
        }
        dismissed = true;
        root.animate()
                .alpha(0f)
                .setStartDelay(delayMs)
                .setDuration(260)
                .withEndAction(() -> {
                    try {
                        ((ViewGroup) root.getParent()).removeView(root);
                    } catch (RuntimeException ignored) {
                    }
                })
                .start();
    }

    private void animateIn() {
        card.setAlpha(0f);
        card.setTranslationY(dp(34));
        card.setScaleX(0.95f);
        card.setScaleY(0.95f);
        card.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(520)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                .start();

        LinearLayout column = (LinearLayout) card.getChildAt(0);
        for (int i = 0; i < column.getChildCount(); i++) {
            View child = column.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(12));
            child.animate().alpha(1f).translationY(0f)
                    .setStartDelay(140 + i * 60L)
                    .setDuration(380)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }
        if (progress != null) {
            progress.animate().scaleX(3.3f).setStartDelay(760).setDuration(620)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }
    }

    private FrameLayout buildCard() {
        FrameLayout wrapper = new FrameLayout(activity);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(CARD);
        shape.setCornerRadius(dp(26));
        shape.setStroke(dp(1), 0x66ffffff);
        wrapper.setBackground(shape);
        wrapper.setElevation(dp(18));
        wrapper.setPadding(dp(20), dp(20), dp(20), dp(18));

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        wrapper.addView(column, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout brand = new LinearLayout(activity);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        View cube = new View(activity);
        GradientDrawable cubeShape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffaab583, 0xff7d8858});
        cubeShape.setCornerRadius(dp(8));
        cube.setBackground(cubeShape);
        brand.addView(cube, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView wordmark = text("SERANS", 13, INK, true);
        wordmark.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams wordParams = new LinearLayout.LayoutParams(-2, -2);
        wordParams.leftMargin = dp(9);
        brand.addView(wordmark, wordParams);
        View dot = new View(activity);
        GradientDrawable dotShape = new GradientDrawable();
        dotShape.setColor(MOSS);
        dotShape.setShape(GradientDrawable.OVAL);
        dot.setBackground(dotShape);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotParams.leftMargin = dp(7);
        brand.addView(dot, dotParams);
        column.addView(brand);

        TextView eyebrow = text("PRIVACY SPACE", 10, MUTED, false);
        eyebrow.setLetterSpacing(0.22f);
        LinearLayout.LayoutParams eyebrowParams = new LinearLayout.LayoutParams(-2, -2);
        eyebrowParams.topMargin = dp(18);
        column.addView(eyebrow, eyebrowParams);

        TextView title = text("隐私小窗", 30, INK, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-2, -2);
        titleParams.topMargin = dp(4);
        column.addView(title, titleParams);

        TextView subtitle = text("低干扰 · 仅你可见", 12, MUTED, false);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(-2, -2);
        subtitleParams.topMargin = dp(6);
        column.addView(subtitle, subtitleParams);

        View divider = new View(activity);
        divider.setBackgroundColor(0x24374f22);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.topMargin = dp(16);
        column.addView(divider, dividerParams);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = dp(14);
        column.addView(row, rowParams);
        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text("实时遮挡", 13, INK, false));
        labels.addView(text("截图与录屏里不出现", 11, MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        View pill = new View(activity);
        GradientDrawable pillShape = new GradientDrawable();
        pillShape.setColor(MOSS);
        pillShape.setCornerRadius(dp(11));
        pill.setBackground(pillShape);
        row.addView(pill, new LinearLayout.LayoutParams(dp(38), dp(22)));

        progress = new View(activity);
        GradientDrawable progressShape = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff9aa676, 0xff77824f});
        progressShape.setCornerRadius(dp(3));
        progress.setBackground(progressShape);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(58), dp(5));
        progressParams.topMargin = dp(16);
        column.addView(progress, progressParams);
        return wrapper;
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private int dp(int value) {
        return Math.round(activity.getResources().getDisplayMetrics().density * value);
    }
}
