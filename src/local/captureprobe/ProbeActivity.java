package local.captureprobe;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceControl;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.view.WindowMetrics;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.io.IOException;

import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.IntConsumer;

public final class ProbeActivity extends Activity {
    private static final String TAG = "CaptureProbe";
    private static final int BACKGROUND = 0xfff0f1ec;
    private static final int PANEL = 0xfff7f8f2;
    private static final int BORDER = 0xffcdd3c6;
    private static final int INK = 0xff20251e;
    private static final int MUTED = 0xff535d51;
    private static final int ACCENT = 0xff546139;
    private static final int ACCENT_INK = 0xff20261a;
    private static final int MINT = 0xff365b3f;
    private static final int WARN = 0xff8a3e25;
    private static final int WINDOW_INK = 0xfff2efe4;
    private static final int WINDOW_MUTED = 0xffafb5ab;
    private static final int WINDOW_WARN = 0xffffb4a0;
    private static final int ANALYSIS_MAX_CHARS = 6000;
    private static final int MIN_ANALYSIS_HEIGHT = 156;
    private static final int CARD_WIDTH = 238;
    private static final int CARD_HEIGHT = 86;   // 胶囊距状态栏
    private static final int MIN_WIDTH = 144;
    private static final int MIN_HEIGHT = 64;
    private static final int MIN_OPACITY = 25;
    private static final int TOUCH_BODY = 0;
    private static final int TOUCH_CLOSE = 1;
    private static final int TOUCH_CANCEL = 2;
    private static final int TOUCH_RESIZE = 3;
    private static final int TOUCH_PREVIOUS_PAGE = 4;
    private static final int TOUCH_NEXT_PAGE = 5;
    private static final int TOUCH_ANALYZE = 6;
    private static final int TOUCH_SWAP_CONTENT = 7;
    private static final int TOUCH_AUDIO = 8;
    private static final int TOUCH_SUBTITLE = 9;
    private static final int SUBTITLE_CHUNK_SECONDS = 3;
    private static final int AUDIO_PERMISSION_REQUEST = 32;
    private static final int AUDIO_SECONDS = 12;
    private static final int CAPTURE_NONE = 0;
    private static final int CAPTURE_SKIPPED = 1;
    private static final int CAPTURE_SECURE = 2;
    private static final int SCREEN_CONSENT = 31;
    private static final String[] COLOR_NAMES = {"雾紫", "青绿", "雾蓝", "暖棕"};
    // Colors in each row are the gradient endpoints, border, icon tile, button, and accent.
    private static final int[][] PALETTES = {
            {0xff262940, 0xff111727, 0xff666a99, 0xff373a54, 0xff292d45, 0xffd3c9ff},
            {0xff14363b, 0xff0c2026, 0xff457e7b, 0xff245254, 0xff1c4046, 0xff95efdc},
            {0xff19334c, 0xff101d32, 0xff557ea4, 0xff234960, 0xff1c344c, 0xffa5ddff},
            {0xff423029, 0xff221a1c, 0xff947060, 0xff654638, 0xff4e372c, 0xffffc79d}
    };

    private FloatingCard overlay;
    private SharedPreferences preferences;
    private String note;
    private int widthDp;
    private int heightDp;
    private int opacityPercent;
    private int paletteIndex;
    private boolean roundCorners = true;
    private boolean edgeHighlight = true;
    private float horizontalPosition = 0.5f;
    private float verticalPosition = 0.5f;
    private String activeMode;
    private int captureMode = CAPTURE_NONE;
    private static final int CLOSED_STAGE_HEIGHT = 222;
    private static final int OPEN_STAGE_HEIGHT = 177;
    private SettingsPage currentPage;
    private WebView webView;
    private String statusText = "";
    private boolean analysisPending;
    private boolean analysisShown;
    private boolean analysisFailed;
    private boolean audioSource;
    private boolean modelImage = true;
    private boolean modelAudio;
    private AnalysisProvider.RequestScope analysisRequest;
    private AnalysisProvider.RequestScope subtitleRequest;
    private boolean pendingAudioAfterPermission;
    private boolean pendingSubtitlesAfterPermission;
    private boolean subtitleActive;
    private boolean subtitleShown;
    private boolean subtitlePending;
    private byte[] subtitleQueued;
    private final StringBuilder subtitleText = new StringBuilder();
    private String analysisResult = "";
    private final ExecutorService analysisWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService localDataWorker = Executors.newSingleThreadExecutor();
    private final Runnable projectionListener = this::updateProjectionStatus;

    private enum SettingsPage {
        HOME("设置"), PRIVACY("隐私小窗"), ANALYSIS("屏幕分析"), APPEARANCE("小窗外观");

        final String label;

        SettingsPage(String label) {
            this.label = label;
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("appearance", MODE_PRIVATE);
        note = preferences.getString("note", "");
        int previousScale = preferences.getInt("size", 100);
        SizeLimits limits = sizeLimits();
        heightDp = clamp(preferences.getInt("heightDp", Math.round(CARD_HEIGHT * previousScale / 100f)),
                limits.minHeight, limits.maxHeightFor(limits.minWidth));
        widthDp = clamp(preferences.getInt("widthDp", Math.round(CARD_WIDTH * previousScale / 100f)),
                limits.minWidth, limits.maxWidthFor(heightDp));
        opacityPercent = preferences.getInt("opacity", 100);
        paletteIndex = preferences.getInt("color", 0);
        roundCorners = preferences.getBoolean("web_roundCorners", true);
        edgeHighlight = preferences.getBoolean("web_edgeHighlight", true);
        try {
            AnalysisProvider.Profile saved = AnalysisProvider.load(this);
            modelImage = saved.imageInput;
            modelAudio = saved.audioInput;
        } catch (IOException ignored) {
            // 配置读不出来时按默认能力渲染，用户重填一次即可。
        }
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFFF1F3ED));
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        buildControls();
        updateStatus(null);
        ScreenCaptureService.addStateListener(projectionListener);
        updateProjectionStatus();
        applyIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        applyIntent(intent);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript(
                    "window.__seransGoBack&&window.__seransGoBack()", null);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        ScreenCaptureService.removeStateListener(projectionListener);
        closeOverlay();
        analysisWorker.shutdownNow();
        localDataWorker.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SCREEN_CONSENT && resultCode == RESULT_OK && data != null) {
            try {
                ScreenCaptureService.start(this, resultCode, data);
            } catch (RuntimeException error) {
                updateStatus("屏幕授权未能启动，请重试。");
            }
        }
    }

    private void buildControls() {
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        webView = WebShell.create(this, new ShellBridge());
        root.addView(webView, new android.widget.FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottom = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
            if (webView != null) {
                final int px = bottom;
                webView.post(() -> webView.evaluateJavascript(
                        "document.documentElement.style.setProperty('--nav-inset','" + px + "px')", null));
            }
            return insets;
        });
        final SplashOverlay splash = SplashOverlay.show(this, root);
        webView.setWebViewClient(new android.webkit.WebViewClient() {
            @Override
            public void onPageFinished(android.webkit.WebView view, String url) {
                splash.dismiss(260);
            }
        });
        currentPage = SettingsPage.HOME;
    }

    private void updateProjectionStatus() {
        if (webView != null) {
            pushState();
            return;
        }
        if (!ScreenCaptureService.isActive()) {
            cancelMediaWork();
        }
        redrawOverlay();
    }

    void analyzeScreen() {
        if (analysisPending || subtitleActive) {
            return;
        }
        Log.i(TAG, "Analyze requested, projection=" + ScreenCaptureService.isActive());
        preferences.edit()
                .putInt("stat_scanCount", preferences.getInt("stat_scanCount", 0) + 1)
                .putLong("stat_lastScan", System.currentTimeMillis())
                .apply();
        if (!modelImage) {
            finishAnalysis("当前模型没有开启图片输入，请到「模型与 API 设置」里打开。", true);
            return;
        }
        if (!ScreenCaptureService.isActive()) {
            finishAnalysis("请先回到主界面点「授权屏幕分析」。", true);
            return;
        }
        AnalysisProvider.Profile profile = profileForCapture();
        if (profile == null) {
            return;
        }
        AnalysisProvider.RequestScope request = new AnalysisProvider.RequestScope();
        analysisRequest = request;
        analysisPending = true;
        analysisFailed = false;
        audioSource = false;
        ensureReadableHeight();
        showAnalysisText("正在分析当前画面…");
        ScreenCaptureService.capture(new ScreenCaptureService.CaptureCallback() {
            @Override
            public void onCaptured(byte[] jpeg) {
                Log.i(TAG, "Captured " + (jpeg == null ? -1 : jpeg.length) + " bytes");
                if (analysisRequest != request || !ScreenCaptureService.isActive()) {
                    return;
                }
                try {
                    analysisWorker.execute(() -> {
                        String text;
                        boolean failed = false;
                        try {
                            text = AnalysisProvider.analyze(profile, jpeg, request);
                        } catch (IOException error) {
                            text = error.getMessage();
                            failed = true;
                        }
                        String outcome = text;
                        boolean isFailure = failed;
                        runOnUiThread(() -> completeAnalysis(request, outcome, isFailure));
                    });
                } catch (RejectedExecutionException ignored) {
                    analysisPending = false;
                }
            }

            @Override
            public void onError(String message) {
                Log.w(TAG, "Capture failed: " + message);
                completeAnalysis(request, message, true);
            }
        });
    }

    private void transcribeScreen() {
        if (analysisPending || subtitleActive) {
            return;
        }
        Log.i(TAG, "Audio requested, projection=" + ScreenCaptureService.isActive());
        if (!modelAudio) {
            finishAnalysis("当前模型没有开启音频输入，请到「模型与 API 设置」里打开。", true);
            return;
        }
        if (!ScreenCaptureService.isActive()) {
            finishAnalysis("请先回到主界面点「授权屏幕分析」。", true);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAudioAfterPermission = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION_REQUEST);
            return;
        }
        AnalysisProvider.Profile profile = profileForCapture();
        if (profile == null) {
            return;
        }
        AnalysisProvider.RequestScope request = new AnalysisProvider.RequestScope();
        analysisRequest = request;
        analysisPending = true;
        analysisFailed = false;
        audioSource = true;
        ensureReadableHeight();
        showAnalysisText("正在听取屏幕声音…");
        ScreenCaptureService.captureAudio(AUDIO_SECONDS, new ScreenCaptureService.AudioCallback() {
            @Override
            public void onCaptured(byte[] wav) {
                Log.i(TAG, "Audio captured " + (wav == null ? -1 : wav.length) + " bytes");
                if (analysisRequest != request || !ScreenCaptureService.isActive()) {
                    return;
                }
                showAnalysisText("正在识别声音…");
                try {
                    analysisWorker.execute(() -> {
                        String text;
                        boolean failed = false;
                        try {
                            text = AnalysisProvider.transcribe(profile, wav, request);
                        } catch (IOException error) {
                            text = error.getMessage();
                            failed = true;
                        }
                        String outcome = text;
                        boolean isFailure = failed;
                        runOnUiThread(() -> completeAnalysis(request, outcome, isFailure));
                    });
                } catch (RejectedExecutionException ignored) {
                    analysisPending = false;
                }
            }

            @Override
            public void onError(String message) {
                Log.w(TAG, "Audio capture failed: " + message);
                completeAnalysis(request, message, true);
            }
        });
    }

    private AnalysisProvider.Profile profileForCapture() {
        try {
            AnalysisProvider.Profile profile = AnalysisProvider.load(this);
            if (profile.endpoint.isEmpty() || profile.model.isEmpty()) {
                throw new IOException("请先在「模型与 API 设置」填写服务地址和模型。");
            }
            return profile;
        } catch (IOException error) {
            finishAnalysis(error.getMessage(), true);
            return null;
        }
    }

    private void completeAnalysis(AnalysisProvider.RequestScope request, String message, boolean failed) {
        if (analysisRequest == request) {
            analysisRequest = null;
            finishAnalysis(message, failed);
        }
    }

    private void stopSubtitleSession() {
        AnalysisProvider.RequestScope request = subtitleRequest;
        subtitleRequest = null;
        subtitleActive = false;
        subtitlePending = false;
        subtitleQueued = null;
        if (request != null) {
            ScreenCaptureService.stopSubtitles();
            request.cancel();
        }
    }

    private void cancelMediaWork() {
        stopSubtitleSession();
        pendingAudioAfterPermission = false;
        pendingSubtitlesAfterPermission = false;
        if (analysisRequest != null) {
            analysisRequest.cancel();
            analysisRequest = null;
            ScreenCaptureService.cancelPendingCapture();
            analysisPending = false;
            analysisShown = false;
            analysisResult = "";
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != AUDIO_PERMISSION_REQUEST) {
            return;
        }
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (pendingSubtitlesAfterPermission) {
            pendingSubtitlesAfterPermission = false;
            if (granted) {
                toggleSubtitles();
            } else {
                updateStatus("没有麦克风权限，无法开启实时字幕。");
            }
            return;
        }
        if (!pendingAudioAfterPermission) {
            return;
        }
        pendingAudioAfterPermission = false;
        if (granted) {
            transcribeScreen();
        } else {
            finishAnalysis("没有麦克风权限，无法听取屏幕声音。", true);
        }
    }

    private void finishAnalysis(String text, boolean failed) {
        analysisPending = false;
        analysisFailed = failed;
        if (isDestroyed()) {
            return;
        }
        String message = text == null ? "" : text.trim();
        if (message.isEmpty()) {
            message = "分析服务没有返回可显示的内容。";
            analysisFailed = true;
        }
        if (message.length() > ANALYSIS_MAX_CHARS) {
            message = message.substring(0, ANALYSIS_MAX_CHARS) + "…";
        }
        Log.i(TAG, "Analysis finished failed=" + analysisFailed + " chars=" + message.length());
        showAnalysisText(message);
    }

    private void showAnalysisText(String text) {
        analysisResult = text;
        subtitleShown = false;
        analysisShown = true;
        resetOverlayPage();
    }

    private void toggleAnalysisView() {
        if (overlay == null) {
            return;
        }
        if (subtitleShown || analysisShown) {
            subtitleShown = false;
            analysisShown = false;
        } else if (!analysisResult.isEmpty()) {
            analysisShown = true;
        } else if (subtitleText.length() > 0) {
            subtitleShown = true;
        } else {
            return;
        }
        resetOverlayPage();
    }

    private void toggleSubtitles() {
        if (subtitleActive) {
            stopSubtitleSession();
            redrawOverlay();
            updateStatus("实时字幕已停止。");
            return;
        }
        if (analysisPending) {
            return;
        }
        if (!modelAudio) {
            finishAnalysis("当前模型没有开启音频输入，请到「模型与 API 设置」里打开。", true);
            return;
        }
        if (!ScreenCaptureService.isActive()) {
            finishAnalysis("请先回到主界面点「授权屏幕分析」。", true);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingSubtitlesAfterPermission = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION_REQUEST);
            return;
        }
        AnalysisProvider.Profile profile = profileForCapture();
        if (profile == null) {
            return;
        }
        AnalysisProvider.RequestScope request = new AnalysisProvider.RequestScope();
        subtitleRequest = request;
        Log.i(TAG, "Subtitles start, chunk=" + SUBTITLE_CHUNK_SECONDS + "s");
        subtitleText.setLength(0);
        subtitleShown = true;
        analysisShown = false;
        subtitleActive = true;
        ensureReadableHeight();
        ScreenCaptureService.startSubtitles(SUBTITLE_CHUNK_SECONDS, new ScreenCaptureService.SubtitleCallback() {
            @Override
            public void onChunk(byte[] wav) {
                dispatchChunk(request, profile, wav);
            }

            @Override
            public void onError(String message) {
                if (subtitleRequest == request) {
                    stopSubtitleSession();
                    finishAnalysis(message, true);
                }
            }
        });
        redrawOverlay();
        updateStatus("实时字幕已开启，设备播放的声音会分段发送给所选服务。");
    }

    private void dispatchChunk(AnalysisProvider.RequestScope request, AnalysisProvider.Profile profile, byte[] wav) {
        if (subtitleRequest != request || !ScreenCaptureService.isActive()) {
            return;
        }
        if (subtitlePending) {
            subtitleQueued = wav;
            return;
        }
        subtitlePending = true;
        final String context = tail(subtitleText, 240);
        try {
            analysisWorker.execute(() -> {
                if (request.isCancelled()) {
                    return;
                }
                String line;
                try {
                    line = AnalysisProvider.transcribeChunk(profile, wav, context, request);
                } catch (IOException error) {
                    runOnUiThread(() -> {
                        if (subtitleRequest == request) {
                            stopSubtitleSession();
                            finishAnalysis(error.getMessage(), true);
                        }
                    });
                    return;
                }
                final String text = line;
                runOnUiThread(() -> {
                    if (subtitleRequest != request || !ScreenCaptureService.isActive()) {
                        return;
                    }
                    subtitlePending = false;
                    if (text != null && !text.trim().isEmpty()) {
                        String clean = text.trim().replace('\n', ' ');
                        subtitleText.append(clean).append('\n');
                        if (subtitleText.length() > 8000) {
                            subtitleText.delete(0, subtitleText.length() - 8000);
                        }
                        long timestamp = System.currentTimeMillis();
                        localDataWorker.execute(() -> SubtitleStore.append(this, timestamp, clean));
                        if (subtitleShown) {
                            resetOverlayPage();
                        }
                    }
                    byte[] next = subtitleQueued;
                    subtitleQueued = null;
                    if (next != null && subtitleActive) {
                        dispatchChunk(request, profile, next);
                    }
                });
            });
        } catch (RejectedExecutionException ignored) {
            subtitlePending = false;
        }
    }

    private static String tail(StringBuilder text, int limit) {
        int start = Math.max(0, text.length() - limit);
        return text.substring(start).trim();
    }

    private void ensureReadableHeight() {
        if (heightDp >= MIN_ANALYSIS_HEIGHT) {
            return;
        }
        int target = Math.min(MIN_ANALYSIS_HEIGHT, sizeLimits().maxHeightFor(widthDp));
        if (target <= heightDp) {
            return;
        }
        saveDimensions(widthDp, target);
        if (overlay != null) {
            overlay.resize();
        }
    }

    private void resetOverlayPage() {
        if (overlay != null) {
            overlay.scrollOffset = 0;
            overlay.drawCard();
        }
    }


    private void resizeFromPanel(int width, int height) {
        saveDimensions(width, height);
        if (overlay != null) {
            overlay.resize();
        }
    }

    private void saveDimensions(int width, int height) {
        widthDp = width;
        heightDp = height;
        preferences.edit().putInt("widthDp", width).putInt("heightDp", height).apply();
    }

    private Rect usableBounds() {
        WindowMetrics metrics = getSystemService(WindowManager.class).getCurrentWindowMetrics();
        Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        Rect bounds = new Rect(metrics.getBounds());
        bounds.inset(insets.left, insets.top, insets.right, insets.bottom);
        return bounds;
    }

    private SizeLimits sizeLimits() {
        return new SizeLimits(usableBounds(), getResources().getDisplayMetrics().density);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    private static final class SizeLimits {
        final int width;
        final int height;
        final int minWidth;
        final int minHeight;
        final long halfArea;
        final float density;

        SizeLimits(Rect bounds, float density) {
            this.density = density;
            width = Math.max(1, (int) (bounds.width() / density));
            height = Math.max(1, (int) (bounds.height() / density));
            halfArea = (long) bounds.width() * bounds.height() / 2;
            minWidth = Math.min(MIN_WIDTH, width);
            minHeight = Math.min(MIN_HEIGHT, maxHeightFor(minWidth));
        }

        int maxWidthFor(int heightDp) {
            return Math.max(1, Math.min(width,
                    (int) (halfArea / Math.max(1, Math.round(heightDp * density)) / density)));
        }

        int maxHeightFor(int widthDp) {
            return Math.max(1, Math.min(height,
                    (int) (halfArea / Math.max(1, Math.round(widthDp * density)) / density)));
        }

    }


    private void redrawOverlay() {
        if (overlay != null) {
            overlay.drawCard();
        }
    }

    private void updateStatus(String message) {
        statusText = message != null ? message : "";
        if (webView != null) {
            pushState();
            return;
        }
        redrawOverlay();
    }

    private void applyIntent(Intent intent) {
        String mode = intent.getStringExtra("mode");
        if ("close".equals(mode)) {
            closeOverlay();
        } else if ("skip".equals(mode) || "secure".equals(mode)) {
            showOverlay("skip");
        }
    }

    void showOverlay(String mode) {
        closeOverlay();
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            updateStatus("请先允许静窗显示在其他应用上层。");
            return;
        }

        WindowManager.LayoutParams window = new WindowManager.LayoutParams(
                dp(CARD_WIDTH), dp(CARD_HEIGHT), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        window.gravity = Gravity.TOP | Gravity.LEFT;
        window.setFitInsetsTypes(0);
        window.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        window.setTitle(getString(getApplicationInfo().labelRes));

        preferences.edit().putLong("stat_overlayStart", System.currentTimeMillis()).apply();
        FloatingCard view = new FloatingCard(mode, window);
        overlay = view;
        try {
            view.manager.addView(view, window);
        } catch (RuntimeException ex) {
            overlay = null;
            Log.w(TAG, "addView failed", ex);
            updateStatus("系统暂时无法显示悬浮窗，请重试或检查悬浮窗权限。");
            android.widget.Toast.makeText(this, "悬浮窗未能显示：" + ex.getClass().getSimpleName(), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private boolean excludeFromCapture(SurfaceView view) {
        // 调试：假装设置成功但不真正跳过截屏，方便截图检查悬浮窗外观
        if (preferences.getBoolean("debugCapture", false)) {
            return true;
        }
        SurfaceControl control = view.getSurfaceControl();
        if (control == null) {
            return false;
        }
        java.lang.reflect.Method skip = findSkipScreenshotMethod();
        if (skip == null) {
            return false;
        }
        Log.i(TAG, "Screenshot methods: setSkipScreenshot/" + skip.getParameterCount());
        try (SurfaceControl.Transaction transaction = new SurfaceControl.Transaction()) {
            if (skip.getParameterCount() == 2) {
                skip.invoke(transaction, control, true);
            } else {
                skip.invoke(transaction, control);
            }
            transaction.apply();
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(TAG, "Skip mechanism unavailable", ex);
            return false;
        }
    }

    static java.lang.reflect.Method findSkipScreenshotMethod() {
        for (java.lang.reflect.Method candidate : SurfaceControl.Transaction.class.getMethods()) {
            if (!"setSkipScreenshot".equals(candidate.getName())) {
                continue;
            }
            Class<?>[] parameters = candidate.getParameterTypes();
            boolean pair = parameters.length == 2 && parameters[0] == SurfaceControl.class
                    && parameters[1] == boolean.class;
            boolean single = parameters.length == 1 && parameters[0] == SurfaceControl.class;
            if (pair || single) {
                return candidate;
            }
        }
        return null;
    }

    void closeOverlay() {
        Log.i(TAG, "closeOverlay invoked");
        cancelMediaWork();
        if (overlay != null) {
            long started = preferences.getLong("stat_overlayStart", 0L);
            if (started > 0L) {
                long elapsed = Math.max(0L, System.currentTimeMillis() - started);
                preferences.edit()
                        .putLong("stat_protectedMs", preferences.getLong("stat_protectedMs", 0L) + elapsed)
                        .putInt("stat_blockCount", preferences.getInt("stat_blockCount", 0) + 1)
                        .remove("stat_overlayStart")
                        .apply();
            }
            getSystemService(WindowManager.class).removeViewImmediate(overlay);
            overlay = null;
        }
        activeMode = null;
        captureMode = CAPTURE_NONE;
        updateStatus(null);
    }


    private final class FloatingCard extends SurfaceView implements SurfaceHolder.Callback {
        private final WindowManager manager = getSystemService(WindowManager.class);
        private final int touchSlop = ViewConfiguration.get(ProbeActivity.this).getScaledTouchSlop();
        private final String mode;
        private final WindowManager.LayoutParams window;
        private boolean ready;
        private boolean confirmingClose;
        private boolean dragging;
        private float downX;
        private float downY;
        private int startX;
        private int startY;
        private int startWidth;
        private int startHeight;
        private int downAction;
        private int scrollOffset;
        private PagedText page;
        private android.animation.ValueAnimator morph;

        FloatingCard(String mode, WindowManager.LayoutParams window) {
            super(ProbeActivity.this);
            this.mode = mode;
            this.window = window;
            setDimensions();
            setInitialPosition();
            setContentDescription("悬浮小窗。拖动卡片移动，拖动右下角缩放。");
            getHolder().setFormat(PixelFormat.TRANSLUCENT);
            getHolder().addCallback(this);
            setOnClickListener(view -> requestClose());
        }

        private void setDimensions() {
            window.width = dp(widthDp);
            window.height = dp(heightDp);
        }

        /** 胶囊 ↔ 卡片：同步改变窗口尺寸并重绘，radius 用高度推算，视觉上是连续的。 */



        private void resize() {
            setDimensions();
            setInitialPosition();
            manager.updateViewLayout(this, window);
        }

        private RectF availableTravel() {
            Rect bounds = usableBounds();
            return new RectF(0, 0, Math.max(0, bounds.width() - window.width), Math.max(0, bounds.height() - window.height));
        }


        /** 胶囊固定在摄像头下方，绝对坐标（配合 FLAG_LAYOUT_IN_SCREEN）。 */


        private void setInitialPosition() {
            Rect area = usableBounds();
            window.x = preferences.getInt("islandX", Math.round((area.width() - window.width) / 2f));
            window.y = preferences.getInt("islandY", Math.round(area.height() * 0.22f));
        }

        private int topInset() {
            WindowMetrics metrics = getSystemService(WindowManager.class).getCurrentWindowMetrics();
            return metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top;
        }

        private void moveTo(int x, int y) {
            RectF travel = availableTravel();
            window.x = Math.round(Math.max(0, Math.min(x, travel.right)));
            window.y = Math.round(Math.max(0, Math.min(y, travel.bottom)));
            horizontalPosition = travel.right == 0 ? 0.5f : window.x / travel.right;
            verticalPosition = travel.bottom == 0 ? 0.5f : window.y / travel.bottom;
            manager.updateViewLayout(this, window);
        }

        private void resizeFromCorner(float dx, float dy) {
            SizeLimits limits = sizeLimits();
            dx = Math.abs(dx) <= touchSlop ? 0 : dx;
            dy = Math.abs(dy) <= touchSlop ? 0 : dy;
            int width = clamp(startWidth + Math.round(dx / limits.density),
                    limits.minWidth, limits.maxWidthFor(limits.minHeight));
            int height = clamp(startHeight + Math.round(dy / limits.density),
                    limits.minHeight, limits.maxHeightFor(limits.minWidth));
            if (Math.abs(dx) >= Math.abs(dy)) {
                width = Math.min(width, limits.maxWidthFor(height));
            } else {
                height = Math.min(height, limits.maxHeightFor(width));
            }
            if (width == widthDp && height == heightDp) {
                return;
            }
            widthDp = width;
            heightDp = height;
            setDimensions();
            moveTo(startX, startY);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    Log.i(TAG, "overlay down at " + (int) event.getRawX() + "," + (int) event.getRawY());
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startX = window.x;
                    startY = window.y;
                    startWidth = widthDp;
                    startHeight = heightDp;
                    dragging = false;
                    downAction = actionAt(event);

                    return true;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    if (dragging || Math.hypot(dx, dy) > touchSlop) {
                        dragging = true;
                        if (downAction == TOUCH_RESIZE) {
                            resizeFromCorner(dx, dy);
                        } else {
                            moveTo(startX + Math.round(dx), startY + Math.round(dy));
                        }
                    }
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && dragging) {
                        dragging = false;
                        if (downAction == TOUCH_RESIZE) {
                            saveDimensions(widthDp, heightDp);
                        } else {
                            preferences.edit()
                                    .putInt("islandX", window.x)
                                    .putInt("islandY", window.y)
                                    .apply();
                        }
                    }
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && actionAt(event) == downAction) {
                        Log.i(TAG, "tap action=" + downAction);
                        // 其余空白区域不响应，避免误触收起
                        if (downAction == TOUCH_CLOSE) {
                            if (confirmingClose) {
                                closeOverlay();
                            } else {
                                setCloseConfirmation(true);
                            }
                        } else if (downAction == TOUCH_CANCEL) {
                            setCloseConfirmation(false);
                        } else if (downAction == TOUCH_ANALYZE) {
                            if (!modelImage && modelAudio) {
                                transcribeScreen();
                            } else {
                                analyzeScreen();
                            }
                        } else if (downAction == TOUCH_AUDIO) {
                            transcribeScreen();
                        } else if (downAction == TOUCH_SUBTITLE) {
                            toggleSubtitles();
                        } else if (downAction == TOUCH_SWAP_CONTENT) {
                            toggleAnalysisView();
                        } else if (downAction == TOUCH_PREVIOUS_PAGE) {
                            turnPage(-1);
                        } else if (downAction == TOUCH_NEXT_PAGE) {
                            turnPage(1);
                        }
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    return true;
                default:
                    return true;
            }
        }

        private int actionAt(MotionEvent event) {
            float density = getResources().getDisplayMetrics().density;
            float x = event.getX() / density;
            float y = event.getY() / density;

            CardLayout layout = new CardLayout(getWidth() / density, getHeight() / density);
            if (confirmingClose) {
                if (layout.confirm.contains(x, y)) {
                    return TOUCH_CLOSE;
                }
                if (layout.cancel.contains(x, y)) {
                    return TOUCH_CANCEL;
                }
            } else if (layout.closeHit.contains(x, y)) {
                return TOUCH_CLOSE;
            } else if (layout.modeTag.contains(x, y) && !analysisResult.isEmpty()) {
                return TOUCH_SWAP_CONTENT;
            } else if (layout.analyze.contains(x, y)) {
                return TOUCH_ANALYZE;
            } else if (layout.audio.contains(x, y)) {
                return TOUCH_AUDIO;
            } else if (layout.subtitle.contains(x, y)) {
                return TOUCH_SUBTITLE;
            } else if (layout.resize.contains(x, y)) {
                return TOUCH_RESIZE;
            } else if (page != null && page.hasPages()) {
                if (layout.previous.contains(x, y) && page.page > 0) {
                    return TOUCH_PREVIOUS_PAGE;
                }
                if (layout.next.contains(x, y) && page.page + 1 < page.starts.size()) {
                    return TOUCH_NEXT_PAGE;
                }
            }
            return TOUCH_BODY;
        }

        private void turnPage(int direction) {
            scrollOffset = page.offsetForPage(page.page + direction);
            drawCard();
        }

        private void requestClose() {
            if (confirmingClose) {
                closeOverlay();
            } else {
                setCloseConfirmation(true);
                announceForAccessibility("关闭小窗？再点关闭确认。");
            }
        }

        private void setCloseConfirmation(boolean show) {
            confirmingClose = show;
            setContentDescription(show ? "关闭小窗？点关闭确认，或点取消。" : "悬浮小窗。拖动可移动。");
            drawCard();
            Log.i(TAG, "Close confirmation mode=" + mode + " visible=" + show);
        }

        @Override
        public void surfaceCreated(SurfaceHolder holder) {
            ready = !"skip".equals(mode) || protectFromCapture();
            drawCard();
            activeMode = mode;
            if (captureMode == CAPTURE_SECURE) {
                updateStatus("小窗已开启；本机隐藏 API 不可用，已改用安全窗口防截屏。");
                android.widget.Toast.makeText(ProbeActivity.this, "本机无法调用隐藏 API，已用安全窗口防截屏", android.widget.Toast.LENGTH_LONG).show();
            } else {
                updateStatus("小窗已开启。截屏和录屏里不会出现它。");
            }
            Log.i(TAG, "Drawn mode=" + mode + " capture=" + captureMode
                    + " size=" + getWidth() + "x" + getHeight()
                    + " at=" + window.x + "," + window.y);
        }

        private boolean protectFromCapture() {
            if (excludeFromCapture(this)) {
                captureMode = CAPTURE_SKIPPED;
                return true;
            }
            // 拿不到隐藏 API 时降级：给窗口加 FLAG_SECURE，系统层面同样不会出现在截图/录屏里。
            captureMode = CAPTURE_SECURE;
            Log.w(TAG, "Skip-screenshot unavailable, falling back to FLAG_SECURE");
            try {
                window.flags |= WindowManager.LayoutParams.FLAG_SECURE;
                manager.updateViewLayout(this, window);
            } catch (RuntimeException ex) {
                Log.w(TAG, "FLAG_SECURE fallback failed", ex);
                captureMode = CAPTURE_NONE;
            }
            return true;
        }

        @Override
        public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            drawCard();
        }

        @Override
        public void surfaceDestroyed(SurfaceHolder holder) {
            ready = false;
        }

        private void drawCard() {
            if (!ready) {
                return;
            }
            SurfaceHolder holder = getHolder();
            Canvas canvas = holder.lockCanvas();
            if (canvas == null) {
                return;
            }
            try {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
                int saveCount = canvas.saveLayerAlpha(0, 0, canvas.getWidth(), canvas.getHeight(),
                        Math.round(255 * opacityPercent / 100f));
                float density = getResources().getDisplayMetrics().density;
                canvas.scale(density, density);
                CardLayout card = new CardLayout(canvas.getWidth() / density, canvas.getHeight() / density);
                page = buildPage(card);
                drawFloatingCard(canvas, mode, confirmingClose, card, page);
                canvas.restoreToCount(saveCount);
            } finally {
                holder.unlockCanvasAndPost(canvas);
            }
        }

        /** 收起态：一颗会呼吸的胶囊，左边状态点、中间「仅你可见」、右边已保护时长。 */


        private PagedText buildPage(CardLayout card) {
            if (subtitleShown) {
                String body = subtitleText.length() == 0 ? "正在听写…" : subtitleText.toString();
                return new PagedText(body, body.length(), card);
            }
            if (analysisShown || analysisPending) {
                String body = analysisResult.isEmpty()
                        ? (audioSource ? "正在听取屏幕声音…" : "正在分析当前画面…") : analysisResult;
                return new PagedText(body, scrollOffset, card);
            }
            return note.trim().isEmpty() ? null : new PagedText(note, scrollOffset, card);
        }
    }

    private static final class CardLayout {
        private static final float BODY_TOP = 31;
        private static final float BODY_BOTTOM_INSET = 25;
        final float width;
        final float height;
        final RectF closeHit;
        final RectF resize;
        final RectF confirm;
        final RectF cancel;
        final RectF previous;
        final RectF next;
        final RectF modeTag;
        final RectF analyze;
        final RectF audio;
        final RectF subtitle;
        final boolean dualActions;
        final boolean tripleActions;
        final float bodyTop;
        final float bodyBottom;

        CardLayout(float width, float height) {
            this.width = width;
            this.height = height;
            closeHit = new RectF(width - 43, 4, width - 4, 41);
            resize = new RectF(width - 35, Math.max(42, height - 31), width, height);
            float center = width / 2;
            float buttonsTop = height / 2 + 1;
            float buttonsBottom = Math.min(height - 6, buttonsTop + 32);
            float groupHalf = Math.min(132, center - 9);
            cancel = new RectF(center - groupHalf, buttonsTop, center - 4, buttonsBottom);
            confirm = new RectF(center + 4, buttonsTop, center + groupHalf, buttonsBottom);
            previous = new RectF(9, height - 23, 39, height - 4);
            next = new RectF(75, height - 23, 106, height - 4);

            float left = 10;
            float available = Math.max(0, width - 47 - left);
            float tagWidth = Math.min(38, Math.max(0, available * 0.38f));
            float remaining = Math.max(0, available - tagWidth - 5);
            boolean triple = remaining >= 176;
            boolean dual = !triple && remaining >= 96;
            float chipWidth = triple ? Math.min(52, (remaining - 10) / 3)
                    : dual ? Math.min(58, (remaining - 5) / 2) : Math.min(58, remaining);
            modeTag = new RectF(left, 6, left + tagWidth, 26);
            analyze = new RectF(modeTag.right + 5, 4, modeTag.right + 5 + chipWidth, 27);
            audio = dual || triple
                    ? new RectF(analyze.right + 5, 4, analyze.right + 5 + chipWidth, 27)
                    : new RectF(analyze.right, 4, analyze.right, 27);
            subtitle = triple
                    ? new RectF(audio.right + 5, 4, audio.right + 5 + chipWidth, 27)
                    : new RectF(audio.right, 4, audio.right, 27);
            dualActions = dual || triple;
            tripleActions = triple;

            bodyTop = BODY_TOP;
            bodyBottom = Math.max(bodyTop, height - BODY_BOTTOM_INSET);
        }
    }


    private static final class PagedText {
        private static final int LEFT = 14;
        private final StaticLayout text;
        private final ArrayList<Integer> starts = new ArrayList<>();
        private final int page;
        private final float top;
        private final float bottom;

        PagedText(String body, int offset, CardLayout card) {
            top = card.bodyTop;
            bottom = card.bodyBottom;
            TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(WINDOW_INK);
            paint.setTextSize(card.width >= 230 && bottom - top >= 60 ? 15 : 13);
            text = StaticLayout.Builder.obtain(body, 0, body.length(), paint,
                    Math.max(1, (int) card.width - 2 * LEFT))
                    .setIncludePad(false)
                    .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                    .setLineSpacing(bottom - top >= 60 ? 3 : 1, 1)
                    .build();
            int limit = Math.max(0, Math.min(offset, body.length()));
            int currentLine = text.getLineForOffset(limit);
            int currentPage = 0;
            int line = 0;
            while (line < text.getLineCount()) {
                if (line <= currentLine) {
                    currentPage = starts.size();
                }
                starts.add(line);
                int next = line + 1;
                while (next < text.getLineCount()
                        && text.getLineTop(next + 1) - text.getLineTop(line) <= bottom - top) {
                    next++;
                }
                line = next;
            }
            page = currentPage;
        }

        boolean hasPages() {
            return starts.size() > 1;
        }

        int offsetForPage(int index) {
            return text.getLineStart(starts.get(index));
        }

        void draw(Canvas canvas, CardLayout card, Paint paint, int accent, int color) {
            text.getPaint().setColor(color);
            int saved = canvas.save();
            int startTop = text.getLineTop(starts.get(page));
            int endLine = hasPages() && page + 1 < starts.size() ? starts.get(page + 1) : text.getLineCount();
            canvas.clipRect(LEFT, top, card.width - LEFT, Math.min(bottom, top + text.getLineTop(endLine) - startTop));
            canvas.translate(LEFT, top - startTop);
            text.draw(canvas);
            canvas.restoreToCount(saved);
            if (hasPages()) {
                fill(canvas, paint, card.previous.left, card.previous.top, card.previous.right,
                        card.previous.bottom - 2, 6, 0x30ffffff);
                fill(canvas, paint, card.next.left, card.next.top, card.next.right,
                        card.next.bottom - 2, 6, 0x30ffffff);
                paint.setTextAlign(Paint.Align.CENTER);
                canvasText(canvas, paint, "‹", card.previous.centerX(), card.height - 8, 16,
                        page == 0 ? WINDOW_MUTED : accent, true);
                canvasText(canvas, paint, (page + 1) + "/" + starts.size(), 57, card.height - 9, 10, WINDOW_MUTED, false);
                canvasText(canvas, paint, "›", card.next.centerX(), card.height - 8, 16,
                        page + 1 == starts.size() ? WINDOW_MUTED : accent, true);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }
    }

    private void drawFloatingCard(Canvas canvas, String mode, boolean confirmingClose, CardLayout card,
            PagedText content) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int[] palette = PALETTES[paletteIndex];
        float width = card.width;
        float height = card.height;
        float radius = roundCorners ? (height < 76 ? 13 : 17) : 3f;
        fill(canvas, paint, 3, 3, width - 3, height - 2, radius, 0x41000000);
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(0, 0, width, height, palette[0], palette[1], Shader.TileMode.CLAMP));
        canvas.drawRoundRect(1, 1, width - 1, height - 4, radius, radius, paint);
        paint.setShader(null);
        if (edgeHighlight) {
            outline(canvas, paint, 2, 2, width - 2, height - 5, radius - 1, palette[2]);
        }
        if (confirmingClose) {
            paint.setTextAlign(Paint.Align.CENTER);
            canvasText(canvas, paint, "关闭小窗？", width / 2, card.cancel.top - 6, 15, WINDOW_INK, true);
            fill(canvas, paint, card.cancel.left, card.cancel.top, card.cancel.right, card.cancel.bottom, 9, palette[4]);
            fill(canvas, paint, card.confirm.left, card.confirm.top, card.confirm.right, card.confirm.bottom, 9, palette[5]);
            canvasText(canvas, paint, "取消", card.cancel.centerX(), card.cancel.centerY() + 4, 13, WINDOW_INK, true);
            canvasText(canvas, paint, "关闭", card.confirm.centerX(), card.confirm.centerY() + 4, 13, ACCENT_INK, true);
            return;
        }

        paint.setStrokeWidth(1);
        paint.setColor(palette[2]);
        canvas.drawLine(11, card.bodyTop - 2, width - 11, card.bodyTop - 2, paint);
        paint.setColor(palette[5]);
        canvas.drawLine(14, card.bodyTop - 2, 39, card.bodyTop - 2, paint);
        drawHeader(canvas, card, paint, palette);
        if (content == null) {
            drawEmptyCard(canvas, mode, card, paint, palette);
        } else if (card.bodyBottom - card.bodyTop < 18) {
            canvasText(canvas, paint, "拖动右下角放大", 14, card.bodyTop + 14, 12, WINDOW_MUTED, false);
        } else {
            content.draw(canvas, card, paint, palette[5], analysisShown && analysisFailed ? WINDOW_WARN : WINDOW_INK);
        }

        float closeX = card.closeHit.centerX();
        float closeY = 18;
        fill(canvas, paint, closeX - 11, closeY - 11, closeX + 11, closeY + 11, 7, palette[4]);
        outline(canvas, paint, closeX - 11, closeY - 11, closeX + 11, closeY + 11, 7, palette[2]);
        paint.setColor(palette[5]);
        paint.setStrokeWidth(1.5f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(closeX - 4, closeY - 4, closeX + 4, closeY + 4, paint);
        canvas.drawLine(closeX + 4, closeY - 4, closeX - 4, closeY + 4, paint);
        canvas.drawLine(width - 27, height - 10, width - 15, height - 22, paint);
        canvas.drawLine(width - 19, height - 10, width - 12, height - 17, paint);
    }

    private void drawHeader(Canvas canvas, CardLayout card, Paint paint, int[] palette) {
        boolean canSwap = (!analysisResult.isEmpty() || subtitleText.length() > 0) && !analysisPending;
        paint.setStyle(Paint.Style.FILL);
        fill(canvas, paint, card.modeTag.left, card.modeTag.top, card.modeTag.right, card.modeTag.bottom, 6, palette[4]);
        if (canSwap) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1);
            paint.setColor(palette[5]);
            canvas.drawRoundRect(card.modeTag, 6, 6, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        String tag = subtitleShown ? "字幕" : !analysisShown ? "便签" : audioSource ? "听音" : "识图";
        canvasText(canvas, paint, tag, card.modeTag.centerX(),
                card.modeTag.centerY() + 4, 11, canSwap ? palette[5] : WINDOW_MUTED, true);

        boolean ready = ScreenCaptureService.isActive() && !analysisPending;
        if (!modelImage && modelAudio) {
            drawActionChip(canvas, card.analyze, "听音", ready, paint, palette);
        } else {
            if (modelImage) {
                drawActionChip(canvas, card.analyze, "识图", ready, paint, palette);
            }
            if (modelAudio && card.dualActions) {
                drawActionChip(canvas, card.audio, "听音", ready, paint, palette);
            }
        }
        if (modelAudio && card.tripleActions) {
            drawActionChip(canvas, card.subtitle, subtitleActive ? "停字幕" : "字幕",
                    ScreenCaptureService.isActive(), paint, palette);
        }
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawActionChip(Canvas canvas, RectF rect, String text, boolean enabled,
            Paint paint, int[] palette) {
        fill(canvas, paint, rect.left, rect.top, rect.right, rect.bottom, 6, enabled ? palette[5] : palette[4]);
        if (!enabled) {
            outline(canvas, paint, rect.left, rect.top, rect.right, rect.bottom, 6, palette[2]);
        }
        canvasText(canvas, paint, text, rect.centerX(), rect.centerY() + 4, 11,
                enabled ? ACCENT_INK : WINDOW_MUTED, true);
    }

    private void drawEmptyCard(Canvas canvas, String mode, CardLayout card, Paint paint, int[] palette) {
        float width = card.width;
        float bodyHeight = card.bodyBottom - card.bodyTop;
        float center = (card.bodyTop + card.bodyBottom) / 2;
        String heading = "skip".equals(mode) ? "隐私小窗" : "普通小窗";
        if (width < 179 || bodyHeight < 42) {
            paint.setTextAlign(Paint.Align.CENTER);
            canvasText(canvas, paint, heading, width / 2, center + 5, 15, WINDOW_INK, true);
            paint.setTextAlign(Paint.Align.LEFT);
            return;
        }
        float tile = Math.min(46, Math.max(26, bodyHeight - 8));
        float tileTop = center - tile / 2;
        fill(canvas, paint, 15, tileTop, 15 + tile, tileTop + tile, 12, palette[3]);
        lock(canvas, paint, 15 + (tile - 22) / 2, tileTop + (tile - 24) / 2, palette[5]);
        float textLeft = 15 + tile + 11;
        canvasText(canvas, paint, heading, textLeft, center + 1,
                bodyHeight >= 76 && width >= 212 ? 19 : 16, WINDOW_INK, true);
        if (bodyHeight >= 62 && width >= 200) {
            boolean concise = width < 230;
            String subtitle = modelImage && ScreenCaptureService.isActive()
                    ? (concise ? "点「识图」分析" : "点「识图」分析当前画面")
                    : (concise ? "仅本机可见" : "仅在本机屏幕显示");
            canvasText(canvas, paint, subtitle, textLeft, center + 20, 12, WINDOW_MUTED, false);
        }
    }

    private final class SettingIcon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final SettingsPage page;

        SettingIcon(SettingsPage page) {
            super(ProbeActivity.this);
            this.page = page;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.scale(getWidth() / 40f, getHeight() / 40f);
            fill(canvas, paint, 0, 0, 40, 40, 7, 0xffe7eadc);
            outline(canvas, paint, 0.5f, 0.5f, 39.5f, 39.5f, 7, 0xffc6ceb5);
            if (page == SettingsPage.PRIVACY) {
                lock(canvas, paint, 9, 8, ACCENT);
                return;
            }
            paint.setColor(ACCENT);
            paint.setStrokeWidth(1.5f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            if (page == SettingsPage.ANALYSIS) {
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(10, 12, 30, 28, 3, 3, paint);
                canvas.drawLine(13, 20, 27, 20, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(20, 20, 2.4f, paint);
                return;
            }
            for (int i = 0; i < 3; i++) {
                int y = 13 + i * 7;
                canvas.drawLine(10, y, 30, y, paint);
                canvas.drawCircle(i == 1 ? 24 : 16, y, 2.4f, paint);
            }
        }
    }

    private static void lock(Canvas canvas, Paint paint, float x, float y, int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.65f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawArc(new RectF(x + 6, y + 3, x + 16, y + 15), 180, 180, false, paint);
        canvas.drawRoundRect(x + 3, y + 9, x + 19, y + 22, 3, 3, paint);
        canvas.drawLine(x + 11, y + 14, x + 11, y + 17, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static void fill(Canvas canvas, Paint paint, float left, float top, float right, float bottom, float radius, int color) {
        paint.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
    }

    private static void outline(Canvas canvas, Paint paint, float left, float top, float right, float bottom, float radius, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1);
        fill(canvas, paint, left, top, right, bottom, radius, color);
        paint.setStyle(Paint.Style.FILL);
    }

    private static void canvasText(Canvas canvas, Paint paint, String text, float x, float y, int size, int color, boolean bold) {
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(size);
        paint.setColor(color);
        canvas.drawText(text, x, y, paint);
    }

    private LinearLayout column() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private void add(LinearLayout column, View view, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height);
        params.topMargin = dp(margin);
        column.addView(view, params);
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private TextView action(String text, int color, int ink, int border) {
        TextView view = label(text, 14, ink, true);
        view.setGravity(Gravity.CENTER);
        view.setFocusable(true);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x20546139), rounded(color, border, 11), null));
        return view;
    }

    private TextView accentAction(String text) {
        TextView view = action(text, 0xffc4ce9a, ACCENT_INK, 0);
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xffe3e9ca, 0xffbcc791});
        surface.setCornerRadius(dp(11));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x21546139), surface, null));
        return view;
    }

    private GradientDrawable rounded(int color, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (border != 0) {
            shape.setStroke(dp(1), border);
        }
        return shape;
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    /** 新版 HTML 界面与原生之间的桥，方法名/返回值与新版 UI 一致。 */
    private final class ShellBridge {

        @JavascriptInterface
        public String getState() {
            try {
                JSONObject state = new JSONObject();
                state.put("theme", preferences.getInt("theme", 0) == 1 ? "night" : "day");
                state.put("windowOpen", overlay != null);
                state.put("captureMode", captureMode == CAPTURE_SKIPPED ? "skip"
                        : (captureMode == CAPTURE_SECURE ? "secure" : "none"));
                state.put("status", statusText);
                state.put("textZoom", preferences.getInt("webTextZoom", 100));
                JSONObject stats = new JSONObject();
                stats.put("blockCount", preferences.getInt("stat_blockCount", 0));
                stats.put("protectedMs", preferences.getLong("stat_protectedMs", 0L));
                stats.put("scanCount", preferences.getInt("stat_scanCount", 0));
                stats.put("lastScanAt", preferences.getLong("stat_lastScan", 0L));
                state.put("stats", stats);
                state.put("sessions", stats.getInt("blockCount"));
                state.put("scanCount", stats.getInt("scanCount"));
                long protectedMs = stats.getLong("protectedMs");
                long minutes = protectedMs / 60000L;
                state.put("protectTime", minutes >= 60
                        ? (minutes / 60) + " 小时 " + (minutes % 60) + " 分"
                        : minutes + " 分钟");
                state.put("quality", preferences.getString("renderQuality", "medium"));
                state.put("screenAuthorized", ScreenCaptureService.isActive());
                JSONObject settings = new JSONObject();
                for (String key : new String[]{"bootStart", "hideIcon", "riskAlert",
                        "lowDisturb", "autoStart", "hideStatusInfo"}) {
                    settings.put(key, preferences.getBoolean("web_" + key, false));
                }
                state.put("settings", settings);
                return state.toString();
            } catch (Exception error) {
                return "{}";
            }
        }

        @JavascriptInterface
        public boolean setSetting(String key, boolean value) {
            preferences.edit().putBoolean("web_" + key, value).apply();
            applyWebSetting(key, value);
            return true;
        }

        @JavascriptInterface
        public void saveTheme(String theme) {
            preferences.edit().putInt("theme", "night".equals(theme) ? 1 : 0).apply();
        }

        @JavascriptInterface
        public void saveUiPref(String key, String value) {
            preferences.edit().putString("ui_" + key, value).apply();
        }

        @JavascriptInterface
        public String getUiPrefs() {
            org.json.JSONObject o = new org.json.JSONObject();
            try {
                o.put("scheme", preferences.getString("ui_scheme", "auto"));
                o.put("accent", preferences.getString("ui_accent", "#A94E6B"));
                o.put("wallpaper", preferences.getString("ui_wallpaper", "paper"));
                o.put("icons", preferences.getString("ui_icons", "line"));
                o.put("font", preferences.getString("ui_font", "m"));
            } catch (Exception ignored) {
            }
            return o.toString();
        }

        @JavascriptInterface
        public void setQuality(String quality) {
            preferences.edit().putString("renderQuality", quality).apply();
        }

        @JavascriptInterface
        public void setTextZoom(int zoom) {
            final int clamped = Math.max(80, Math.min(200, zoom));
            preferences.edit().putInt("webTextZoom", clamped).apply();
            runOnUiThread(() -> {
                if (webView != null) {
                    webView.getSettings().setTextZoom(clamped);
                }
            });
        }

        @JavascriptInterface
        public void openWindow() {
            runOnUiThread(() -> showOverlay("skip"));
        }

        @JavascriptInterface
        public void closeWindow() {
            runOnUiThread(ProbeActivity.this::closeOverlay);
        }

        @JavascriptInterface
        public void requestScreenCapture() {
            runOnUiThread(() -> {
                android.media.projection.MediaProjectionManager manager =
                        getSystemService(android.media.projection.MediaProjectionManager.class);
                if (manager == null) {
                    return;
                }
                startActivityForResult(manager.createScreenCaptureIntent(), SCREEN_CONSENT);
            });
        }

        @JavascriptInterface
        public void analyzeScreen() {
            runOnUiThread(ProbeActivity.this::analyzeScreen);
        }

        @JavascriptInterface
        public void toggleSubtitles() {
            subtitlesEnabled = !subtitlesEnabled;
            preferences.edit().putBoolean("subtitles", subtitlesEnabled).apply();
        }

        @JavascriptInterface
        public void openPermissionSettings() {
            runOnUiThread(() -> startActivity(new Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()))));
        }

        @JavascriptInterface
        public void showToast(String text) {
            runOnUiThread(() -> android.widget.Toast.makeText(
                    ProbeActivity.this, text, android.widget.Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public void goBack() {
            runOnUiThread(() -> {
                if (webView != null) {
                    webView.evaluateJavascript(
                            "window.__seransShowPage&&window.__seransShowPage(0)", null);
                }
            });
        }

        /** 新增：保存识图用的模型与 API 配置（旧版「模型与 API 设置」的能力）。 */
        @JavascriptInterface
        public boolean saveAnalysisConfig(String endpoint, String apiKey, String model) {
            try {
                AnalysisProvider.Profile current = AnalysisProvider.load(ProbeActivity.this);
                AnalysisProvider.save(ProbeActivity.this, new AnalysisProvider.Profile(
                        endpoint == null || endpoint.trim().isEmpty() ? current.endpoint : endpoint.trim(),
                        model == null ? current.model : model.trim(),
                        apiKey == null ? current.apiKey : apiKey.trim(),
                        current.prompt, true, current.audioInput, current.maxTokens));
                runOnUiThread(() -> updateStatus("模型配置已保存"));
                return true;
            } catch (Exception error) {
                return false;
            }
        }

        /** 新增：读取当前配置（apiKey 只回是否已填，不回明文）。 */
        @JavascriptInterface
        public String getAnalysisConfig() {
            try {
                AnalysisProvider.Profile profile = AnalysisProvider.load(ProbeActivity.this);
                JSONObject json = new JSONObject();
                json.put("endpoint", profile.endpoint);
                json.put("model", profile.model);
                json.put("hasKey", profile.apiKey != null && !profile.apiKey.isEmpty());
                return json.toString();
            } catch (Exception error) {
                return "{}";
            }
        }

        /** 新增：小窗配色与透明度（旧版外观页的能力）。 */
        @JavascriptInterface
        public void setOverlayStyle(int colorIndex, int opacity) {
            paletteIndex = colorIndex;
            opacityPercent = Math.max(30, Math.min(100, opacity));
            preferences.edit().putInt("color", paletteIndex)
                    .putInt("opacity", opacityPercent).apply();
            runOnUiThread(ProbeActivity.this::redrawOverlay);
        }

        @JavascriptInterface
        public void setRoundCorners(boolean value) {
            roundCorners = value;
            preferences.edit().putBoolean("roundCorners", value).apply();
            runOnUiThread(ProbeActivity.this::redrawOverlay);
        }

        @JavascriptInterface
        public void setEdgeHighlight(boolean value) {
            edgeHighlight = value;
            preferences.edit().putBoolean("edgeHighlight", value).apply();
            runOnUiThread(ProbeActivity.this::redrawOverlay);
        }

        @JavascriptInterface
        public String getOverlayStyle() {
            try {
                JSONObject json = new JSONObject();
                json.put("color", paletteIndex);
                json.put("opacity", opacityPercent);
                json.put("roundCorners", preferences.getBoolean("web_roundCorners", true));
                json.put("edgeHighlight", preferences.getBoolean("web_edgeHighlight", true));
                return json.toString();
            } catch (Exception error) {
                return "{}";
            }
        }
    }

    private boolean subtitlesEnabled;

    private void applyWebSetting(String key, boolean value) {
        if ("lowDisturb".equals(key)) {
            opacityPercent = value ? 70 : 100;
            preferences.edit().putInt("opacity", opacityPercent).apply();
        } else if ("roundCorners".equals(key)) {
            roundCorners = value;
        } else if ("edgeHighlight".equals(key)) {
            edgeHighlight = value;
        }
        redrawOverlay();
    }

    private void pushState() {
        if (webView == null) {
            return;
        }
        webView.post(() -> webView.evaluateJavascript(
                "window.__seransRefreshStats&&window.__seransRefreshStats()", null));
    }

}
