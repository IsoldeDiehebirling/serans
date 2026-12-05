package local.seransate;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.app.NotificationManager;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceControl;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.IntConsumer;

public final class ProbeActivity extends Activity {
    private static final String TAG = "CaptureProbe";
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
    private static final int CARD_WIDTH = 240;
    private static final int CARD_PAD = 14;
    private static final int CARD_RADIUS = 20;
    private static final int HEAD_H = 42;
    private static final int BODY_H = 52;
    private static final int FOOT_H = 30;
    private static final int CARD_HEIGHT = HEAD_H + BODY_H + FOOT_H;
    private static final int TOUCH_DP = 48;
    private static final float TITLE_SP = 13f;
    private static final float BODY_SP = 11.5f;
    private static final float CHIP_SP = 11f;
    private static final float PILL_SP = 13f;
    private static final int COLOR_SURFACE = 0xEB181412;
    private static final int COLOR_STROKE = 0x17FFFFFF;
    private static final int BALL_DIAMETER = 40;
    private static final int PILL_WIDTH = 96;
    private static final int PILL_HEIGHT = 40;
    private static final int FORM_MS = 260;
    private static final int CONTENT_FADE_MS = 120;
    private static final int PROTECTED_COLOR = 0xff58c08a;
    private static final int ANALYZING_COLOR = 0xffe8a46b;
    private static final int FAILED_COLOR = 0xffe06b6b;
    private static final int MIN_WIDTH = 144;
    private static final int MIN_HEIGHT = 2 * TOUCH_DP;
    private static final int MIN_OPACITY = 25;
    private static final int SUBTITLE_CHUNK_SECONDS = 3;
    private static final int SUBTITLE_MAX_CHARS = 8000;
    private static final int AUDIO_PERMISSION_REQUEST = 32;
    private static final int AUDIO_SECONDS = 12;
    private static final int CAPTURE_NONE = 0;
    private static final int CAPTURE_SKIPPED = 1;
    private static final int CAPTURE_SECURE = 2;
    private static final String OVERLAY_POSITION_X = "overlayPositionX";
    private static final String OVERLAY_POSITION_Y = "overlayPositionY";
    private static final String COMPATIBILITY_WINDOW = "compatibilityWindow";
    private static final int SCREEN_CONSENT = 31;
    private static final String MAGISK_PACKAGE = "com.topjohnwu.magisk";
    private static final String SHIZUKU_MANAGER = "moe.shizuku.privileged.api";
    private static final int WORKSPACE_CONSENT = 33;
    private static final String DEFAULT_ACCESS = "workspace";
    private static final String[] COLOR_NAMES = {"雾紫", "青绿", "雾蓝", "暖棕"};
    private static final int[] PALETTES = {0xffd3c9ff, 0xff95efdc, 0xffa5ddff, 0xffffc79d};

    private enum OverlayForm { BALL, PILL, CARD }

    private enum CardSize {
        SMALL(220, 112, "小 220×112"), MEDIUM(CARD_WIDTH, CARD_HEIGHT, "中 240×124"),
        LARGE(280, 148, "大 280×148");

        final int width;
        final int height;
        final String label;

        CardSize(int width, int height, String label) {
            this.width = width;
            this.height = height;
            this.label = label;
        }
    }

    private enum OverlayMenu { NONE, ACTIONS, SIZES }

    private enum OverlayTouch {
        BODY, HEADER, CLOSE, CANCEL, COPY, ASK_AGAIN, MORE, BACK, ANALYZE, AUDIO, SUBTITLE,
        SWAP_CONTENT, SIZES, SMALL, MEDIUM, LARGE
    }

    private FloatingCard overlay;
    private SharedPreferences preferences;
    private String note;
    private CardSize cardSize;
    private int opacityPercent;
    private int paletteIndex;
    private boolean roundCorners = true;
    private boolean edgeHighlight = true;
    private float horizontalPosition = 0.5f;
    private float verticalPosition = 0.5f;
    private volatile int captureMode = CAPTURE_NONE;
    private AlertDialog compatibilityConfirmation;
    private PrivacySessionManager privacySessions;
    private WirelessPairingUi wirelessPairing;
    private volatile boolean rootManagerAvailable;
    private static final int CLOSED_STAGE_HEIGHT = 222;
    private static final int OPEN_STAGE_HEIGHT = 177;
    private SettingsPage currentPage;
    private WebView webView;
    private volatile String statusText = "";
    private String versionName = "";
    private volatile boolean projectionConsentPending;
    private volatile String projectionStatus = "";
    private volatile String projectionError = "";
    private volatile AnalysisStatus webAnalysisStatus = new AnalysisStatus(0, false, false, false, "");
    private boolean analysisPending;
    private boolean analysisShown;
    private boolean analysisFailed;
    private boolean overlayAnalysisFailed;
    private boolean audioSource;
    private boolean modelImage = true;
    private boolean modelAudio;
    private AnalysisProvider.RequestScope analysisRequest;
    private AnalysisProvider.RequestScope overlayQuestionRequest;
    private AnalysisHistory.Source analysisSource;
    private AnalysisProvider.RequestScope subtitleRequest;
    private boolean pendingAudioAfterPermission;
    private boolean pendingSubtitlesAfterPermission;
    private boolean activityResumed;
    private volatile boolean reviewingAccess;
    private AnalysisProvider.RequestScope accessReview;
    private boolean captionsOnOpen;
    private boolean workspaceWriteRequested;
    private final JSONArray diagnostics = new JSONArray();
    private WorkspaceAccess workspace;
    private FloatingIsland island;
    private String attachedDocument;
    private volatile boolean subtitleActive;
    private boolean subtitleShown;
    private boolean subtitlePending;
    private volatile String captionPreview = "";
    private byte[] subtitleQueued;
    private final StringBuilder subtitleText = new StringBuilder();
    private String analysisResult = "";
    private final ExecutorService analysisWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService localDataWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService accountWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService catalogWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService searchWorker = Executors.newSingleThreadExecutor();
    private final Object searchLock = new Object();
    private volatile JSONObject searchState = searchState(null, false, "");
    private AnalysisProvider.RequestScope searchRequest;
    private volatile List<String> searchLinks = java.util.Collections.emptyList();
    private final Object catalogLock = new Object();
    private volatile JSONObject catalog = catalogState(null, false, false, "");
    private AnalysisProvider.RequestScope catalogRequest;
    private final Object accountLock = new Object();
    private long accountRevision;
    private volatile JSONObject accountBalance = accountState(false, null);
    private AnalysisHistory history;
    private final Runnable projectionListener = this::updateProjectionStatus;
    private final android.os.Handler windowHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable overlayPermissionCheck = new Runnable() {
        @Override
        public void run() {
            if (overlay == null || isFinishing() || isDestroyed()) {
                return;
            }
            if (Settings.canDrawOverlays(ProbeActivity.this)) {
                windowHandler.postDelayed(this, 750L);
            } else {
                refreshOverlayPermission();
            }
        }
    };
    private final AppOpsManager.OnOpChangedListener overlayPermissionListener = (op, packageName) -> {
        if (AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW.equals(op)
                && (packageName == null || getPackageName().equals(packageName))) {
            runOnUiThread(this::refreshOverlayPermission);
        }
    };

    private static final class AnalysisStatus {
        final long revision;
        final boolean pending;
        final boolean failed;
        final boolean textQuestion;
        final String result;

        AnalysisStatus(long revision, boolean pending, boolean failed, boolean textQuestion, String result) {
            this.revision = revision;
            this.pending = pending;
            this.failed = failed;
            this.textQuestion = textQuestion;
            this.result = result;
        }
    }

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
        privacySessions = new PrivacySessionManager(this, preferences, this::pushState);
        wirelessPairing = new WirelessPairingUi(this, privacySessions);
        try {
            versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // Leave the app version unavailable if Android cannot resolve its package.
        }
        horizontalPosition = readOverlayPosition(OVERLAY_POSITION_X);
        verticalPosition = readOverlayPosition(OVERLAY_POSITION_Y);
        workspace = new WorkspaceAccess(this);
        history = AnalysisHistory.get(this);
        note = preferences.getString("note", "");
        cardSize = readCardSize();
        opacityPercent = clamp(preferences.getInt("opacity", 100), MIN_OPACITY, 100);
        paletteIndex = clamp(preferences.getInt("color", 0), 0, PALETTES.length - 1);
        projectionConsentPending = state != null && state.getBoolean("projectionConsentPending");
        projectionStatus = state == null ? "" : state.getString("projectionStatus", "");
        projectionError = state == null ? "" : state.getString("projectionError", "");
        workspaceWriteRequested = state != null && state.getBoolean("workspaceWriteRequested");
        roundCorners = webStyleSetting("roundCorners");
        edgeHighlight = webStyleSetting("edgeHighlight");
        try {
            AnalysisProvider.Profile saved = AnalysisProvider.load(this);
            modelImage = saved.imageInput;
            modelAudio = saved.audioInput;
        } catch (IOException ignored) {
            // 配置读不出来时按默认能力渲染，用户重填一次即可。
        }
        applyShellTheme(preferences.getInt("theme", 1) == 1);
        island = new FloatingIsland(this, () -> preferences.getBoolean("web_reduceMotion", false),
                () -> requestPrivacyWindow(true));
        island.setEnabled(preferences.getBoolean("web_island", false));
        getSystemService(AppOpsManager.class).startWatchingMode(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, getPackageName(), overlayPermissionListener);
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
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        island.setSuspended(true);
        rootManagerAvailable = magiskLaunchIntent() != null;
        privacySessions.refresh();
        refreshOverlayPermission();
        switch (RootPrivacyInstrumentation.takePendingOpen()) {
            case READY:
                privacySessions.confirmSession();
                showOverlay("skip", false);
                break;
            case UNSUPPORTED:
                privacySessions.unsupportedSession();
                updateStatus("当前系统无法在严格小窗会话中提供截图排除。");
                break;
            case NONE:
                break;
        }
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        island.setSuspended(false);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("projectionConsentPending", projectionConsentPending);
        state.putString("projectionStatus", projectionStatus);
        state.putString("projectionError", projectionError);
        state.putBoolean("workspaceWriteRequested", workspaceWriteRequested);
        super.onSaveInstanceState(state);
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript(
                    "window.__seransGoBack ? window.__seransGoBack() : false", handled -> {
                        if ("false".equals(handled) && !isFinishing()) {
                            if (overlay == null && !preferences.getBoolean("web_island", false)) {
                                super.onBackPressed();
                            } else {
                                moveTaskToBack(true);
                            }
                        }
                    });
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        getSystemService(AppOpsManager.class).stopWatchingMode(overlayPermissionListener);
        if (compatibilityConfirmation != null) {
            compatibilityConfirmation.dismiss();
        }
        wirelessPairing.cancel();
        privacySessions.close();
        island.release();
        ScreenCaptureService.removeStateListener(projectionListener);
        WebView view = webView;
        webView = null;
        if (view != null) {
            view.removeJavascriptInterface("SeransBridge");
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            view.destroy();
        }
        closeOverlay();
        cancelAccessReview();
        cancelMediaWork(true);
        analysisWorker.shutdownNow();
        localDataWorker.shutdown();
        accountWorker.shutdownNow();
        clearCatalog();
        catalogWorker.shutdownNow();
        cancelSearch();
        searchWorker.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == WORKSPACE_CONSENT) {
            if (resultCode == RESULT_OK && data != null) {
                boolean writable = workspaceWriteRequested && "full".equals(accessMode());
                localDataWorker.execute(() -> {
                    try {
                        workspace.acceptDirectory(data, writable);
                        addDiagnostic("已更新工作区授权");
                        runOnUiThread(this::openWorkspace);
                    } catch (IOException | JSONException error) {
                        runOnUiThread(() -> updateStatus(error.getMessage()));
                    }
                });
            }
            workspaceWriteRequested = false;
            return;
        }
        if (requestCode != SCREEN_CONSENT) {
            return;
        }
        projectionConsentPending = false;
        if (resultCode != RESULT_OK || data == null) {
            setProjectionStatus("cancelled", "");
            return;
        }
        try {
            ScreenCaptureService.start(this, resultCode, data);
            setProjectionStatus("", "");
        } catch (RuntimeException error) {
            setProjectionStatus("failed", "");
        }
    }

    private void buildControls() {
        boolean night = preferences.getInt("theme", 1) == 1;
        int textZoom = clamp(preferences.getInt("webTextZoom", 100), 80, 200);
        webView = WebShell.create(this, new ShellBridge(), night, textZoom);
        setContentView(webView);
        currentPage = SettingsPage.HOME;
    }

    private void applyShellTheme(boolean night) {
        int color = night ? 0xff221c17 : 0xffeee8df;
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        getWindow().getDecorView().setSystemUiVisibility(night ? 0 :
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void updateProjectionStatus() {
        if (!ScreenCaptureService.isActive()) {
            cancelMediaWork();
            String error = ScreenCaptureService.getLastError();
            if (error != null) {
                projectionStatus = "failed";
                projectionError = error;
            }
        } else {
            projectionStatus = "";
            projectionError = "";
        }
        redrawOverlay();
        pushState();
    }

    private void toggleProjection() {
        if (ScreenCaptureService.isActive()) {
            cancelMediaWork();
            ScreenCaptureService.stop(this);
            setProjectionStatus("stopped", "");
            return;
        }
        if (projectionConsentPending) {
            return;
        }
        if ("web".equals(accessMode())) {
            setProjectionStatus("failed", "当前对话只能联网搜索。请先切换对话权限。");
            return;
        }
        try {
            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            Intent consent = Build.VERSION.SDK_INT >= 34 && "full".equals(accessMode())
                    ? manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                    : manager.createScreenCaptureIntent();
            projectionConsentPending = true;
            setProjectionStatus("pending", "");
            startActivityForResult(consent, SCREEN_CONSENT);
        } catch (RuntimeException error) {
            projectionConsentPending = false;
            setProjectionStatus("failed", "");
        }
    }

    private void setProjectionStatus(String status, String error) {
        projectionStatus = status;
        projectionError = error;
        pushState();
    }

    void analyzeScreen() {
        analyzeScreen(null, AnalysisHistory.Source.SCREEN);
    }

    private void analyzeScreen(String question, AnalysisHistory.Source source) {
        if (captureMode == CAPTURE_SECURE) {
            updateStatus("请先关闭兼容小窗，再识图，以免截屏被拦截或出现黑块。");
            return;
        }
        authorizeMedia("按需读取一帧屏幕图像", () -> analyzeAuthorizedScreen(question, source));
    }

    private void analyzeAuthorizedScreen(String question, AnalysisHistory.Source source) {
        if (captureMode == CAPTURE_SECURE) {
            updateStatus("请先关闭兼容小窗，再识图，以免截屏被拦截或出现黑块。");
            return;
        }
        if (!canStartAnalysis()) {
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
        analysisSource = source;
        analysisPending = true;
        analysisFailed = false;
        audioSource = false;
        showAnalysisText("正在分析当前画面…");
        ScreenCaptureService.capture(new ScreenCaptureService.CaptureCallback() {
            @Override
            public void onCaptured(byte[] jpeg) {
                Log.i(TAG, "Captured " + (jpeg == null ? -1 : jpeg.length) + " bytes");
                if (analysisRequest != request || !ScreenCaptureService.isActive()) {
                    return;
                }
                submitAnalysis(request, profile, source,
                        () -> AnalysisProvider.analyzeResult(profile, jpeg, request, question),
                        "分析无法启动，请重试。");
            }

            @Override
            public void onError(String message) {
                if (ScreenCaptureService.OBSCURED_FRAME.equals(message)) {
                    addDiagnostic("屏幕采集画面超过三分之二接近纯黑");
                }
                Log.w(TAG, "Capture failed: " + message);
                failAnalysis(request, message);
            }
        });
    }

    private void transcribeScreen() {
        authorizeMedia("录取一段系统播放音频", this::transcribeAuthorizedScreen);
    }

    private void transcribeAuthorizedScreen() {
        if (!canStartAnalysis()) {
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
        analysisSource = AnalysisHistory.Source.WINDOW_AUDIO;
        analysisPending = true;
        analysisFailed = false;
        audioSource = true;
        showAnalysisText("正在听取屏幕声音…");
        ScreenCaptureService.captureAudio(AUDIO_SECONDS, new ScreenCaptureService.AudioCallback() {
            @Override
            public void onCaptured(byte[] wav) {
                Log.i(TAG, "Audio captured " + (wav == null ? -1 : wav.length) + " bytes");
                if (analysisRequest != request || !ScreenCaptureService.isActive()) {
                    return;
                }
                showAnalysisText("正在识别声音…");
                submitAnalysis(request, profile, AnalysisHistory.Source.WINDOW_AUDIO,
                        () -> AnalysisProvider.transcribeSearchResult(profile, wav, request),
                        "听音无法启动，请重试。");
            }

            @Override
            public void onError(String message) {
                Log.w(TAG, "Audio capture failed: " + message);
                failAnalysis(request, message);
            }
        });
    }

    private void askTextQuestion(String question, String context) {
        askTextQuestion(question, context, false);
    }

    private void askTextQuestion(String question, String context, boolean showInWindow) {
        if (!canStartAnalysis()) {
            return;
        }
        if (question.isEmpty()) {
            finishAnalysis("请先输入问题。", true, !showInWindow);
            return;
        }
        AnalysisProvider.Profile profile = profileForCapture(!showInWindow);
        if (profile == null) {
            return;
        }
        AnalysisProvider.RequestScope request = new AnalysisProvider.RequestScope();
        analysisRequest = request;
        analysisSource = AnalysisHistory.Source.QUESTION;
        analysisPending = true;
        analysisFailed = false;
        if (showInWindow) {
            overlayQuestionRequest = request;
            audioSource = false;
            showAnalysisText("正在回答…");
        } else {
            publishAnalysisStatus(false, "正在回答…", true);
        }
        submitAnalysis(request, profile, analysisSource,
                () -> AnalysisProvider.askTextResult(profile, question, context, request), "问答无法启动，请重试。");
    }

    private AnalysisProvider.Profile profileForCapture() {
        return profileForCapture(false);
    }

    private AnalysisProvider.Profile profileForCapture(boolean textQuestion) {
        try {
            AnalysisProvider.Profile profile = AnalysisProvider.load(this);
            if (profile.endpoint.isEmpty() || profile.model.isEmpty()) {
                throw new IOException("请先在「模型与 API 设置」填写服务地址和模型。");
            }
            return profile;
        } catch (IOException error) {
            finishAnalysis(error.getMessage(), true, textQuestion);
            return null;
        }
    }

    private interface AnalysisWork {
        AnalysisProvider.AnalysisResult run() throws IOException;
    }

    private void submitAnalysis(AnalysisProvider.RequestScope request, AnalysisProvider.Profile profile,
            AnalysisHistory.Source source, AnalysisWork work, String rejectedMessage) {
        try {
            analysisWorker.execute(() -> {
                try {
                    AnalysisProvider.AnalysisResult result = work.run();
                    runOnUiThread(() -> completeAnalysis(request, profile, source, result));
                } catch (IOException error) {
                    runOnUiThread(() -> failAnalysis(request, error.getMessage()));
                }
            });
        } catch (RejectedExecutionException ignored) {
            failAnalysis(request, rejectedMessage);
        }
    }

    private void failAnalysis(AnalysisProvider.RequestScope request, String message) {
        if (analysisRequest == request) {
            boolean textQuestion = analysisSource == AnalysisHistory.Source.QUESTION && overlayQuestionRequest != request;
            overlayQuestionRequest = null;
            analysisRequest = null;
            analysisSource = null;
            finishAnalysis(message, true, textQuestion);
        }
    }

    private void completeAnalysis(AnalysisProvider.RequestScope request, AnalysisProvider.Profile profile,
            AnalysisHistory.Source source, AnalysisProvider.AnalysisResult result) {
        if (analysisRequest != request || isDestroyed()) {
            return;
        }
        analysisRequest = null;
        analysisSource = null;
        boolean textQuestion = source == AnalysisHistory.Source.QUESTION && overlayQuestionRequest != request;
        overlayQuestionRequest = null;
        if (result.answer == null || result.answer.trim().isEmpty()) {
            finishAnalysis(result.answer, true, textQuestion);
            return;
        }
        long timestamp = System.currentTimeMillis();
        String question = result.question == null ? "" : result.question.trim();
        try {
            localDataWorker.execute(() -> {
                try {
                    history.append(timestamp, source, question, profile, result);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Unable to store local analysis history");
                }
                runOnUiThread(() -> finishAnalysis(result.answer, false, textQuestion));
            });
        } catch (RejectedExecutionException ignored) {
            Log.w(TAG, "Local analysis history worker is unavailable");
            finishAnalysis(result.answer, false, textQuestion);
        }
    }

    private void stopSubtitleSession() {
        AnalysisProvider.RequestScope request = subtitleRequest;
        subtitleRequest = null;
        subtitleActive = false;
        subtitlePending = false;
        subtitleQueued = null;
        if (subtitleText.length() == 0) {
            subtitleShown = false;
        }
        if (request != null) {
            ScreenCaptureService.stopSubtitles();
            request.cancel();
        }
    }

    private void cancelMediaWork() {
        cancelMediaWork(false);
    }

    private void cancelMediaWork(boolean includeTextQuestion) {
        stopSubtitleSession();
        pendingAudioAfterPermission = false;
        pendingSubtitlesAfterPermission = false;
        boolean textQuestion = analysisSource == AnalysisHistory.Source.QUESTION && overlayQuestionRequest == null;
        if (analysisRequest != null && (includeTextQuestion || !textQuestion)) {
            analysisRequest.cancel();
            overlayQuestionRequest = null;
            analysisRequest = null;
            analysisSource = null;
            analysisPending = false;
            analysisFailed = true;
            if (!textQuestion) {
                ScreenCaptureService.cancelPendingCapture();
                analysisShown = false;
                analysisResult = "";
            }
            publishAnalysisStatus(true, "已取消本次分析。", textQuestion);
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
                startAuthorizedSubtitles();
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
            transcribeAuthorizedScreen();
        } else {
            finishAnalysis("没有麦克风权限，无法听取屏幕声音。", true);
        }
    }

    private void finishAnalysis(String text, boolean failed) {
        finishAnalysis(text, failed, false);
    }

    private void finishAnalysis(String text, boolean failed, boolean textQuestion) {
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
            message = TextBoundaries.prefix(message, ANALYSIS_MAX_CHARS) + "…";
        }
        Log.i(TAG, "Analysis finished failed=" + analysisFailed + " chars=" + message.length());
        if (textQuestion) {
            publishAnalysisStatus(true, message, true);
        } else {
            showAnalysisText(message);
        }
    }

    private void showAnalysisText(String text) {
        analysisResult = text;
        overlayAnalysisFailed = analysisFailed;
        subtitleShown = false;
        analysisShown = true;
        resetOverlayScroll();
        publishAnalysisStatus(!analysisPending, text);
    }

    private void publishAnalysisStatus(boolean finished, String result) {
        publishAnalysisStatus(finished, result, false);
    }

    private void publishAnalysisStatus(boolean finished, String result, boolean textQuestion) {
        long revision = webAnalysisStatus.revision + (finished ? 1 : 0);
        webAnalysisStatus = new AnalysisStatus(revision, analysisPending, analysisFailed, textQuestion, result);
        pushState();
    }

    private boolean canStartAnalysis() {
        return !analysisPending && !subtitleActive;
    }

    private boolean hasSubtitleContent() {
        return subtitleActive || subtitleText.length() > 0;
    }

    private boolean canSwapContent() {
        return !analysisPending && (!analysisResult.isEmpty() || hasSubtitleContent());
    }

    private void toggleAnalysisView() {
        if (overlay == null || !canSwapContent()) {
            return;
        }
        if (subtitleShown) {
            subtitleShown = false;
        } else if (analysisShown) {
            analysisShown = false;
            subtitleShown = hasSubtitleContent();
        } else if (!analysisResult.isEmpty()) {
            analysisShown = true;
        } else {
            subtitleShown = true;
        }
        resetOverlayScroll();
    }

    private void toggleSubtitles() {
        if (subtitleActive) {
            stopSubtitleSession();
            redrawOverlay();
            updateStatus("实时字幕已停止。");
            return;
        }
        authorizeMedia("在字幕开启期间读取系统播放的音频", this::startAuthorizedSubtitles);
    }

    private void startAuthorizedSubtitles() {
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
        captionPreview = "";
        subtitleShown = true;
        analysisShown = false;
        subtitleActive = true;
        if (overlay != null) {
            overlay.followLatestSubtitle = true;
        }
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

    private String accessMode() {
        return preferences.getString("conversationAccess", DEFAULT_ACCESS);
    }

    private void authorizeMedia(String action, Runnable onAllowed) {
        authorizeAccess(action, false, onAllowed);
    }

    private void authorizeAccess(String action, boolean localPreview, Runnable onAllowed) {
        String access = accessMode();
        if ("web".equals(access)) {
            updateStatus("当前对话只能联网搜索。请先切换对话权限。");
            return;
        }
        if (!"review".equals(access)) {
            onAllowed.run();
            return;
        }
        if (!activityResumed) {
            updateStatus("自动审查需要确认时，请回到 Serans-ATE 发起这项操作。");
            return;
        }
        if (reviewingAccess || !canStartAnalysis()) {
            return;
        }
        AnalysisProvider.Profile profile = profileForCapture();
        if (profile == null) {
            return;
        }
        reviewingAccess = true;
        updateStatus("正在审查权限请求…");
        AnalysisProvider.RequestScope scope = new AnalysisProvider.RequestScope();
        accessReview = scope;
        analysisWorker.execute(() -> {
            String decision = "";
            AnalysisProvider.AnalysisResult report = null;
            try {
                report = AnalysisProvider.askTextResult(profile,
                        "你是权限审查员。用户点按发起了操作："
                        + action + "。这次审查只收到操作类型。"
                        + (localPreview ? "仅在已授权目录中本机预览这个用户选择的文件，判断是否可以直接预览。"
                                : "本次操作可能采集隐私内容并发送给模型，不可跳过用户确认。")
                        + " 只回复 ALLOW、CONFIRM 或 DENY。", scope);
                decision = report.answer == null ? "" : report.answer.trim();
            } catch (IOException ignored) {
                // A missing decision requires confirmation.
            }
            final boolean denied = "DENY".equals(decision);
            final boolean approved = localPreview && "ALLOW".equals(decision);
            recordReviewUsage(profile, report);
            runOnUiThread(() -> {
                if (accessReview != scope) {
                    return;
                }
                accessReview = null;
                reviewingAccess = false;
                if (isDestroyed() || !"review".equals(accessMode())) {
                    return;
                }
                if (denied || !activityResumed) {
                    updateStatus(denied ? "模型拒绝了本次访问请求。" : "回到 Serans-ATE 后可重新发起。");
                    return;
                }
                if (approved) {
                    onAllowed.run();
                    return;
                }
                updateStatus("本次访问需要你的确认。");
                new AlertDialog.Builder(this)
                        .setTitle("确认本次访问")
                        .setMessage(action + (localPreview ? "，内容仅在本机显示。"
                                : "。获取的内容会发送给你选择的模型服务。"))
                        .setNegativeButton("取消", (dialog, which) -> updateStatus("已取消本次访问。"))
                        .setPositiveButton("仅此次允许", (dialog, which) -> {
                            if ("review".equals(accessMode())) {
                                onAllowed.run();
                            }
                        })
                        .setOnCancelListener(dialog -> updateStatus("已取消本次访问。"))
                        .show();
            });
        });
    }

    private void cancelAccessReview() {
        if (accessReview != null) {
            accessReview.cancel();
            accessReview = null;
        }
        reviewingAccess = false;
    }

    private void recordReviewUsage(AnalysisProvider.Profile profile, AnalysisProvider.AnalysisResult result) {
        addDiagnostic(result == null ? "权限审查请求未完成" : "已收到权限审查结果");
        if (result != null) {
            recordUsageOnly(profile, result);
        }
    }

    private void recordUsageOnly(AnalysisProvider.Profile profile, AnalysisProvider.AnalysisResult result) {
        try {
            localDataWorker.execute(() -> {
                try {
                    history.recordUsageOnly(System.currentTimeMillis(), profile, result);
                    runOnUiThread(this::pushState);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Unable to record local usage");
                }
            });
        } catch (RejectedExecutionException ignored) {
            // Activity is stopping.
        }
    }

    private void addDiagnostic(String event) {
        synchronized (diagnostics) {
            if (diagnostics.length() >= 24) {
                diagnostics.remove(0);
            }
            JSONObject item = new JSONObject();
            try {
                item.put("at", System.currentTimeMillis());
                item.put("event", event);
                diagnostics.put(item);
            } catch (JSONException ignored) {
                // Fixed keys and a local message.
            }
        }
    }

    private boolean isWebSearchEnabled() {
        return preferences.getBoolean("web_webSearch", true);
    }

    private void openWebSearch(String query) {
        if (!isWebSearchEnabled() || query.isEmpty()) {
            updateStatus(isWebSearchEnabled() ? "请先输入要搜索的内容。" : "联网搜索已在设置中关闭。");
            return;
        }
        Uri url = Uri.parse("https://www.bing.com/search").buildUpon()
                .appendQueryParameter("q", query).build();
        openDeviceSettings(new Intent(Intent.ACTION_VIEW, url));
        addDiagnostic("已打开浏览器搜索");
    }

    private static JSONObject searchState(JSONArray hits, boolean loading, String error) {
        JSONObject state = new JSONObject();
        try {
            state.put("results", hits == null ? new JSONArray() : hits);
            state.put("loading", loading);
            state.put("error", error);
        } catch (JSONException ignored) {
            // Fixed fields.
        }
        return state;
    }

    private void cancelSearch() {
        synchronized (searchLock) {
            if (searchRequest != null) {
                searchRequest.cancel();
                searchRequest = null;
            }
            searchLinks = java.util.Collections.emptyList();
            searchState = searchState(null, false, "");
        }
    }

    private void runApiSearch(String query) {
        if (!isWebSearchEnabled() || !preferences.getBoolean("web_deepSeekSearch", true)) {
            return;
        }
        AnalysisProvider.RequestScope request = new AnalysisProvider.RequestScope();
        synchronized (searchLock) {
            cancelSearch();
            searchRequest = request;
            searchState = searchState(null, true, "");
        }
        try {
            searchWorker.execute(() -> {
                JSONObject result;
                List<String> links = new ArrayList<>();
                try {
                    AnalysisProvider.Profile profile = AnalysisProvider.load(this);
                    JSONArray hits = DeepSeekWebSearch.search(profile, query, request);
                    result = searchState(hits, false, "");
                    for (int i = 0; i < hits.length(); i++) {
                        links.add(hits.optJSONObject(i).optString("url"));
                    }
                } catch (IOException error) {
                    result = searchState(null, false,
                            error.getMessage() == null ? "搜索暂时失败，请重试。" : error.getMessage());
                }
                synchronized (searchLock) {
                    if (searchRequest != request) {
                        return;
                    }
                    searchRequest = null;
                    searchLinks = links;
                    searchState = result;
                }
                addDiagnostic("DeepSeek 联网搜索请求已结束");
                runOnUiThread(this::pushState);
            });
        } catch (RejectedExecutionException ignored) {
            cancelSearch();
        }
        runOnUiThread(this::pushState);
    }

    private void openDeviceSettings(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException error) {
            updateStatus("系统找不到这个入口。");
        }
    }

    private void openWorkspace() {
        if (isDestroyed()) {
            return;
        }
        String access = accessMode();
        if ("web".equals(access)) {
            updateStatus("当前对话只能联网搜索。");
            return;
        }
        boolean write = "full".equals(access);
        localDataWorker.execute(() -> {
            try {
                JSONObject grant = workspace.state();
                JSONArray entries = grant.optBoolean("selected")
                        ? workspace.list().optJSONArray("entries") : null;
                runOnUiThread(() -> showWorkspace(access, write, grant, entries));
            } catch (IOException | JSONException | RuntimeException error) {
                runOnUiThread(() -> updateStatus(error.getMessage()));
            }
        });
    }

    private void showWorkspace(String access, boolean write, JSONObject grant, JSONArray entries) {
        if (!activityResumed || !access.equals(accessMode())) {
            return;
        }
        boolean selected = grant.optBoolean("selected");
        int count = entries == null ? 0 : entries.length();
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) {
            labels[i] = entries.optJSONObject(i).optString("name");
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(selected ? grant.optString("label", "工作区") : "授权工作区")
                .setNegativeButton("完成", (view, which) -> pushState())
                .setNeutralButton("选择目录", (view, which) -> {
                    workspaceWriteRequested = write;
                    try {
                        startActivityForResult(workspace.pickDirectory(write), WORKSPACE_CONSENT);
                    } catch (RuntimeException error) {
                        updateStatus("系统找不到文件选择器。");
                    }
                });
        if (selected) {
            dialog.setPositiveButton("撤销授权", (view, which) -> {
                attachedDocument = null;
                localDataWorker.execute(() -> {
                    try {
                        workspace.revoke();
                        runOnUiThread(() -> updateStatus("已撤销工作区授权。"));
                    } catch (IOException error) {
                        runOnUiThread(() -> updateStatus(error.getMessage()));
                    }
                });
            });
        }
        if (count == 0) {
            dialog.setMessage(selected ? "该目录没有可预览的文本文件。" : "通过 Android 文件选择器授权一个目录。");
        } else {
            dialog.setItems(labels, (view, index) -> {
                JSONObject item = entries.optJSONObject(index);
                requestDocument(access, item, write && grant.optBoolean("writable"));
            });
        }
        dialog.show();
    }

    private void requestDocument(String access, JSONObject item, boolean writable) {
        Runnable open = () -> localDataWorker.execute(() -> {
            if (!access.equals(accessMode())) {
                return;
            }
            try {
                String contents = workspace.readText(item.optString("id"));
                runOnUiThread(() -> showDocument(access, item.optString("name"), contents, writable));
            } catch (IOException error) {
                runOnUiThread(() -> updateStatus(error.getMessage()));
            }
        });
        if ("review".equals(access)) {
            authorizeAccess("读取你选中的一份工作区文档", true, open);
        } else {
            open.run();
        }
    }

    private void showDocument(String access, String name, String contents, boolean writable) {
        if (!activityResumed || !access.equals(accessMode())) {
            return;
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(name)
                .setMessage(contents)
                .setNegativeButton("返回", (view, which) -> openWorkspace())
                .setPositiveButton("随下次提问发送", (view, which) -> {
                    attachedDocument = "用户提供的文档内容：\n" + TextBoundaries.prefix(contents, 2300);
                    updateStatus("已附加文档片段。发送下一条文字提问时会一并发送给模型。");
                });
        if (writable) {
            dialog.setNeutralButton("编辑副本", (view, which) -> editDocumentCopy(name, contents));
        }
        dialog.show();
    }

    private void editDocumentCopy(String name, String contents) {
        if (!"full".equals(accessMode())) {
            return;
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setText(contents);
        input.setMaxLines(12);
        int extension = name.lastIndexOf('.');
        String stem = extension > 0 ? name.substring(0, extension) : name;
        String copy = TextBoundaries.prefix(stem, 40) + "-Serans-" + System.currentTimeMillis() + ".txt";
        new AlertDialog.Builder(this).setTitle("编辑文本副本").setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存副本", (view, which) -> {
                    String output = input.getText().toString();
                    localDataWorker.execute(() -> {
                        if (!"full".equals(accessMode())) {
                            return;
                        }
                        try {
                            workspace.saveNewText(copy, output);
                            addDiagnostic("已保存一份工作区文档副本");
                            runOnUiThread(() -> updateStatus("已保存 " + copy));
                        } catch (IOException | JSONException error) {
                            runOnUiThread(() -> updateStatus(error.getMessage()));
                        }
                    });
                }).show();
    }

    private void launchMediaMode(String mode, String question) {
        if ("web".equals(accessMode())) {
            updateStatus("当前对话只能联网搜索。请先切换对话权限。");
            return;
        }
        if ("captions".equals(mode) && subtitleActive) {
            toggleSubtitles();
            return;
        }
        if (!ScreenCaptureService.isActive()) {
            updateStatus("识图、听音和字幕需要单独授权。请进入「分析」，点「授权屏幕共享」。");
            return;
        }
        switch (mode) {
            case "vision":
                analyzeScreen(question, AnalysisHistory.Source.SCREEN);
                break;
            case "audio":
                transcribeScreen();
                break;
            case "captions":
                if (captureMode != CAPTURE_NONE || !privacySessions.canDisplayStrict()) {
                    toggleSubtitles();
                } else {
                    captionsOnOpen = true;
                    showOverlay("skip");
                }
                break;
            default:
                break;
        }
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
                    AnalysisProvider.AnalysisResult result =
                            AnalysisProvider.transcribeChunkResult(profile, wav, context, request);
                    line = result.answer;
                    recordUsageOnly(profile, result);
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
                    if (!SubtitleStore.isBlank(text)) {
                        String clean = text.trim().replace('\n', ' ');
                        if (subtitleText.length() > 0) {
                            subtitleText.append('\n');
                        }
                        subtitleText.append(clean);
                        int removed = subtitleText.length() - SUBTITLE_MAX_CHARS;
                        if (removed > 0) {
                            // A UTF-16 offset must leave the first retained character intact.
                            if (Character.isLowSurrogate(subtitleText.charAt(removed))) {
                                removed++;
                            }
                            subtitleText.delete(0, removed);

                        }
                        long timestamp = System.currentTimeMillis();
                        localDataWorker.execute(() -> SubtitleStore.append(this, timestamp, clean));
                        captionPreview = tail(subtitleText, 3000);
                        pushState();
                        if (subtitleShown) {
                            redrawOverlay();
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
        return TextBoundaries.suffix(text, limit).trim();
    }

    private CardSize readCardSize() {
        String preset = preferences.getString("overlayCardSize", "");
        for (CardSize size : CardSize.values()) {
            if (size.name().equals(preset)) return size;
        }
        int previousWidth = preferences.getInt("widthDp", CARD_WIDTH);
        if (previousWidth <= 230) return CardSize.SMALL;
        if (previousWidth >= 260) return CardSize.LARGE;
        return CardSize.MEDIUM;
    }

    private void resetOverlayScroll() {
        if (overlay != null) {
            overlay.scrollOffset = 0;
            overlay.followLatestSubtitle = true;
            overlay.drawCard();
        }
    }

    private float readOverlayPosition(String key) {
        float position = preferences.getFloat(key, 0.5f);
        return Float.isFinite(position) ? Math.max(0f, Math.min(position, 1f)) : 0.5f;
    }

    private void persistOverlayPosition() {
        preferences.edit()
                .putFloat(OVERLAY_POSITION_X, horizontalPosition)
                .putFloat(OVERLAY_POSITION_Y, verticalPosition)
                .apply();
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
        showOverlay(mode, false);
    }

    private void requestPrivacyWindow(boolean expandImmediately) {
        if (privacySessions.isPending()) {
            return;
        }
        if (!Settings.canDrawOverlays(this) || privacySessions.canDisplayStrict()) {
            showOverlay("skip", expandImmediately);
            return;
        }
        if (!activityResumed) {
            android.widget.Toast.makeText(this, "请先在 SERANS-ATE 中开启严格小窗会话。", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (ScreenCaptureService.isActive() || analysisPending || reviewingAccess) {
            updateStatus("请先结束 SERANS-ATE 的屏幕共享或当前分析，再开启严格小窗会话。");
            return;
        }
        updateStatus(null);
        privacySessions.launch();
    }

    private Intent magiskLaunchIntent() {
        return getPackageManager().getLaunchIntentForPackage(MAGISK_PACKAGE);
    }

    private void openMagisk() {
        Intent manager = magiskLaunchIntent();
        if (manager == null) {
            rootManagerAvailable = false;
            updateStatus("请在手机上手动打开 Root 管理器，再为 serans-ate 授权。");
            return;
        }
        openDeviceSettings(manager);
    }

    private void switchPrivacyBackend(PrivacyBackend.Kind backend) {
        if (backend == null || privacySessions.isSelected(backend) || !activityResumed) {
            return;
        }
        Runnable apply = () -> {
            if (privacySessions.select(backend)) {
                wirelessPairing.cancel();
                closeOverlay();
            }
        };
        if (overlay != null) {
            new AlertDialog.Builder(this).setTitle("切换会关闭小窗")
                    .setMessage("切换后会结束旧会话。确认后可以用新后端重新打开小窗。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("关闭并切换", (dialog, which) -> apply.run())
                    .show();
        } else {
            apply.run();
        }
    }

    private void showOverlay(String mode, boolean expandImmediately) {
        boolean startCaptions = captionsOnOpen;
        closeOverlay();
        captionsOnOpen = startCaptions;
        if (!Settings.canDrawOverlays(this)) {
            if (captionsOnOpen) {
                captionsOnOpen = false;
                toggleSubtitles();
                return;
            }
            openDeviceSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            updateStatus("请先允许隐私小窗显示在其他应用上层。");
            return;
        }
        if (!privacySessions.canDisplayStrict()) {
            updateStatus("请先使用所选后端启动严格小窗会话。");
            return;
        }
        attachOverlay(expandImmediately || captionsOnOpen ? OverlayForm.CARD : OverlayForm.BALL, false);
    }

    private void attachOverlay(OverlayForm form, boolean compatibility) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (compatibility) {
            flags |= WindowManager.LayoutParams.FLAG_SECURE;
        }
        WindowManager.LayoutParams window = new WindowManager.LayoutParams(
                dp(CARD_WIDTH), dp(CARD_HEIGHT), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags, PixelFormat.TRANSLUCENT);
        window.gravity = Gravity.TOP | Gravity.LEFT;
        window.setFitInsetsTypes(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        window.setFitInsetsIgnoringVisibility(true);
        window.setTitle(getString(getApplicationInfo().labelRes));

        FloatingCard view = new FloatingCard(window, form, compatibility);
        overlay = view;
        island.setWindowOpen(true);
        try {
            view.manager.addView(view, window);
            windowHandler.postDelayed(overlayPermissionCheck, 750L);
        } catch (WindowManager.BadTokenException | SecurityException ex) {
            overlayLost(view, "系统暂时无法显示悬浮窗。");
        }
    }

    private void refreshOverlayPermission() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (overlay != null && !Settings.canDrawOverlays(this)) {
            overlayLost(overlay, "悬浮窗权限已撤销，小窗已关闭。");
            return;
        }
        island.refresh();
        pushState();
    }

    private void overlayLost(FloatingCard view, String message) {
        if (overlay != view) {
            return;
        }
        boolean startCaptions = captionsOnOpen;
        closeOverlay();
        if (startCaptions) {
            toggleSubtitles();
            return;
        }
        updateStatus(message);
    }

    private boolean excludeFromCapture(SurfaceView view) {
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
        FloatingCard closing = overlay;
        resetOverlayState();
        if (closing != null) {
            closing.releaseControls();
            try {
                closing.manager.removeViewImmediate(closing);
            } catch (IllegalArgumentException ex) {
                Log.d(TAG, "Floating window already detached");
            }
        }
        updateStatus(null);
    }

    private void resetOverlayState() {
        windowHandler.removeCallbacks(overlayPermissionCheck);
        overlay = null;
        captureMode = CAPTURE_NONE;
        captionsOnOpen = false;
        cancelMediaWork();
        island.setWindowOpen(false);
    }

    private boolean allowCompatibilityWindow() {
        return preferences.getBoolean(COMPATIBILITY_WINDOW, false);
    }

    private void changeCompatibilityWindow(boolean enabled) {
        if (!enabled) {
            if (compatibilityConfirmation != null) {
                compatibilityConfirmation.dismiss();
            }
            preferences.edit().putBoolean(COMPATIBILITY_WINDOW, false).apply();
            if (overlay != null && overlay.compatibility) {
                closeOverlay();
            }
            pushState();
            return;
        }
        if (!activityResumed || allowCompatibilityWindow() || compatibilityConfirmation != null) {
            return;
        }
        showCompatibilityConfirmation(false, this::pushState);
    }

    private void requestCompatibilityWindow() {
        if (!activityResumed || compatibilityConfirmation != null) {
            return;
        }
        if (allowCompatibilityWindow()) {
            showCompatibilityWindow();
        } else {
            showCompatibilityConfirmation(false, this::showCompatibilityWindow);
        }
    }

    private void showCompatibilityWindow() {
        if (!Settings.canDrawOverlays(this)) {
            openDeviceSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        closeOverlay();
        attachOverlay(OverlayForm.CARD, true);
    }

    private void showCompatibilityConfirmation(boolean finalConfirmation, Runnable onConfirmed) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(finalConfirmation ? "确认允许兼容小窗？" : "允许降级为兼容小窗？")
                .setMessage(finalConfirmation
                        ? "兼容小窗打开时，系统可能阻止截图，录屏也可能出现黑块。请再次确认。"
                        : "兼容小窗使用系统防截屏，可能阻止截图或让画面出现黑块。")
                .setNegativeButton("取消", null)
                .setPositiveButton(finalConfirmation ? "允许兼容小窗" : "继续确认", (confirmation, which) -> {
                    if (finalConfirmation) {
                        preferences.edit().putBoolean(COMPATIBILITY_WINDOW, true).apply();
                        onConfirmed.run();
                    } else {
                        showCompatibilityConfirmation(true, onConfirmed);
                    }
                })
                .create();
        dialog.setOnDismissListener(dismissed -> {
            if (compatibilityConfirmation == dialog) {
                compatibilityConfirmation = null;
            }
        });
        compatibilityConfirmation = dialog;
        dialog.show();
    }

    private void showSkipUnavailable() {
        addDiagnostic("系统未提供小窗要求的截屏保护");
        updateStatus("当前系统不允许小窗跳过截屏，隐私模式没有开启。");
        if (!activityResumed) {
            android.widget.Toast.makeText(this, "系统未能启用小窗截图保护。", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("隐私模式无法开启")
                .setMessage("当前系统未能启用截图保护。为了避免小窗出现在截图或录屏中，本次没有显示小窗。")
                .setPositiveButton("关闭", null)
                .show();
    }

    private final class FloatingCard extends SurfaceView implements SurfaceHolder.Callback {
        private final WindowManager manager = getSystemService(WindowManager.class);
        private final int touchSlop = ViewConfiguration.get(ProbeActivity.this).getScaledTouchSlop();
        private final boolean compatibility;
        private final WindowManager.LayoutParams window;
        private final CardAccessibility accessibility = new CardAccessibility();
        private int surfaceProtection = CAPTURE_NONE;
        private OverlayForm form;
        private OverlayForm transitionFrom;
        private OverlayMenu menu = OverlayMenu.NONE;
        private ValueAnimator morph;
        private ValueAnimator contentFade;
        private float formProgress = 1f;
        private int oldWidth, oldHeight, targetWidth, targetHeight;
        private boolean ready;
        private boolean confirmingClose;
        private boolean dragging;
        private boolean scrolling;
        private boolean longPressed;
        private boolean downInBody;
        private boolean ignoreGesture;
        private float downX, downY;
        private int startX, startY, startScroll;
        private OverlayTouch downAction = OverlayTouch.BODY;
        private int scrollOffset;
        private boolean followLatestSubtitle = true;
        private CardLayout presentedLayout;
        private OverlayText content;
        private OverlayText previousContent;
        private String renderedBody;
        private CardLayout contentLayout;
        private int contentAlpha = 255;
        private AlertDialog questionDialog;
        private boolean frameQueued;
        private final Runnable drawNextFrame = () -> {
            frameQueued = false;
            drawCard();
        };
        private final Runnable longPress = () -> {
            if (ready && overlay == this && form == OverlayForm.BALL && menu == OverlayMenu.NONE) {
                longPressed = true;
                performLongClick();
            }
        };

        FloatingCard(WindowManager.LayoutParams window, OverlayForm form, boolean compatibility) {
            super(ProbeActivity.this);
            this.window = window;
            this.form = form;
            this.compatibility = compatibility;
            setDimensions();
            setInitialPosition();
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            setFocusable(true);
            updateDescription();
            if (compatibility) setSecure(true);
            getHolder().setFormat(PixelFormat.TRANSLUCENT);
            getHolder().addCallback(this);
            setOnClickListener(view -> cycleForm());
            setOnLongClickListener(view -> {
                if (form != OverlayForm.BALL || menu != OverlayMenu.NONE || transitionFrom != null) return false;
                setMenu(OverlayMenu.ACTIONS);
                return true;
            });
        }

        private void updateDescription() {
            setContentDescription(menu == OverlayMenu.SIZES ? "小窗尺寸" : menu == OverlayMenu.ACTIONS ? "小窗菜单"
                    : form == OverlayForm.BALL ? "隐私小球，点按展开胶囊，长按打开菜单"
                    : form == OverlayForm.PILL ? "隐私小窗胶囊，点按展开卡片" : "隐私小窗卡片");
        }

        private void cycleForm() {
            if (menu != OverlayMenu.NONE || confirmingClose) return;
            switch (form) {
                case BALL: morphTo(OverlayForm.PILL); break;
                case PILL: morphTo(OverlayForm.CARD); break;
                case CARD: morphTo(OverlayForm.PILL); break;
            }
        }

        private int menuRows() {
            return menu == OverlayMenu.SIZES ? 4 : 8;
        }

        private void setDimensions() {
            SizeLimits limits = sizeLimits();
            int width;
            int height;
            if (menu != OverlayMenu.NONE) {
                height = Math.min(limits.height, menuRows() * TOUCH_DP);
                width = Math.min(CARD_WIDTH, limits.maxWidthFor(height));
            } else if (form == OverlayForm.BALL) {
                width = height = TOUCH_DP;
            } else if (form == OverlayForm.PILL) {
                Paint label = new Paint();
                label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setTextSize(sp(PILL_SP) / limits.density);
                width = Math.min(limits.width, Math.max(PILL_WIDTH, (int) Math.ceil(label.measureText(pillLabel())) + 36));
                height = PILL_HEIGHT;
            } else {
                Paint body = new Paint();
                body.setTextSize(sp(BODY_SP) / limits.density);
                int headerHeight = Math.max(HEAD_H, (int) Math.ceil(sp(TITLE_SP) / limits.density) + 12);
                int lineHeight = (int) Math.ceil(body.getFontSpacing());
                int minTextHeight = headerHeight + FOOT_H + lineHeight + 4;
                height = Math.max(cardSize.height, minTextHeight + lineHeight);
                int bodyWidth = Math.max(limits.minWidth, limits.maxWidthFor(minTextHeight));
                width = Math.min(cardSize.width, bodyWidth);
                height = Math.min(height, limits.maxHeightFor(width));
            }
            window.width = dp(width);
            window.height = dp(height);
        }

        private boolean animationsEnabled() {
            return !preferences.getBoolean("web_reduceMotion", false) && ValueAnimator.areAnimatorsEnabled();
        }

        private void morphTo(OverlayForm target) {
            if (!ready || overlay != this || form == target || transitionFrom != null) return;
            cancelMorph();
            OverlayForm from = form;
            Log.d(TAG, "Privacy overlay form " + from + " to " + target);
            oldWidth = window.width;
            oldHeight = window.height;
            form = target;
            setDimensions();
            targetWidth = window.width;
            targetHeight = window.height;
            updateDescription();
            if (!animationsEnabled()) {
                setInitialPosition();
                updateWindowLayout();
                drawCard();
                return;
            }
            transitionFrom = from;
            formProgress = 0f;
            window.width = oldWidth;
            window.height = oldHeight;
            ValueAnimator animation = ValueAnimator.ofFloat(0f, 1f);
            morph = animation;
            animation.setDuration(FORM_MS);
            animation.setInterpolator(new PathInterpolator(.32f, .72f, 0f, 1f));
            animation.addUpdateListener(frame -> {
                formProgress = (float) frame.getAnimatedValue();
                window.width = Math.round(oldWidth + (targetWidth - oldWidth) * formProgress);
                window.height = Math.round(oldHeight + (targetHeight - oldHeight) * formProgress);
                setInitialPosition();
                if (updateWindowLayout()) queueFrame();
            });
            animation.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator ended) {
                    if (morph != ended) return;
                    morph = null;
                    transitionFrom = null;
                    drawCard();
                }
            });
            animation.start();
        }

        private void cancelMorph() {
            ValueAnimator running = morph;
            morph = null;
            transitionFrom = null;
            if (running != null) {
                running.removeAllUpdateListeners();
                running.removeAllListeners();
                running.cancel();
            }
        }

        private void releaseControls() {
            removeCallbacks(longPress);
            removeCallbacks(drawNextFrame);
            frameQueued = false;
            cancelMorph();
            stopContentFade();
            if (questionDialog != null) questionDialog.dismiss();
        }

        private boolean updateWindowLayout() {
            if (overlay != this || !isAttachedToWindow()) return false;
            try {
                manager.updateViewLayout(this, window);
                updateGestureExclusion();
                return true;
            } catch (IllegalArgumentException | SecurityException | WindowManager.BadTokenException ex) {
                overlayLost(this, "系统已关闭悬浮窗。");
                return false;
            }
        }

        private RectF availableTravel() {
            Rect bounds = usableBounds();
            return new RectF(0, 0, Math.max(0, bounds.width() - window.width), Math.max(0, bounds.height() - window.height));
        }

        private void setInitialPosition() {
            RectF travel = availableTravel();
            window.x = Math.round(travel.right * horizontalPosition);
            window.y = Math.round(travel.bottom * verticalPosition);
        }

        private void moveTo(int x, int y) {
            RectF travel = availableTravel();
            window.x = clamp(x, 0, Math.round(travel.right));
            window.y = clamp(y, 0, Math.round(travel.bottom));
            if (updateWindowLayout()) {
                if (travel.right > 0) horizontalPosition = window.x / travel.right;
                if (travel.bottom > 0) verticalPosition = window.y / travel.bottom;
                queueFrame();
            }
        }

        private void queueFrame() {
            if (!frameQueued) {
                frameQueued = true;
                postOnAnimation(drawNextFrame);
            }
        }

        private void updateGestureExclusion() {
            int width = getWidth();
            int height = getHeight();
            float travel = availableTravel().right;
            boolean left = window.x <= dp(1);
            boolean right = window.x >= travel - dp(1);
            if (!ready || menu != OverlayMenu.NONE || width == 0 || height == 0 || travel <= 0 || (!left && !right)) {
                setSystemGestureExclusionRects(java.util.Collections.emptyList());
                return;
            }
            int grip = form == OverlayForm.BALL ? width : Math.min(dp(20), width / 2);
            Rect handle = new Rect(left ? 0 : width - grip, 0, left ? grip : width, Math.min(height, dp(TOUCH_DP)));
            setSystemGestureExclusionRects(java.util.Collections.singletonList(handle));
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (!ready || overlay != this) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) ignoreGesture = transitionFrom != null;
            if (ignoreGesture) {
                if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    ignoreGesture = false;
                }
                return true;
            }
            if (transitionFrom != null) return true;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (morph != null) {
                        cancelMorph();
                        setInitialPosition();
                        updateWindowLayout();
                    }
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startX = window.x;
                    startY = window.y;
                    startScroll = scrollOffset;
                    dragging = scrolling = longPressed = false;
                    downAction = actionAt(event);
                    float density = getResources().getDisplayMetrics().density;
                    downInBody = presentedLayout != null && presentedLayout.body.contains(event.getX() / density, event.getY() / density);
                    if (form == OverlayForm.BALL && menu == OverlayMenu.NONE) postDelayed(longPress, 500L);
                    return true;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    boolean released = event.getActionMasked() == MotionEvent.ACTION_UP;
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    boolean moved = Math.hypot(dx, dy) > touchSlop;
                    if (moved || released) removeCallbacks(longPress);
                    if (longPressed) return true;
                    if (!scrolling && !dragging && moved && menu == OverlayMenu.NONE && !confirmingClose) {
                        scrolling = form == OverlayForm.CARD && downInBody && content != null && content.maxScroll() > 0 && Math.abs(dy) >= Math.abs(dx);
                        dragging = !scrolling;
                    }
                    if (scrolling) {
                        scrollToOffset(startScroll - Math.round(dy / getResources().getDisplayMetrics().density));
                    } else if (dragging) {
                        moveTo(startX + Math.round(dx), startY + Math.round(dy));
                        if (released) snapToEdge();
                    } else if (released && !moved && actionAt(event) == downAction) {
                        activateTouch(downAction);
                    }
                    if (released) dragging = scrolling = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(longPress);
                    if (dragging) persistOverlayPosition();
                    dragging = scrolling = false;
                    return true;
                default:
                    return true;
            }
        }

        private void snapToEdge() {
            int travel = Math.round(availableTravel().right);
            if (travel == 0) {
                persistOverlayPosition();
                return;
            }
            horizontalPosition = window.x < travel / 2f ? 0f : 1f;
            persistOverlayPosition();
            int from = window.x;
            int to = Math.round(travel * horizontalPosition);
            if (from == to || !animationsEnabled()) {
                window.x = to;
                if (updateWindowLayout()) drawCard();
                return;
            }
            cancelMorph();
            ValueAnimator animation = ValueAnimator.ofInt(from, to);
            morph = animation;
            animation.setDuration(120L);
            animation.setInterpolator(new PathInterpolator(.2f, .9f, .25f, 1f));
            animation.addUpdateListener(frame -> {
                window.x = (int) frame.getAnimatedValue();
                if (updateWindowLayout()) queueFrame();
            });
            animation.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator ended) {
                    if (morph == ended) morph = null;
                }
            });
            animation.start();
        }

        private void scrollToOffset(int offset) {
            if (content == null) return;
            scrollOffset = clamp(offset, 0, content.maxScroll());
            if (subtitleShown) followLatestSubtitle = scrollOffset == content.maxScroll();
            drawCard();
        }

        private OverlayTouch actionAt(MotionEvent event) {
            if (menu == OverlayMenu.NONE && form != OverlayForm.CARD) return OverlayTouch.HEADER;
            float density = getResources().getDisplayMetrics().density;
            float x = event.getX() / density;
            float y = event.getY() / density;
            for (OverlayTouch action : OverlayTouch.values()) {
                if (action == OverlayTouch.BODY) continue;
                RectF rect = actionBounds(action);
                if (rect != null && rect.contains(x, y)) return action;
            }
            return !confirmingClose && menu == OverlayMenu.NONE && y < HEAD_H ? OverlayTouch.HEADER : OverlayTouch.BODY;
        }

        private void activateTouch(OverlayTouch action) {
            if (!actionEnabled(action)) return;
            switch (action) {
                case HEADER: performClick(); break;
                case CLOSE:
                    if (confirmingClose) closeOverlay();
                    else {
                        if (menu != OverlayMenu.NONE) {
                            setMenu(OverlayMenu.NONE);
                            morphTo(OverlayForm.CARD);
                        }
                        confirmingClose = true;
                        drawCard();
                        announceForAccessibility("关闭小窗？");
                    }
                    break;
                case CANCEL: confirmingClose = false; drawCard(); break;
                case COPY: copyOverlayText(); break;
                case ASK_AGAIN: showQuestionInput(); break;
                case MORE: setMenu(OverlayMenu.ACTIONS); break;
                case BACK: setMenu(menu == OverlayMenu.SIZES ? OverlayMenu.ACTIONS : OverlayMenu.NONE); break;
                case SIZES: setMenu(OverlayMenu.SIZES); break;
                case SMALL: case MEDIUM: case LARGE:
                    cardSize = CardSize.valueOf(action.name());
                    preferences.edit().putString("overlayCardSize", cardSize.name()).apply();
                    setMenu(OverlayMenu.NONE);
                    break;
                case ANALYZE: case AUDIO: case SUBTITLE: case SWAP_CONTENT:
                    setMenu(OverlayMenu.NONE);
                    morphTo(OverlayForm.CARD);
                    if (action == OverlayTouch.ANALYZE) analyzeScreen(null, AnalysisHistory.Source.WINDOW_IMAGE);
                    if (action == OverlayTouch.AUDIO) transcribeScreen();
                    if (action == OverlayTouch.SUBTITLE) toggleSubtitles();
                    if (action == OverlayTouch.SWAP_CONTENT) toggleAnalysisView();
                    break;
                default: break;
            }
        }

        private void setMenu(OverlayMenu target) {
            if (menu == target || overlay != this) return;
            cancelMorph();
            menu = target;
            updateDescription();
            setDimensions();
            setInitialPosition();
            if (updateWindowLayout()) drawCard();
        }

        private OverlayTouch menuAction(int row) {
            if (menu == OverlayMenu.SIZES) {
                switch (row) {
                    case 1: return OverlayTouch.SMALL;
                    case 2: return OverlayTouch.MEDIUM;
                    case 3: return OverlayTouch.LARGE;
                    default: return OverlayTouch.BACK;
                }
            }
            switch (row) {
                case 1: return OverlayTouch.ANALYZE;
                case 2: return OverlayTouch.AUDIO;
                case 3: return OverlayTouch.SUBTITLE;
                case 4: return OverlayTouch.SWAP_CONTENT;
                case 5: return OverlayTouch.SIZES;
                case 6: return OverlayTouch.ASK_AGAIN;
                case 7: return OverlayTouch.CLOSE;
                default: return OverlayTouch.BACK;
            }
        }

        private boolean actionEnabled(OverlayTouch action) {
            switch (action) {
                case COPY: return canCopy();
                case ASK_AGAIN: return canStartAnalysis();
                case ANALYZE: return !compatibility && modelImage && canStartAnalysis();
                case AUDIO: return modelAudio && canStartAnalysis();
                case SUBTITLE: return !analysisPending && (modelAudio || subtitleActive);
                case SWAP_CONTENT: return canSwapContent();
                default: return true;
            }
        }

        private RectF actionBounds(OverlayTouch action) {
            if (!ready || transitionFrom != null) return null;
            float density = getResources().getDisplayMetrics().density;
            if (menu != OverlayMenu.NONE) {
                for (int index = 0; index < menuRows(); index++) {
                    if (menuAction(index) != action) continue;
                    float row = getHeight() / density / menuRows();
                    return new RectF(3, row * index, getWidth() / density - 3, row * (index + 1));
                }
                return null;
            }
            CardLayout card = presentedLayout;
            if (form != OverlayForm.CARD || card == null) return null;
            if (confirmingClose) {
                return action == OverlayTouch.CLOSE ? card.confirm
                        : action == OverlayTouch.CANCEL ? card.cancel : null;
            }
            switch (action) {
                case CLOSE: return card.closeHit;
                case BODY: return card.body;
                case COPY: return card.copy;
                case ASK_AGAIN: return card.askAgain;
                case MORE: return card.more;
                default: return null;
            }
        }

        private String actionLabel(OverlayTouch action) {
            switch (action) {
                case CLOSE: return confirmingClose ? "确认关闭小窗" : "关闭小窗";
                case CANCEL: return "取消关闭小窗";
                case COPY: return "复制";
                case ASK_AGAIN: return "再问";
                case MORE: return "更多";
                case BACK: return "返回";
                case ANALYZE: return "识图";
                case AUDIO: return "听音";
                case SUBTITLE: return subtitleActive ? "停止字幕" : "开启字幕";
                case SWAP_CONTENT: return "切换显示内容";
                case SIZES: return "小窗尺寸";
                case SMALL: return CardSize.SMALL.label;
                case MEDIUM: return CardSize.MEDIUM.label;
                case LARGE: return CardSize.LARGE.label;
                default: return "结果正文";
            }
        }

        private boolean canCopy() {
            return !analysisPending && (subtitleShown ? subtitleText.length() > 0
                    : analysisShown ? !analysisResult.isEmpty() : !note.trim().isEmpty());
        }

        private void copyOverlayText() {
            if (!canCopy()) return;
            android.content.ClipData clip = android.content.ClipData.newPlainText("Serans-ATE", overlayBody());
            android.os.PersistableBundle extras = new android.os.PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);
            announceForAccessibility("已复制");
        }

        private void showQuestionInput() {
            if (!canStartAnalysis() || questionDialog != null) return;
            String context = canCopy() ? overlayBody() : "";
            EditText input = new EditText(ProbeActivity.this);
            input.setHint("输入追问");
            input.setMaxLines(4);
            input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
            AlertDialog dialog = new AlertDialog.Builder(ProbeActivity.this).setTitle("再问")
                    .setView(input).setNegativeButton("取消", null).setPositiveButton("发送", null).create();
            if (dialog.getWindow() == null) return;
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            if (!activityResumed) dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            dialog.setOnDismissListener(ignored -> { if (questionDialog == dialog) questionDialog = null; });
            try {
                dialog.show();
                questionDialog = dialog;
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(ignored -> {
                    String question = input.getText().toString().trim();
                    if (question.isEmpty()) {
                        input.setError("请输入问题");
                        return;
                    }
                    dialog.dismiss();
                    setMenu(OverlayMenu.NONE);
                    morphTo(OverlayForm.CARD);
                    askTextQuestion(question, context, true);
                });
            } catch (WindowManager.BadTokenException | SecurityException failure) {
                updateStatus("请回到 SERANS-ATE 后再输入追问。");
            }
        }

        @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() { return accessibility; }

        @Override public boolean dispatchHoverEvent(MotionEvent event) {
            return accessibility.hover(event) || super.dispatchHoverEvent(event);
        }


        private final class CardAccessibility extends AccessibilityNodeProvider {
            private static final int NO_NODE = Integer.MIN_VALUE;
            private int hoverId = NO_NODE;
            private int focusedId = NO_NODE;
            private int visibleControls = -1;
            private int visibleScroll = -1;
            private OverlayForm visibleForm;
            private OverlayMenu visibleMenu;
            private boolean closePrompt;
            private boolean subtitlesRunning;

            void drawn() {
                int controls = 0;
                for (OverlayTouch action : OverlayTouch.values()) {
                    RectF rect = bounds(action);
                    if (rect != null && !rect.isEmpty()) controls |= 1 << action.ordinal();
                }
                int bodyScroll = form == OverlayForm.CARD && content != null ? scrollOffset : -1;
                if (controls != visibleControls || bodyScroll != visibleScroll || form != visibleForm || menu != visibleMenu
                        || confirmingClose != closePrompt || subtitleActive != subtitlesRunning) {
                    visibleControls = controls;
                    visibleScroll = bodyScroll;
                    visibleForm = form;
                    visibleMenu = menu;
                    closePrompt = confirmingClose;
                    subtitlesRunning = subtitleActive;
                    changed();
                }
            }

            void changed() {
                OverlayTouch focused = actionForId(focusedId);
                RectF rect = focused == null ? null : bounds(focused);
                if (focused != null && (rect == null || rect.isEmpty())) {
                    int previous = focusedId;
                    focusedId = NO_NODE;
                    send(previous, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
                }
                sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
            }

            private RectF bounds(OverlayTouch action) {
                return actionBounds(action);
            }

            private String label(OverlayTouch action) {
                return actionLabel(action);
            }

            @Override
            public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
                if (id == HOST_VIEW_ID) {
                    AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(FloatingCard.this);
                    onInitializeAccessibilityNodeInfo(info);
                    if (form == OverlayForm.CARD || menu != OverlayMenu.NONE) {
                        info.setClassName("android.view.ViewGroup");
                        info.setContentDescription(confirmingClose ? "关闭小窗确认" : getContentDescription());
                        if (!confirmingClose && menu == OverlayMenu.NONE) {
                            info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                                    AccessibilityNodeInfo.ACTION_CLICK, "收起小窗"));
                        } else {
                            info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                            info.setClickable(false);
                        }
                        for (OverlayTouch action : OverlayTouch.values()) {
                            RectF rect = bounds(action);
                            if (rect != null && !rect.isEmpty()) {
                                info.addChild(FloatingCard.this, action.ordinal());
                            }
                        }
                    }
                    return info;
                }
                OverlayTouch action = actionForId(id);
                RectF bounds = action == null ? null : bounds(action);
                if (bounds == null || bounds.isEmpty()) {
                    return null;
                }
                Rect rect = pixels(bounds);
                AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain();
                info.setSource(FloatingCard.this, id);
                info.setParent(FloatingCard.this);
                info.setPackageName(getPackageName());
                boolean button = action != OverlayTouch.BODY;
                info.setClassName(button ? "android.widget.Button" : "android.widget.TextView");
                if (button) {
                    info.setContentDescription(label(action));
                    info.setClickable(true);
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                } else if (Build.VERSION.SDK_INT >= 34 && content != null) {
                    info.setAccessibilityDataSensitive(true);
                    info.setText(content.visibleText(scrollOffset));
                } else {
                    info.setText("结果正文");
                }
                if (!button && content != null && content.maxScroll() > 0) {
                    info.setScrollable(true);
                    if (scrollOffset > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
                    if (scrollOffset < content.maxScroll()) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                }
                info.setEnabled(actionEnabled(action));
                info.setFocusable(true);
                info.setScreenReaderFocusable(true);
                info.setVisibleToUser(isShown() && isAttachedToWindow());
                info.setBoundsInParent(rect);
                int[] location = new int[2];
                getLocationOnScreen(location);
                rect.offset(location[0], location[1]);
                info.setBoundsInScreen(rect);
                info.setAccessibilityFocused(focusedId == id);
                info.addAction(focusedId == id ? AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                        : AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
                return info;
            }

            @Override
            public AccessibilityNodeInfo findFocus(int focus) {
                return focus == AccessibilityNodeInfo.FOCUS_ACCESSIBILITY && focusedId != NO_NODE
                        ? createAccessibilityNodeInfo(focusedId) : null;
            }

            @Override
            public boolean performAction(int id, int action, Bundle arguments) {
                if (id == HOST_VIEW_ID) {
                    if (action == AccessibilityNodeInfo.ACTION_CLICK) {
                        if (confirmingClose || menu != OverlayMenu.NONE || transitionFrom != null) return false;
                        cycleForm();
                        return true;
                    }
                    return FloatingCard.this.performAccessibilityAction(action, arguments);
                }
                OverlayTouch control = actionForId(id);
                RectF rect = control == null ? null : bounds(control);
                if (rect == null || rect.isEmpty()) {
                    return false;
                }
                if (action == AccessibilityNodeInfo.ACTION_CLICK && control != OverlayTouch.BODY && actionEnabled(control)) {
                    send(id, AccessibilityEvent.TYPE_VIEW_CLICKED);
                    activateTouch(control);
                    return true;
                }
                if (control == OverlayTouch.BODY && (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                    int shift = Math.max(1, (int) rect.height());
                    scrollToOffset(scrollOffset + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? shift : -shift));
                    return true;
                }
                if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS && focusedId != id) {
                    if (focusedId != NO_NODE) {
                        send(focusedId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
                    }
                    focusedId = id;
                    send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
                    return true;
                }
                if (action == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS && focusedId == id) {
                    focusedId = NO_NODE;
                    send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
                    return true;
                }
                return false;
            }

            boolean hover(MotionEvent event) {
                AccessibilityManager manager = getSystemService(AccessibilityManager.class);
                if ((form != OverlayForm.CARD && menu == OverlayMenu.NONE) || !ready || manager == null || !manager.isTouchExplorationEnabled()) {
                    return false;
                }
                int id = NO_NODE;
                if (event.getActionMasked() != MotionEvent.ACTION_HOVER_EXIT) {
                    for (OverlayTouch control : OverlayTouch.values()) {
                        RectF rect = bounds(control);
                        if (rect != null && pixels(rect).contains((int) event.getX(), (int) event.getY())) {
                            id = control.ordinal();
                            break;
                        }
                    }
                }
                int old = hoverId;
                if (old != id) {
                    hoverId = id;
                    if (id != NO_NODE) send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
                    if (old != NO_NODE) send(old, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
                }
                return id != NO_NODE || old != NO_NODE;
            }

            private Rect pixels(RectF rect) {
                float density = getResources().getDisplayMetrics().density;
                return new Rect(Math.round(rect.left * density), Math.round(rect.top * density),
                        Math.round(rect.right * density), Math.round(rect.bottom * density));
            }

            private OverlayTouch actionForId(int id) {
                OverlayTouch[] controls = OverlayTouch.values();
                return id >= 0 && id < controls.length ? controls[id] : null;
            }

            private void send(int id, int eventType) {
                if (getParent() == null) return;
                AccessibilityEvent event = AccessibilityEvent.obtain(eventType);
                event.setSource(FloatingCard.this, id);
                event.setPackageName(getPackageName());
                event.setClassName("android.view.View");
                event.setEnabled(true);
                getParent().requestSendAccessibilityEvent(FloatingCard.this, event);
            }
        }

        @Override
        public void surfaceCreated(SurfaceHolder holder) {
            if (overlay != this) {
                return;
            }
            surfaceProtection = compatibility ? CAPTURE_SECURE
                    : excludeFromCapture(this) ? CAPTURE_SKIPPED : CAPTURE_NONE;
            ready = surfaceProtection != CAPTURE_NONE;
            if (!ready) {
                Log.w(TAG, "Skip-screenshot unavailable, refusing to show this surface");
                post(() -> {
                    if (overlay == this) {
                        boolean captions = captionsOnOpen;
                        closeOverlay();
                        privacySessions.unsupportedSession();
                        if (captions) {
                            toggleSubtitles();
                        } else {
                            showSkipUnavailable();
                        }
                    }
                });
                return;
            }
            drawCard();
            updateGestureExclusion();
            if (captionsOnOpen) {
                post(() -> {
                    if (overlay == this) {
                        if (captionsOnOpen) {
                            captionsOnOpen = false;
                            toggleSubtitles();
                        }
                    }
                });
            }
            Log.i(TAG, "Drawn form=" + form + " capture=" + captureMode
                    + " size=" + getWidth() + "x" + getHeight()
                    + " at=" + window.x + "," + window.y);
        }

        private void reportPresentedFrame() {
            if (overlay == this && isAttachedToWindow() && ready && captureMode == CAPTURE_NONE) {
                captureMode = surfaceProtection;
                updateStatus(compatibility
                        ? "兼容小窗已开启。截图可能被系统拦截，录屏也可能出现黑块。"
                        : "小窗已开启。截屏和录屏里不会出现它。");
                addDiagnostic(compatibility ? "兼容小窗已开启" : "隐私小窗已开启");
            }
        }

        @Override
        public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            updateGestureExclusion();
            drawCard();
        }

        @Override
        public void surfaceDestroyed(SurfaceHolder holder) {
            ready = false;
            surfaceProtection = CAPTURE_NONE;
            cancelMorph();
            if (overlay == this && captureMode != CAPTURE_NONE) {
                captureMode = CAPTURE_NONE;
                updateStatus("悬浮窗已暂停显示。");
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            ready = false;
            releaseControls();
            super.onDetachedFromWindow();
            if (overlay == this) {
                resetOverlayState();
                updateStatus("系统已关闭悬浮窗。");
            }
        }

        private void drawCard() {
            if (!ready) return;
            SurfaceHolder holder = getHolder();
            Canvas canvas = holder.lockCanvas();
            if (canvas == null) return;
            try {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
                int saveCount = opacityPercent < 100
                        ? canvas.saveLayerAlpha(0, 0, canvas.getWidth(), canvas.getHeight(), Math.round(255 * opacityPercent / 100f))
                        : canvas.save();
                float density = getResources().getDisplayMetrics().density;
                canvas.scale(density, density);
                float width = canvas.getWidth() / density;
                float height = canvas.getHeight() / density;
                if (menu != OverlayMenu.NONE) {
                    presentedLayout = null;
                    drawOverlayMenu(canvas, width, height);
                } else if (transitionFrom == null) {
                    if (form != OverlayForm.CARD) presentedLayout = null;
                    drawForm(canvas, form, width, height, true);
                } else {
                    presentedLayout = null;
                    drawTransitionForm(canvas, transitionFrom, width, height, oldWidth / density, oldHeight / density,
                            Math.round(255 * (1f - formProgress)), false);
                    drawTransitionForm(canvas, form, width, height, targetWidth / density, targetHeight / density,
                            Math.round(255 * formProgress), true);
                }
                canvas.restoreToCount(saveCount);
            } finally {
                holder.unlockCanvasAndPost(canvas);
                reportPresentedFrame();
                accessibility.drawn();
            }
        }

        private void drawTransitionForm(Canvas canvas, OverlayForm shape, float width, float height,
                float originalWidth, float originalHeight, int alpha, boolean active) {
            if (alpha == 0) return;
            int layer = canvas.saveLayerAlpha(0, 0, width, height, alpha);
            canvas.scale(width / originalWidth, height / originalHeight);
            drawForm(canvas, shape, originalWidth, originalHeight, active);
            canvas.restoreToCount(layer);
        }

        private void drawForm(Canvas canvas, OverlayForm shape, float width, float height, boolean active) {
            int status = statusColor();
            if (shape == OverlayForm.BALL) {
                drawBall(canvas, width, height, status);
            } else if (shape == OverlayForm.PILL) {
                drawPill(canvas, width, height, status);
            } else {
                CardLayout card = contentLayout != null && contentLayout.width == width && contentLayout.height == height
                        ? contentLayout : cardLayout(width, height);
                String message = overlayBody();
                if (active) {
                    updateContent(card, message);
                    if (transitionFrom == null) presentedLayout = card;
                    if (previousContent != null && contentAlpha < 255 && !confirmingClose) {
                        // The outgoing text is drawn over the incoming card below.
                        drawFloatingCard(canvas, false, card, content, scrollOffset, status, overlayTitle(), canCopy(), contentAlpha);
                        previousContent.draw(canvas, Math.min(scrollOffset, previousContent.maxScroll()),
                                (WINDOW_MUTED & 0x00ffffff) | ((255 - contentAlpha) << 24));
                    } else {
                        drawFloatingCard(canvas, confirmingClose, card, content, scrollOffset, status, overlayTitle(), canCopy(), 255);
                    }
                } else {
                    OverlayText outgoing = contentLayout == card && content != null ? content : new OverlayText(message, card);
                    drawFloatingCard(canvas, false, card, outgoing, scrollOffset, status, overlayTitle(), canCopy(), 255);
                }
            }
        }

        private String overlayBody() {
            if (subtitleShown) return subtitleText.length() == 0 ? "正在听写…" : subtitleText.toString();
            if (analysisShown) return analysisResult;
            if (!note.trim().isEmpty()) return note;
            return "可以从更多菜单识图、听音或开启字幕。";
        }

        private String overlayTitle() {
            if (analysisPending) return "分析中";
            if (analysisShown && overlayAnalysisFailed && !subtitleShown) return "分析失败";
            if (subtitleShown) return "实时字幕";
            if (analysisShown) return audioSource ? "听音结果" : "分析结果";
            return compatibility ? "兼容小窗" : "隐私小窗";
        }

        private String pillLabel() {
            if (analysisPending) return "分析中…";
            if (analysisShown && overlayAnalysisFailed && !subtitleShown) return "分析失败";
            if (subtitleActive) return "字幕中";
            return compatibility ? "兼容保护" : "保护中";
        }

        private int statusColor() {
            if (analysisPending) return ANALYZING_COLOR;
            return analysisShown && overlayAnalysisFailed && !subtitleShown ? FAILED_COLOR : PROTECTED_COLOR;
        }

        private void updateContent(CardLayout card, String message) {
            boolean layoutChanged = card != contentLayout;
            if (!layoutChanged && message.equals(renderedBody)) return;
            boolean fade = !layoutChanged && content != null && animationsEnabled() && transitionFrom == null;
            OverlayText outgoing = content;
            stopContentFade();
            content = new OverlayText(message, card);
            renderedBody = message;
            contentLayout = card;
            scrollOffset = subtitleShown && followLatestSubtitle ? content.maxScroll() : Math.min(scrollOffset, content.maxScroll());
            if (!fade) return;
            previousContent = outgoing;
            contentAlpha = 0;
            ValueAnimator animation = ValueAnimator.ofInt(0, 255);
            contentFade = animation;
            animation.setDuration(CONTENT_FADE_MS);
            animation.setInterpolator(new android.view.animation.LinearInterpolator());
            animation.addUpdateListener(frame -> {
                contentAlpha = (int) frame.getAnimatedValue();
                if (isAttachedToWindow()) drawCard();
            });
            animation.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator finished) {
                    if (contentFade == finished) {
                        contentFade = null;
                        previousContent = null;
                    }
                }
            });
            // Don't start a nested draw while the current buffer is locked.
            post(() -> { if (contentFade == animation) animation.start(); });
        }

        private void stopContentFade() {
            ValueAnimator running = contentFade;
            contentFade = null;
            previousContent = null;
            contentAlpha = 255;
            if (running != null) {
                running.removeAllUpdateListeners();
                running.removeAllListeners();
                running.cancel();
            }
        }

        private void drawBall(Canvas canvas, float width, float height, int status) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            float density = getResources().getDisplayMetrics().density;
            float toLeft = window.x / density;
            float toRight = (availableTravel().right - window.x) / density;
            float inset = width / 2f - BALL_DIAMETER * .1f;
            float centerX = width / 2f - inset * Math.max(0, 1 - toLeft / BALL_DIAMETER)
                    + inset * Math.max(0, 1 - toRight / BALL_DIAMETER);
            float centerY = height / 2f;
            float radius = BALL_DIAMETER / 2f;
            paint.setColor(COLOR_SURFACE);
            paint.setShadowLayer(6, 0, 2, 0x66000000);
            canvas.drawCircle(centerX, centerY, radius, paint);
            paint.clearShadowLayer();
            paint.setColor(COLOR_STROKE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            canvas.drawCircle(centerX, centerY, radius - .5f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(status);
            canvas.drawCircle(centerX, centerY, 4.5f, paint);
        }

        private void drawPill(Canvas canvas, float width, float height, int status) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            drawSurface(canvas, paint, width, height, 20f, PALETTES[paletteIndex]);
            paint.setColor(status);
            canvas.drawCircle(14f, height / 2f, 4.5f, paint);
            float size = sp(PILL_SP) / getResources().getDisplayMetrics().density;
            drawCenteredText(canvas, paint, pillLabel(), 24f, height / 2f, size, WINDOW_INK, true, width - 43f);
            drawCenteredText(canvas, paint, "›", width - 16f, height / 2f, size, WINDOW_MUTED, false, 14f);
        }

        private void drawOverlayMenu(Canvas canvas, float width, float height) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            drawSurface(canvas, paint, width, height, CARD_RADIUS, PALETTES[paletteIndex]);
            float rowHeight = height / menuRows();
            float font = sp(TITLE_SP) / getResources().getDisplayMetrics().density;
            for (int row = 0; row < menuRows(); row++) {
                OverlayTouch action = menuAction(row);
                String label = row == 0 ? "‹  返回" : actionLabel(action);
                if (menu == OverlayMenu.SIZES && action.name().equals(cardSize.name())) label += "  ✓";
                drawCenteredText(canvas, paint, label, CARD_PAD, (row + .5f) * rowHeight,
                        font, actionEnabled(action) ? WINDOW_INK : WINDOW_MUTED, row == 0, width - 2f * CARD_PAD);
            }
        }
    }


    private CardLayout cardLayout(float width, float height) {
        return new CardLayout(width, height, getResources().getDisplayMetrics());
    }

    private static final class CardLayout {
        final float width;
        final float height;
        final float headerHeight;
        final float footerHeight;
        final RectF closeHit;
        final RectF body;
        final RectF copy;
        final RectF askAgain;
        final RectF more;
        final RectF cancel;
        final RectF confirm;
        final DisplayMetrics metrics;

        CardLayout(float width, float height, DisplayMetrics metrics) {
            this.width = width;
            this.height = height;
            this.metrics = metrics;
            headerHeight = Math.max(HEAD_H, textDp(TITLE_SP, metrics) + 10);
            footerHeight = Math.max(FOOT_H, textDp(CHIP_SP, metrics) + 8);
            closeHit = new RectF(Math.max(0, width - TOUCH_DP), 0, width, Math.min(height, TOUCH_DP));
            float horizontalPad = Math.min(CARD_PAD, Math.max(0, (width - 3 * TOUCH_DP) / 2));
            float slotWidth = (width - 2 * horizontalPad) / 3;
            float actionTop = Math.max(0, height - TOUCH_DP);
            copy = new RectF(horizontalPad, actionTop, horizontalPad + slotWidth, height);
            askAgain = new RectF(copy.right, actionTop, copy.right + slotWidth, height);
            more = new RectF(askAgain.right, actionTop, width - horizontalPad, height);
            float bodyTop = Math.min(height, headerHeight);
            float bodyBottom = Math.max(bodyTop, height - footerHeight);
            body = new RectF(horizontalPad, bodyTop, width - horizontalPad, bodyBottom);
            float mid = width / 2f;
            cancel = new RectF(horizontalPad, actionTop, mid - 4, height);
            confirm = new RectF(mid + 4, actionTop, width - horizontalPad, height);
        }
    }

    private static final class OverlayText {
        private final StaticLayout layout;
        private final RectF area;
        private final int lastStart;

        OverlayText(String content, CardLayout card) {
            area = new RectF(card.body);
            TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setTextSize(textDp(BODY_SP, card.metrics));
            layout = StaticLayout.Builder.obtain(content, 0, content.length(), paint,
                    Math.max(1, (int) area.width()))
                    .setIncludePad(false)
                    .setUseLineSpacingFromFallbacks(true)
                    .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                    .setLineSpacing(2f, 1f)
                    .build();
            int lines = layout.getLineCount();
            lastStart = lines > 1 && endLine(lines - 2) == lines ? lines - 2 : Math.max(0, lines - 1);
        }

        int maxScroll() {
            return layout.getLineTop(lastStart);
        }

        CharSequence visibleText(int scroll) {
            int start = firstLine(scroll);
            int end = endLine(start);
            return layout.getText().subSequence(layout.getLineStart(start), layout.getLineStart(end));
        }

        void draw(Canvas canvas, int scroll, int color) {
            int start = firstLine(scroll);
            int end = endLine(start);
            if (end <= start) {
                return;
            }
            int startTop = layout.getLineTop(start);
            TextPaint paint = layout.getPaint();
            paint.setColor(color);
            boolean more = end < layout.getLineCount();
            int completeEnd = more ? end - 1 : end;
            if (completeEnd > start) {
                int saved = canvas.save();
                canvas.clipRect(area.left, area.top, area.right,
                        area.top + layout.getLineTop(completeEnd) - startTop);
                canvas.translate(area.left, area.top - startTop);
                layout.draw(canvas);
                canvas.restoreToCount(saved);
            }
            if (more) {
                int last = end - 1;
                String line = layout.getText().subSequence(layout.getLineStart(last),
                        layout.getLineVisibleEnd(last)).toString();
                float available = area.width() - paint.measureText("…");
                CharSequence shortened = TextUtils.ellipsize(line, paint, Math.max(0, available),
                        TextUtils.TruncateAt.END);
                String display = shortened.toString();
                if (!display.endsWith("…")) {
                    display += "…";
                }
                StaticLayout summary = StaticLayout.Builder.obtain(display, 0, display.length(), paint,
                        layout.getWidth()).setIncludePad(false).setMaxLines(1).build();
                int saved = canvas.save();
                canvas.clipRect(area.left, area.top, area.right, area.bottom);
                float baseline = area.top + layout.getLineBaseline(last) - startTop;
                canvas.translate(area.left, baseline - summary.getLineBaseline(0));
                summary.draw(canvas);
                canvas.restoreToCount(saved);
            }
        }

        private int firstLine(int scroll) {
            return Math.min(lastStart, layout.getLineForVertical(Math.max(0, scroll)));
        }

        private int endLine(int start) {
            int end = start;
            int top = layout.getLineTop(start);
            while (end < layout.getLineCount() && end - start < 2
                    && layout.getLineTop(end + 1) - top <= area.height()) {
                end++;
            }
            return end;
        }
    }

    private void drawFloatingCard(Canvas canvas, boolean confirmingClose, CardLayout card, OverlayText content,
            int scroll, int statusColor, String title, boolean canCopy, int contentAlpha) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        drawSurface(canvas, paint, card.width, card.height, roundCorners ? CARD_RADIUS : 5f, PALETTES[paletteIndex]);
        if (confirmingClose) {
            paint.setTextAlign(Paint.Align.CENTER);
            float headingY = Math.min(card.headerHeight / 2f, card.cancel.top / 2f);
            drawCenteredText(canvas, paint, "关闭小窗？", card.width / 2f, headingY,
                    textDp(TITLE_SP, card.metrics), WINDOW_INK, true, card.width - 2 * CARD_PAD);
            drawActionChip(canvas, card, paint, card.cancel, "取消", true);
            drawActionChip(canvas, card, paint, card.confirm, "关闭", true);
            return;
        }
        drawHeader(canvas, card, paint, statusColor, title);
        if (content != null && contentAlpha > 0) {
            content.draw(canvas, scroll, (WINDOW_MUTED & 0x00ffffff) | (contentAlpha << 24));
        }
        drawActionChip(canvas, card, paint, card.copy, "复制", canCopy);
        drawActionChip(canvas, card, paint, card.askAgain, "再问", true);
        drawActionChip(canvas, card, paint, card.more, "⋯", true);
    }

    private void drawHeader(Canvas canvas, CardLayout card, Paint paint, int statusColor, String title) {
        float centerY = card.headerHeight / 2f;
        paint.setColor(statusColor);
        canvas.drawCircle(card.body.left + 4.5f, centerY, 4.5f, paint);
        float titleLeft = card.body.left + 16f;
        paint.setTextAlign(Paint.Align.LEFT);
        drawCenteredText(canvas, paint, title, titleLeft, centerY, textDp(TITLE_SP, card.metrics),
                WINDOW_INK, true, card.closeHit.left - titleLeft);
        float centerX = card.closeHit.centerX();
        paint.setColor(0x13ffffff);
        canvas.drawCircle(centerX, centerY, 14f, paint);
        paint.setColor(WINDOW_MUTED);
        paint.setStrokeWidth(1.25f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(centerX - 4, centerY - 4, centerX + 4, centerY + 4, paint);
        canvas.drawLine(centerX + 4, centerY - 4, centerX - 4, centerY + 4, paint);
    }

    private void drawActionChip(Canvas canvas, CardLayout card, Paint paint, RectF hit, String label,
            boolean enabled) {
        float bottom = card.height - 4f;
        float height = Math.max(26f, card.footerHeight - 4f);
        float top = bottom - height;
        float left = hit.left + 2f;
        float right = hit.right - 2f;
        fill(canvas, paint, left, top, right, bottom, 9f, enabled ? 0x13ffffff : 0x08ffffff);
        paint.setTextAlign(Paint.Align.CENTER);
        drawCenteredText(canvas, paint, label, hit.centerX(), (top + bottom) / 2f,
                textDp(CHIP_SP, card.metrics), enabled ? WINDOW_INK : WINDOW_MUTED, false, right - left - 4f);
    }

    private void drawSurface(Canvas canvas, Paint paint, float width, float height, float radius, int accent) {
        float density = getResources().getDisplayMetrics().density;
        paint.setColor(COLOR_SURFACE);
        // The overlay canvas has already been scaled from physical pixels to dp.
        paint.setShadowLayer(dp(12) / density, 0f, dp(4) / density, 0x66000000);
        canvas.drawRoundRect(1, 1, width - 1, height - 4, radius, radius, paint);
        paint.clearShadowLayer();
        outline(canvas, paint, 1.5f, 1.5f, width - 1.5f, height - 4.5f, radius, COLOR_STROKE);
        if (edgeHighlight) {
            outline(canvas, paint, 2.5f, 2.5f, width - 2.5f, height - 5.5f, radius - 1,
                    (accent & 0x00FFFFFF) | 0x14000000);
        }
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }

    private static float textDp(float size, DisplayMetrics metrics) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, metrics) / metrics.density;
    }

    private static float centeredBaseline(Paint paint, float centerY) {
        return centerY - (paint.ascent() + paint.descent()) / 2;
    }

    private static void drawCenteredText(Canvas canvas, Paint paint, String text, float x, float centerY,
            float size, int color, boolean bold, float maxWidth) {
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(size);
        paint.setColor(color);
        if (paint.measureText(text) > maxWidth) {
            text = TextUtils.ellipsize(text, new TextPaint(paint), Math.max(0, maxWidth), TextUtils.TruncateAt.END).toString();
        }
        canvas.drawText(text, x, centeredBaseline(paint, centerY), paint);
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
    private long historyRevision() {
        try {
            return history.revision();
        } catch (RuntimeException error) {
            return 0L;
        }
    }

    private static boolean validHistoryId(String id) {
        return id != null && id.matches("[1-9][0-9]{0,18}");
    }

    private static JSONObject accountState(boolean loading, JSONObject response) {
        JSONArray balances = response == null ? null : response.optJSONArray("balances");
        try {
            return new JSONObject().put("loading", loading)
                    .put("available", response != null && response.optBoolean("available"))
                    .put("balances", balances == null ? new JSONArray() : balances)
                    .put("checkedAt", response == null ? 0L : response.optLong("checkedAt"))
                    .put("error", response == null ? "" : response.optString("error"));
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static JSONObject accountError() {
        try {
            return new JSONObject().put("error", "无法查询账户余额，请重试。");
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void refreshAccountBalance() {
        long revision;
        synchronized (accountLock) {
            if (accountBalance.optBoolean("loading")) {
                return;
            }
            revision = ++accountRevision;
            accountBalance = accountState(true, null);
        }
        pushState();
        try {
            accountWorker.execute(() -> {
                JSONObject response;
                try {
                    AnalysisProvider.Profile current;
                    synchronized (accountLock) {
                        if (revision != accountRevision) {
                            return;
                        }
                        current = AnalysisProvider.load(getApplicationContext());
                    }
                    response = DeepSeekAccount.fetch(current);
                } catch (IOException | RuntimeException error) {
                    response = accountError();
                }
                JSONObject result = response;
                runOnUiThread(() -> finishAccountBalance(revision, result));
            });
        } catch (RejectedExecutionException error) {
            finishAccountBalance(revision, accountError());
        }
    }

    private void finishAccountBalance(long revision, JSONObject response) {
        synchronized (accountLock) {
            if (isDestroyed() || revision != accountRevision) {
                return;
            }
            accountBalance = accountState(false, response);
        }
        pushState();
    }

    private static JSONObject catalogState(JSONArray entries, boolean draft, boolean loading, String error) {
        JSONObject state = new JSONObject();
        try {
            state.put("models", entries == null ? new JSONArray() : entries);
            state.put("draft", draft);
            state.put("loading", loading);
            state.put("error", error);
        } catch (JSONException ignored) {
            // The values have fixed serializable types.
        }
        return state;
    }

    private void clearCatalog() {
        synchronized (catalogLock) {
            if (catalogRequest != null) {
                catalogRequest.cancel();
                catalogRequest = null;
            }
            catalog = catalogState(null, false, false, "");
        }
    }

    private void fetchModelCatalog(String address, String key, boolean draft, boolean clearKey) {
        AnalysisProvider.RequestScope request = new AnalysisProvider.RequestScope();
        synchronized (catalogLock) {
            clearCatalog();
            catalogRequest = request;
            catalog = catalogState(null, draft, true, "");
        }
        try {
            catalogWorker.execute(() -> {
                JSONObject state;
                try {
                    AnalysisProvider.Profile stored = AnalysisProvider.load(this);
                    String endpoint = !draft || address == null || address.trim().isEmpty() ? stored.endpoint : address.trim();
                    String enteredKey = !draft || key == null ? "" : key.trim();
                    String token = draft && clearKey ? "" : enteredKey.isEmpty() && endpoint.equals(stored.endpoint)
                            ? stored.apiKey : enteredKey;
                    AnalysisProvider.Profile requestProfile = new AnalysisProvider.Profile(endpoint, "", token,
                            stored.prompt, stored.imageInput, stored.audioInput, stored.maxTokens);
                    JSONArray models = AnalysisProvider.listModels(requestProfile, request);
                    state = catalogState(models, draft, false, models.length() == 0 ? "服务商未返回可选模型。" : "");
                } catch (IOException error) {
                    state = catalogState(null, draft, false, error.getMessage() == null
                            ? "暂时无法获取模型列表。" : error.getMessage());
                }
                synchronized (catalogLock) {
                    if (catalogRequest != request) {
                        return;
                    }
                    catalogRequest = null;
                    catalog = state;
                }
                runOnUiThread(this::pushState);
            });
        } catch (RejectedExecutionException ignored) {
            clearCatalog();
        }
        runOnUiThread(this::pushState);
    }

    private static boolean hasModality(JSONArray modalities, String modality) {
        for (int i = 0; i < modalities.length(); i++) {
            if (modality.equalsIgnoreCase(modalities.optString(i))) {
                return true;
            }
        }
        return false;
    }

    private final class ShellBridge {

        @JavascriptInterface
        public String getState() {
            try {
                JSONObject state = new JSONObject();
                state.put("theme", preferences.getInt("theme", 1) == 1 ? "night" : "day");
                state.put("versionName", versionName);
                state.put("workspace", workspace.state().optBoolean("selected"));
                boolean overlayAllowed = Settings.canDrawOverlays(ProbeActivity.this);
                int protection = overlayAllowed ? captureMode : CAPTURE_NONE;
                state.put("windowOpen", protection != CAPTURE_NONE);
                state.put("windowProtection", protection == CAPTURE_SKIPPED
                        ? "excluded" : protection == CAPTURE_SECURE ? "secure" : "off");
                state.put("compatibilityWindow", allowCompatibilityWindow());
                state.put("privacyBackends", privacySessions.snapshot());
                state.put("rootManagerAvailable", rootManagerAvailable);
                state.put("status", statusText);
                state.put("projectionActive", ScreenCaptureService.isActive());
                state.put("projectionConsentPending", projectionConsentPending);
                state.put("projectionStatus", projectionStatus);
                state.put("projectionError", projectionError);
                state.put("subtitleActive", subtitleActive);
                state.put("captionPreview", captionPreview);
                state.put("access", accessMode());
                state.put("webSearch", isWebSearchEnabled());
                state.put("deepSeekSearch", preferences.getBoolean("web_deepSeekSearch", true));
                state.put("magicContext", preferences.getBoolean("web_magicContext", false));
                state.put("reduceMotion", preferences.getBoolean("web_reduceMotion", false));
                state.put("island", preferences.getBoolean("web_island", false));
                state.put("notifications", getSystemService(NotificationManager.class).areNotificationsEnabled());
                state.put("background", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()));
                state.put("overlayAllowed", overlayAllowed);
                state.put("reviewingAccess", reviewingAccess);
                AnalysisStatus analysis = webAnalysisStatus;
                state.put("analysisRevision", analysis.revision);
                state.put("analysisPending", analysis.pending);
                state.put("analysisFailed", analysis.failed);
                state.put("analysisIsText", analysis.textQuestion);
                state.put("analysisResult", analysis.result);
                state.put("historyRevision", historyRevision());
                state.put("accountBalance", accountBalance);
                state.put("textZoom", preferences.getInt("webTextZoom", 100));
                JSONObject stats = new JSONObject();
                stats.put("blockCount", preferences.getInt("stat_blockCount", 0));
                stats.put("protectedMs", preferences.getLong("stat_protectedMs", 0L));
                stats.put("scanCount", preferences.getInt("stat_scanCount", 0));
                stats.put("lastScanAt", preferences.getLong("stat_lastScan", 0L));
                state.put("stats", stats);
                state.put("quality", preferences.getString("renderQuality", "medium"));
                JSONObject settings = new JSONObject();
                for (String key : new String[]{"bootStart", "hideIcon", "riskAlert",
                        "lowDisturb", "autoStart", "hideStatusInfo"}) {
                    settings.put(key, preferences.getBoolean("web_" + key, false));
                }
                settings.put("roundCorners", webStyleSetting("roundCorners"));
                settings.put("edgeHighlight", webStyleSetting("edgeHighlight"));
                state.put("settings", settings);
                return state.toString();
            } catch (Exception error) {
                return "{}";
            }
        }

        @JavascriptInterface
        public boolean setSetting(String key, boolean value) {
            if (!java.util.Arrays.asList("webSearch", "deepSeekSearch", "magicContext", "reduceMotion", "island",
                    "roundCorners", "edgeHighlight", "lowDisturb").contains(key)) {
                return false;
            }
            preferences.edit().putBoolean("web_" + key, value).apply();
            runOnUiThread(() -> applyWebSetting(key, value));
            return true;
        }

        @JavascriptInterface
        public boolean setConversationAccess(String access) {
            if (!java.util.Arrays.asList("web", "workspace", "full", "review").contains(access)) {
                return false;
            }
            if (!access.equals(accessMode())) {
                runOnUiThread(() -> {
                    cancelMediaWork(true);
                    cancelAccessReview();
                    attachedDocument = null;
                    if (ScreenCaptureService.isActive()) {
                        ScreenCaptureService.stop(ProbeActivity.this);
                    }
                    preferences.edit().putString("conversationAccess", access).apply();
                    pushState();
                });
            }
            return true;
        }

        @JavascriptInterface
        public void resetConversationAccess() {
            runOnUiThread(() -> {
                attachedDocument = null;
                cancelAccessReview();
            });
            setConversationAccess(DEFAULT_ACCESS);
        }

        @JavascriptInterface
        public void openWorkspace() {
            runOnUiThread(ProbeActivity.this::openWorkspace);
        }

        @JavascriptInterface
        public void runMediaMode(String mode, String question) {
            final String input = question == null ? "" : question.trim();
            runOnUiThread(() -> launchMediaMode(mode, input));
        }

        @JavascriptInterface
        public void searchWeb(String query) {
            if (query != null && query.length() <= 2000) {
                runOnUiThread(() -> openWebSearch(query.trim()));
            }
        }

        @JavascriptInterface
        public void searchWithDeepSeek(String query) {
            if (query != null && !query.trim().isEmpty() && query.codePointCount(0, query.length()) <= 128) {
                runApiSearch(query.trim());
            }
        }

        @JavascriptInterface
        public String getSearchState() {
            return searchState.toString();
        }

        @JavascriptInterface
        public void cancelApiSearch() {
            cancelSearch();
        }

        @JavascriptInterface
        public void openSearchResult(int index) {
            List<String> links = searchLinks;
            if (isWebSearchEnabled() && index >= 0 && index < links.size()) {
                runOnUiThread(() -> openDeviceSettings(new Intent(Intent.ACTION_VIEW, Uri.parse(links.get(index)))));
            }
        }

        @JavascriptInterface
        public void openSystemSettings(String screen) {
            if ("rootManager".equals(screen)) {
                runOnUiThread(ProbeActivity.this::openMagisk);
                return;
            }
            if ("shizuku".equals(screen)) {
                runOnUiThread(() -> {
                    Intent manager = getPackageManager().getLaunchIntentForPackage(SHIZUKU_MANAGER);
                    if (manager == null) {
                        updateStatus("请安装并启动官方 Shizuku，再返回选择这个后端。");
                    } else {
                        openDeviceSettings(manager);
                    }
                });
                return;
            }
            final Intent intent;
            switch (screen) {
                case "notifications":
                    intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    break;
                case "background":
                    intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                    break;
                case "permissions":
                    intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
                    break;
                case "overlay":
                    intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                    break;
                default:
                    return;
            }
            runOnUiThread(() -> openDeviceSettings(intent));
        }

        @JavascriptInterface
        public String getDiagnostics() {
            synchronized (diagnostics) {
                return diagnostics.toString();
            }
        }

        @JavascriptInterface
        public void saveTheme(String theme) {
            boolean night = "night".equals(theme);
            preferences.edit().putInt("theme", night ? 1 : 0).apply();
            runOnUiThread(() -> applyShellTheme(night));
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
            runOnUiThread(() -> requestPrivacyWindow(false));
        }

        @JavascriptInterface
        public void openCompatibilityWindow() {
            runOnUiThread(ProbeActivity.this::requestCompatibilityWindow);
        }

        @JavascriptInterface
        public void selectPrivacyBackend(String backend) {
            PrivacyBackend.Kind selected = PrivacyBackend.Kind.fromId(backend);
            runOnUiThread(() -> switchPrivacyBackend(selected));
        }

        @JavascriptInterface
        public void refreshPrivacyBackends() {
            runOnUiThread(privacySessions::refresh);
        }

        @JavascriptInterface
        public void startWirelessPairing() {
            runOnUiThread(wirelessPairing::show);
        }

        @JavascriptInterface
        public void closeWindow() {
            runOnUiThread(ProbeActivity.this::closeOverlay);
        }

        @JavascriptInterface
        public void setCompatibilityWindow(boolean enabled) {
            runOnUiThread(() -> changeCompatibilityWindow(enabled));
        }

        @JavascriptInterface
        public void analyzeScreen() {
            runOnUiThread(ProbeActivity.this::analyzeScreen);
        }

        @JavascriptInterface
        public void analyzeQuestion(String question) {
            String input = question == null ? null : question.trim();
            runOnUiThread(() -> ProbeActivity.this.analyzeScreen(input, AnalysisHistory.Source.SCREEN));
        }

        @JavascriptInterface
        public void askTextQuestion(String question) {
            askWithContext(question, "");
        }

        @JavascriptInterface
        public void askWithContext(String question, String context) {
            String input = question == null ? "" : question.trim();
            String previous = context == null || !preferences.getBoolean("web_magicContext", false)
                    ? "" : TextBoundaries.prefix(context, 2400);
            runOnUiThread(() -> {
                if ("web".equals(accessMode())) {
                    openWebSearch(input);
                } else {
                    String attachment = attachedDocument;
                    if (!input.isEmpty() && canStartAnalysis()) {
                        attachedDocument = null;
                    }
                    ProbeActivity.this.askTextQuestion(input, attachment == null ? previous : attachment);
                }
            });
        }

        @JavascriptInterface
        public String getHistory(String query, int offset, int limit) {
            return getHistoryFiltered(query, offset, limit, "all");
        }

        @JavascriptInterface
        public String getHistoryFiltered(String query, int offset, int limit, String filter) {
            try {
                return history.list(query, offset, limit, filter).toString();
            } catch (RuntimeException | JSONException error) {
                return "{\"error\":\"无法读取本机问答记录。\"}";
            }
        }

        @JavascriptInterface
        public String getHistoryItem(String id) {
            if (!validHistoryId(id)) {
                return "null";
            }
            try {
                return history.detail(id);
            } catch (RuntimeException | JSONException error) {
                return "null";
            }
        }

        @JavascriptInterface
        public boolean deleteHistoryItem(String id) {
            if (!validHistoryId(id)) {
                return false;
            }
            try {
                boolean deleted = history.delete(id);
                if (deleted) {
                    runOnUiThread(ProbeActivity.this::pushState);
                }
                return deleted;
            } catch (RuntimeException error) {
                return false;
            }
        }

        @JavascriptInterface
        public String getTokenUsage() {
            try {
                return history.tokenUsage().toString();
            } catch (RuntimeException | JSONException error) {
                return "{\"error\":\"无法读取本机 Token 用量。\"}";
            }
        }

        @JavascriptInterface
        public String getDetailedTokenUsage() {
            try {
                return history.detailedTokenUsage().toString();
            } catch (RuntimeException | JSONException error) {
                return "{\"error\":\"无法读取本机 Token 用量。\"}";
            }
        }

        @JavascriptInterface
        public String getModelCatalog() {
            return catalog.toString();
        }

        @JavascriptInterface
        public void refreshModelCatalog(String endpoint, String key, boolean draft, boolean clearKey) {
            fetchModelCatalog(endpoint, key, draft, clearKey);
        }

        @JavascriptInterface
        public String selectCatalogModel(String selected) {
            JSONArray entries = catalog.optJSONArray("models");
            if (selected == null || entries == null || catalog.optBoolean("draft")) {
                return "模型列表已失效，请重新获取。";
            }
            try {
                for (int i = 0; i < entries.length(); i++) {
                    JSONObject entry = entries.optJSONObject(i);
                    if (entry == null || !selected.equals(entry.optString("id"))) {
                        continue;
                    }
                    AnalysisProvider.Profile saved = AnalysisProvider.load(ProbeActivity.this);
                    JSONArray modalities = entry.optJSONArray("inputModalities");
                    boolean image = modalities == null ? saved.imageInput : hasModality(modalities, "image");
                    boolean audio = modalities == null ? saved.audioInput : hasModality(modalities, "audio");
                    return saveAnalysisConfig(saved.endpoint, "", selected, image, audio, false);
                }
            } catch (IOException error) {
                return "无法读取已保存的 API 配置。";
            }
            return "请重新获取该服务的模型列表。";
        }

        @JavascriptInterface
        public void refreshAccountBalance() {
            runOnUiThread(ProbeActivity.this::refreshAccountBalance);
        }

        @JavascriptInterface
        public void toggleProjection() {
            runOnUiThread(ProbeActivity.this::toggleProjection);
        }

        @JavascriptInterface
        public void toggleSubtitles() {
            runOnUiThread(() -> launchMediaMode("captions", ""));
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

        @JavascriptInterface
        public String saveAnalysisConfig(String endpoint, String apiKey, String model,
                boolean imageInput, boolean audioInput, boolean clearKey) {
            try {
                AnalysisProvider.Profile current = AnalysisProvider.load(ProbeActivity.this);
                String address = endpoint == null ? "" : endpoint.trim();
                String draftEndpoint = address.isEmpty() ? current.endpoint : address;
                String enteredKey = apiKey == null ? "" : apiKey.trim();
                boolean sameOrigin = AnalysisProvider.sameEndpointOrigin(current.endpoint, draftEndpoint);
                if (clearKey && !enteredKey.isEmpty()) {
                    return "清除已保存密钥时，请将密钥输入框留空。";
                }
                String nextKey = !clearKey && sameOrigin && enteredKey.isEmpty() ? current.apiKey : enteredKey;
                AnalysisProvider.Profile next = new AnalysisProvider.Profile(draftEndpoint,
                        model == null ? current.model : model, nextKey, current.prompt,
                        imageInput, audioInput, current.maxTokens);
                AnalysisProvider.validate(next);
                if (!sameOrigin && !current.apiKey.isEmpty() && !clearKey && enteredKey.isEmpty()) {
                    return "服务地址已更换，请填写新服务的密钥，或勾选清除已保存密钥。";
                }
                boolean credentialsChanged = !current.endpoint.equals(next.endpoint) || !current.apiKey.equals(next.apiKey);
                synchronized (accountLock) {
                    AnalysisProvider.save(ProbeActivity.this, next);
                    if (credentialsChanged) {
                        accountRevision++;
                        accountBalance = accountState(false, null);
                        clearCatalog();
                    }
                }
                boolean changed = credentialsChanged
                        || !current.model.equals(next.model) || current.imageInput != next.imageInput
                        || current.audioInput != next.audioInput;
                runOnUiThread(() -> {
                    if (isDestroyed()) {
                        return;
                    }
                    if (changed) {
                        cancelMediaWork(true);
                        cancelAccessReview();
                    }
                    modelImage = next.imageInput;
                    modelAudio = next.audioInput;
                    redrawOverlay();
                    updateStatus("模型配置已保存。");
                });
                return "";
            } catch (IOException error) {
                String message = error.getMessage();
                return message == null || message.isEmpty() ? "模型配置保存失败，请重试。" : message;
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
                json.put("hasKey", !profile.apiKey.isEmpty());
                json.put("imageInput", profile.imageInput);
                json.put("audioInput", profile.audioInput);
                json.put("balanceSupported", DeepSeekAccount.supports(profile.endpoint));
                json.put("searchSupported", DeepSeekWebSearch.supports(profile.endpoint));
                return json.toString();
            } catch (Exception error) {
                return "{}";
            }
        }

        /** 新增：小窗配色与透明度（旧版外观页的能力）。 */
        @JavascriptInterface
        public void setOverlayStyle(int colorIndex, int opacity) {
            int color = clamp(colorIndex, 0, PALETTES.length - 1);
            int alpha = clamp(opacity, MIN_OPACITY, 100);
            preferences.edit().putInt("color", color).putInt("opacity", alpha).apply();
            runOnUiThread(() -> {
                paletteIndex = color;
                opacityPercent = alpha;
                redrawOverlay();
            });
        }

        @JavascriptInterface
        public void setRoundCorners(boolean value) {
            setSetting("roundCorners", value);
        }

        @JavascriptInterface
        public void setEdgeHighlight(boolean value) {
            setSetting("edgeHighlight", value);
        }

        @JavascriptInterface
        public String getOverlayStyle() {
            try {
                JSONObject json = new JSONObject();
                json.put("color", clamp(preferences.getInt("color", 0), 0, PALETTES.length - 1));
                json.put("opacity", clamp(preferences.getInt("opacity", 100), MIN_OPACITY, 100));
                json.put("roundCorners", webStyleSetting("roundCorners"));
                json.put("edgeHighlight", webStyleSetting("edgeHighlight"));
                return json.toString();
            } catch (Exception error) {
                return "{}";
            }
        }
    }

    private boolean webStyleSetting(String key) {
        return preferences.getBoolean("web_" + key, preferences.getBoolean(key, true));
    }

    private void applyWebSetting(String key, boolean value) {
        if ("lowDisturb".equals(key)) {
            opacityPercent = value ? 70 : 100;
            preferences.edit().putInt("opacity", opacityPercent).apply();
        } else if ("roundCorners".equals(key)) {
            roundCorners = value;
        } else if ("edgeHighlight".equals(key)) {
            edgeHighlight = value;
        } else if ("island".equals(key)) {
            island.setEnabled(value);
            if (value && !Settings.canDrawOverlays(this)) {
                openDeviceSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            }
        } else if (("webSearch".equals(key) || "deepSeekSearch".equals(key)) && !value) {
            cancelSearch();
        }
        redrawOverlay();
    }

    private void pushState() {
        WebView view = webView;
        if (view == null) {
            return;
        }
        view.post(() -> {
            if (webView == view) {
                view.evaluateJavascript("window.__seransRefreshStats&&window.__seransRefreshStats()", null);
            }
        });
    }

}
