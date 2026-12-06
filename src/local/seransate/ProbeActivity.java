package local.seransate;

import local.seransate.FloatingCard.OverlayForm;
import static local.seransate.FloatingCard.CAPTURE_SECURE;
import static local.seransate.FloatingCard.CAPTURE_SKIPPED;
import static local.seransate.FloatingCard.CAPTURE_NONE;



import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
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
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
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
    private static final int WINDOW_WARN = 0xffffb4a0;
    private static final int ANALYSIS_MAX_CHARS = 6000;
    private static final long ANALYSIS_STREAM_REFRESH_MS = 75;
    private static final int MIN_OPACITY = 25;
    private static final int SUBTITLE_CHUNK_SECONDS = 3;
    private static final int SUBTITLE_MAX_CHARS = 8000;
    private static final int AUDIO_PERMISSION_REQUEST = 32;
    private static final int AUDIO_SECONDS = 12;
    private static final String COMPATIBILITY_WINDOW = "compatibilityWindow";
    private static final int SCREEN_CONSENT = 31;
    private static final String MAGISK_PACKAGE = "com.topjohnwu.magisk";
    private static final String SHIZUKU_MANAGER = "moe.shizuku.privileged.api";
    private static final int WORKSPACE_CONSENT = 33;
    private static final int DIAGNOSTIC_EXPORT = 34;
    private static final String DEFAULT_ACCESS = "workspace";
    private static final String[] COLOR_NAMES = {"雾紫", "青绿", "雾蓝", "暖棕"};
    private static final int[] PALETTES = {0xffd3c9ff, 0xff95efdc, 0xffa5ddff, 0xffffc79d};

    private final OverlayWindowHost<FloatingCard> overlayWindow = new OverlayWindowHost<>(CAPTURE_NONE);
    private SharedPreferences preferences;
    private String note;
    private FloatingCard.Placement overlayPlacement;
    private int opacityPercent;
    private int paletteIndex;
    private boolean roundCorners = true;
    private boolean edgeHighlight = true;
    private AlertDialog compatibilityConfirmation;
    private PrivacySessionManager privacySessions;
    private WirelessPairingUi wirelessPairing;
    private volatile boolean rootManagerAvailable;
    private static final int CLOSED_STAGE_HEIGHT = 222;
    private static final int OPEN_STAGE_HEIGHT = 177;
    private SettingsPage currentPage;
    private WebView webView;
    private AppUpdates appUpdates;
    private volatile String statusText = "";
    private String versionName = "";
    private long versionCode;
    private String signingFingerprint = "";
    private volatile CrashReports.Record lastCrash;
    private volatile String hiddenApiStatus = "not_checked";
    private volatile String overlayFailure = "";
    private volatile String diagnosticExportStatus = "";
    private boolean diagnosticExportPending;
    private volatile boolean projectionConsentPending;
    private volatile String projectionStatus = "";
    private volatile String projectionError = "";
    private volatile AnalysisStatus webAnalysisStatus = new AnalysisStatus(0, false, false, false, "", false, false);
    private boolean analysisPending;
    private boolean analysisShown;
    private boolean analysisFailed;
    private boolean overlayAnalysisFailed;
    private boolean audioSource;
    private boolean modelImage = true;
    private boolean modelAudio;
    private AnalysisProvider.RequestScope analysisRequest;
    private ScreenCaptureService.AnalysisHold mediaProjectionHold;
    private AnalysisStream analysisStream;
    private AnalysisRetry analysisRetry;
    private AnalysisProvider.RequestScope overlayQuestionRequest;
    private AnalysisHistory.Source analysisSource;
    private AnalysisProvider.RequestScope subtitleRequest;
    private boolean pendingAudioAfterPermission;
    private boolean pendingSubtitlesAfterPermission;
    private boolean activityResumed;
    private boolean privacyEntryPending;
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
            if (overlayWindow.view() == null || isFinishing() || isDestroyed()) {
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
        final boolean partial;
        final boolean retryable;

        AnalysisStatus(long revision, boolean pending, boolean failed, boolean textQuestion, String result,
                boolean partial, boolean retryable) {
            this.revision = revision;
            this.pending = pending;
            this.failed = failed;
            this.textQuestion = textQuestion;
            this.result = result;
            this.partial = partial;
            this.retryable = retryable;
        }
    }

    private static final class AnalysisRetry {
        final Runnable action;
        final boolean textQuestion;
        final boolean webVisible;

        AnalysisRetry(Runnable action, boolean textQuestion, boolean webVisible) {
            this.action = action;
            this.textQuestion = textQuestion;
            this.webVisible = webVisible;
        }
    }

    private final class AnalysisStream {
        final AnalysisProvider.RequestScope request;
        final AnalysisRetry retry;
        private final Runnable deliver = this::showLatest;
        private String latest = "";
        private String visible = "";
        private boolean scheduled;
        private boolean received;
        private boolean stopped;

        AnalysisStream(AnalysisProvider.RequestScope request, AnalysisRetry retry) {
            this.request = request;
            this.retry = retry;
        }

        synchronized void receive(String answer) {
            if (stopped || answer == null || answer.isEmpty()) return;
            latest = displayAnalysisText(answer);
            if (latest.isEmpty() || scheduled) return;
            scheduled = true;
            windowHandler.postDelayed(deliver, received ? ANALYSIS_STREAM_REFRESH_MS : 0);
            received = true;
        }

        synchronized boolean stop() {
            stopped = true;
            latest = "";
            windowHandler.removeCallbacks(deliver);
            return received;
        }

        private void showLatest() {
            String text;
            synchronized (this) {
                scheduled = false;
                if (stopped) return;
                text = latest;
            }
            if (analysisStream != this || analysisRequest != request || !analysisPending
                    || text.equals(visible) || isFinishing() || isDestroyed()) return;
            visible = text;
            if (!retry.textQuestion) {
                analysisResult = text;
                redrawOverlay();
            }
            if (retry.webVisible) publishAnalysisStatus(false, text, retry.textQuestion, true);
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
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            versionName = info.versionName;
            versionCode = info.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException ignored) {
            // Leave the app version unavailable if Android cannot resolve its package.
        }
        signingFingerprint = ReleaseIdentity.fingerprints(this);
        appUpdates = new AppUpdates(this, this::pushState, versionName, versionCode, signingFingerprint, state);
        lastCrash = CrashReports.read(this);
        diagnosticExportPending = state != null && state.getBoolean("diagnosticExportPending");
        overlayPlacement = new FloatingCard.Placement(preferences);
        workspace = new WorkspaceAccess(this);
        history = AnalysisHistory.get(this);
        note = preferences.getString("note", "");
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
        appUpdates.restore();
        updateStatus(null);
        ScreenCaptureService.addStateListener(projectionListener);
        updateProjectionStatus();
        if (state != null && PrivacyWindowShortcutActivity.ACTION.equals(getIntent().getAction())) {
            privacyEntryPending = state.getBoolean("privacyEntryPending");
        } else {
            applyIntent(getIntent());
        }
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
        appUpdates.resumed();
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
                hiddenApiStatus = "blocked";
                overlayFailure = "hidden_api_blocked";
                privacySessions.unsupportedSession();
                updateStatus("当前系统无法在严格小窗会话中提供截图排除。");
                break;
            case NONE:
                break;
        }
        openPrivacyEntryIfResumed();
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
        appUpdates.save(state);
        state.putBoolean("projectionConsentPending", projectionConsentPending);
        state.putString("projectionStatus", projectionStatus);
        state.putString("projectionError", projectionError);
        state.putBoolean("workspaceWriteRequested", workspaceWriteRequested);
        state.putBoolean("diagnosticExportPending", diagnosticExportPending);
        state.putBoolean("privacyEntryPending", privacyEntryPending);
        super.onSaveInstanceState(state);
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript(
                    "window.__seransGoBack ? window.__seransGoBack() : false", handled -> {
                        if ("false".equals(handled) && !isFinishing()) {
                            if (overlayWindow.view() == null && !preferences.getBoolean("web_island", false)) {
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
        appUpdates.close();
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
        if (appUpdates.onResult(requestCode, resultCode, data)) return;
        if (requestCode == DIAGNOSTIC_EXPORT) {
            completeDiagnosticExport(resultCode, data);
            return;
        }
        if (requestCode == WORKSPACE_CONSENT) {
            if (resultCode == RESULT_OK && data != null) {
                boolean writable = workspaceWriteRequested && "full".equals(accessMode());
                localDataWorker.execute(() -> {
                    try {
                        workspace.acceptDirectory(data, writable);
                        addDiagnostic(DiagnosticEvent.WORKSPACE_GRANTED);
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
            String error = ScreenCaptureService.getLastError();
            boolean releasedWhenIdle = ScreenCaptureService.wasIdleRelease();
            if (!releasedWhenIdle) cancelMediaWork();
            if (error != null) {
                projectionStatus = "failed";
                projectionError = error;
            } else if (releasedWhenIdle) {
                projectionStatus = "idle_released";
                projectionError = "";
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
        if (overlayWindow.protection() == CAPTURE_SECURE) {
            updateStatus("请先关闭兼容小窗，再识图，以免截屏被拦截或出现黑块。");
            return;
        }
        authorizeMedia("按需读取一帧屏幕图像", () -> analyzeAuthorizedScreen(question, source));
    }

    private void analyzeAuthorizedScreen(String question, AnalysisHistory.Source source) {
        if (overlayWindow.protection() == CAPTURE_SECURE) {
            updateStatus("请先关闭兼容小窗，再识图，以免截屏被拦截或出现黑块。");
            return;
        }
        if (!canStartAnalysis()) {
            return;
        }
        clearAnalysisRetry(true);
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
        mediaProjectionHold = ScreenCaptureService.holdForAnalysis();
        analysisPending = true;
        analysisFailed = false;
        audioSource = false;
        startAnalysisStream(request, false, source != AnalysisHistory.Source.WINDOW_IMAGE,
                () -> analyzeScreen(question, source));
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
                    addDiagnostic(DiagnosticEvent.CAPTURE_OBSCURED);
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
        clearAnalysisRetry(true);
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
        mediaProjectionHold = ScreenCaptureService.holdForAnalysis();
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
        clearAnalysisRetry(true);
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
        startAnalysisStream(request, !showInWindow, !showInWindow,
                () -> askTextQuestion(question, context, showInWindow));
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

    private void startAnalysisStream(AnalysisProvider.RequestScope request, boolean textQuestion,
            boolean webVisible, Runnable retry) {
        AnalysisStream stream = new AnalysisStream(request, new AnalysisRetry(retry, textQuestion, webVisible));
        analysisStream = stream;
        request.setProgress(stream::receive);
    }

    private AnalysisRetry stopAnalysisStream() {
        AnalysisStream stream = analysisStream;
        analysisStream = null;
        return stream != null && stream.stop() ? stream.retry : null;
    }

    private void clearAnalysisRetry(boolean includeTextQuestion) {
        AnalysisRetry previousRetry = analysisRetry;
        if (previousRetry == null || (!includeTextQuestion && previousRetry.textQuestion)) return;
        analysisRetry = null;
        AnalysisStatus previous = webAnalysisStatus;
        if (previous.retryable) publishAnalysisStatus(false, previous.result, previous.textQuestion);
        if (!previousRetry.textQuestion) redrawOverlay();
    }

    private void retryAnalysis(boolean fromOverlay) {
        AnalysisRetry retry = analysisRetry;
        if (retry == null || !canStartAnalysis() || "web".equals(accessMode())
                || (fromOverlay ? retry.textQuestion : !retry.webVisible)) return;
        clearAnalysisRetry(true);
        retry.action.run();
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
            analysisRetry = stopAnalysisStream();
            overlayQuestionRequest = null;
            analysisRequest = null;
            analysisSource = null;
            releaseMediaProjectionHold();
            finishAnalysis(message, true, textQuestion);
        }
    }

    private void completeAnalysis(AnalysisProvider.RequestScope request, AnalysisProvider.Profile profile,
            AnalysisHistory.Source source, AnalysisProvider.AnalysisResult result) {
        if (analysisRequest != request || isDestroyed()) {
            return;
        }
        stopAnalysisStream();
        analysisRequest = null;
        analysisSource = null;
        releaseMediaProjectionHold();
        boolean textQuestion = source == AnalysisHistory.Source.QUESTION && overlayQuestionRequest != request;
        overlayQuestionRequest = null;
        if (result.answer == null || result.answer.trim().isEmpty()) {
            finishAnalysis(result.answer, true, textQuestion);
            return;
        }
        long timestamp = System.currentTimeMillis();
        String question = result.question == null ? "" : result.question.trim();
        finishAnalysis(result.answer, false, textQuestion);
        try {
            localDataWorker.execute(() -> {
                try {
                    history.append(timestamp, source, question, profile, result);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Unable to store local analysis history");
                }
                pushState();
            });
        } catch (RejectedExecutionException ignored) {
            Log.w(TAG, "Local analysis history worker is unavailable");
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

    private void releaseMediaProjectionHold() {
        if (mediaProjectionHold == null) return;
        mediaProjectionHold.close();
        mediaProjectionHold = null;
    }

    private void cancelMediaWork(boolean includeTextQuestion) {
        stopSubtitleSession();
        pendingAudioAfterPermission = false;
        pendingSubtitlesAfterPermission = false;
        clearAnalysisRetry(includeTextQuestion);
        boolean textQuestion = analysisSource == AnalysisHistory.Source.QUESTION && overlayQuestionRequest == null;
        if (analysisRequest != null && (includeTextQuestion || !textQuestion)) {
            analysisRequest.cancel();
            stopAnalysisStream();
            overlayQuestionRequest = null;
            analysisRequest = null;
            analysisSource = null;
            releaseMediaProjectionHold();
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
        String message = displayAnalysisText(text);
        if (message.isEmpty()) {
            message = "分析服务没有返回可显示的内容。";
            analysisFailed = true;
        }
        Log.i(TAG, "Analysis finished failed=" + analysisFailed + " chars=" + message.length());
        if (textQuestion) {
            publishAnalysisStatus(true, message, true);
        } else {
            showAnalysisText(message);
        }
    }

    private static String displayAnalysisText(String text) {
        String message = text == null ? "" : text.trim();
        return message.length() > ANALYSIS_MAX_CHARS
                ? TextBoundaries.prefix(message, ANALYSIS_MAX_CHARS) + "…" : message;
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
        publishAnalysisStatus(finished, result, textQuestion, false);
    }

    private void publishAnalysisStatus(boolean finished, String result, boolean textQuestion, boolean partial) {
        long revision = webAnalysisStatus.revision + (finished ? 1 : 0);
        boolean retryable = finished && analysisFailed && analysisRetry != null && analysisRetry.webVisible;
        webAnalysisStatus = new AnalysisStatus(revision, analysisPending, analysisFailed, textQuestion, result,
                partial, retryable);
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
        if (overlayWindow.view() == null || !canSwapContent()) {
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
        clearAnalysisRetry(true);
        subtitleText.setLength(0);
        captionPreview = "";
        subtitleShown = true;
        analysisShown = false;
        subtitleActive = true;
        FloatingCard shown = overlayWindow.view();
        if (shown != null) shown.followSubtitle();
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
        addDiagnostic(result == null ? DiagnosticEvent.REVIEW_UNFINISHED : DiagnosticEvent.REVIEW_COMPLETE);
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

    private enum DiagnosticEvent {
        WORKSPACE_GRANTED("已更新工作区授权"),
        CAPTURE_OBSCURED("屏幕采集画面超过三分之二接近纯黑"),
        REVIEW_UNFINISHED("权限审查请求未完成"),
        REVIEW_COMPLETE("已收到权限审查结果"),
        BROWSER_SEARCH("已打开浏览器搜索"),
        API_SEARCH_COMPLETE("DeepSeek 联网搜索请求已结束"),
        WORKSPACE_COPY("已保存一份工作区文档副本"),
        PROTECTION_UNAVAILABLE("系统未提供小窗要求的截屏保护"),
        COMPATIBILITY_OPEN("兼容小窗已开启"),
        STRICT_OPEN("隐私小窗已开启");

        final String label;

        DiagnosticEvent(String label) {
            this.label = label;
        }
    }

    private void addDiagnostic(DiagnosticEvent event) {
        synchronized (diagnostics) {
            if (diagnostics.length() >= 24) {
                diagnostics.remove(0);
            }
            JSONObject item = new JSONObject();
            try {
                item.put("at", System.currentTimeMillis());
                item.put("code", event.name());
                item.put("event", event.label);
                diagnostics.put(item);
            } catch (JSONException ignored) {
                // Fixed keys and a local message.
            }
        }
    }

    private JSONObject diagnosticReport() {
        JSONObject report = new JSONObject();
        try {
            JSONObject app = new JSONObject();
            app.put("versionName", versionName);
            app.put("versionCode", versionCode);
            app.put("androidApi", Build.VERSION.SDK_INT);
            app.put("signingFingerprintSha256", signingFingerprint);
            JSONObject backends = privacySessions.snapshot();
            boolean permission = Settings.canDrawOverlays(this);
            int protection = permission ? overlayWindow.protection() : CAPTURE_NONE;
            String recent = overlayFailure;
            JSONObject overlayReport = new JSONObject();
            overlayReport.put("mode", protection == CAPTURE_SKIPPED ? "excluded"
                    : protection == CAPTURE_SECURE ? "secure" : "off");
            overlayReport.put("overlayAllowed", permission);
            overlayReport.put("hiddenApi", hiddenApiStatus);
            overlayReport.put("backend", backends.optString("selected"));
            overlayReport.put("sessionReady", backends.optBoolean("sessionReady"));
            String backendFailure = backends.optString("failure");
            overlayReport.put("backendFailure", backendFailure);
            overlayReport.put("recentFailure", recent.isEmpty() ? backendFailure : recent);
            report.put("schema", 1);
            report.put("app", app);
            report.put("overlay", overlayReport);
            CrashReports.Record crash = lastCrash;
            report.put("crash", crash == null ? JSONObject.NULL : crash.toJson());
            synchronized (diagnostics) {
                report.put("events", new JSONArray(diagnostics.toString()));
            }
        } catch (JSONException ignored) {
            return new JSONObject();
        }
        return report;
    }

    private void chooseDiagnosticExport() {
        if (!activityResumed || diagnosticExportPending || "writing".equals(diagnosticExportStatus)) return;
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "serans-ate-diagnostics.json");
        diagnosticExportPending = true;
        diagnosticExportStatus = "choosing";
        pushState();
        try {
            startActivityForResult(create, DIAGNOSTIC_EXPORT);
        } catch (android.content.ActivityNotFoundException unavailable) {
            diagnosticExportPending = false;
            diagnosticExportStatus = "failed";
            pushState();
        }
    }

    private void completeDiagnosticExport(int resultCode, Intent data) {
        if (!diagnosticExportPending) return;
        diagnosticExportPending = false;
        Uri destination = data != null ? data.getData() : null;
        if (resultCode != RESULT_OK || destination == null) {
            diagnosticExportStatus = "cancelled";
            pushState();
            return;
        }
        if (!"content".equals(destination.getScheme())) {
            diagnosticExportStatus = "failed";
            pushState();
            return;
        }
        diagnosticExportStatus = "writing";
        pushState();
        JSONObject snapshot = diagnosticReport();
        localDataWorker.execute(() -> {
            boolean saved = false;
            try (java.io.OutputStream target = getContentResolver().openOutputStream(destination, "wt")) {
                if (target != null) {
                    target.write(snapshot.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    saved = true;
                }
            } catch (IOException | JSONException | SecurityException failure) {
                saved = false;
            }
            final String result = saved ? "saved" : "failed";
            runOnUiThread(() -> {
                diagnosticExportStatus = result;
                pushState();
            });
        });
    }

    private void acknowledgeCrashNotice() {
        CrashReports.Record visible = lastCrash;
        if (visible == null || !visible.isUnread()) return;
        localDataWorker.execute(() -> {
            if (!CrashReports.markSeen(this, visible.id)) return;
            lastCrash = CrashReports.read(this);
            pushState();
        });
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
        addDiagnostic(DiagnosticEvent.BROWSER_SEARCH);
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
                addDiagnostic(DiagnosticEvent.API_SEARCH_COMPLETE);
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
                            addDiagnostic(DiagnosticEvent.WORKSPACE_COPY);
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
                if (overlayWindow.protection() != CAPTURE_NONE || !privacySessions.canDisplayStrict()) {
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

    private void resetOverlayScroll() {
        FloatingCard shown = overlayWindow.view();
        if (shown != null) {
            shown.resetScroll();
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    private void redrawOverlay() {
        FloatingCard shown = overlayWindow.view();
        if (shown != null) shown.drawCard();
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
        if (PrivacyWindowShortcutActivity.ACTION.equals(intent.getAction())) {
            privacyEntryPending = true;
            openPrivacyEntryIfResumed();
            return;
        }
        String mode = intent.getStringExtra("mode");
        if ("close".equals(mode)) {
            closeOverlay();
        } else if ("skip".equals(mode) || "secure".equals(mode)) {
            showOverlay("skip");
        }
    }

    private void openPrivacyEntryIfResumed() {
        if (!activityResumed || !privacyEntryPending) return;
        privacyEntryPending = false;
        FloatingCard shown = overlayWindow.view();
        if (shown == null || shown.isCompatibility() || !shown.isAttachedToWindow()) {
            requestPrivacyWindow(false);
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
        if (overlayWindow.view() != null) {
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
            overlayFailure = "overlay_permission_required";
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


    private final FloatingCard.Listener floatingCardListener = new FloatingCard.Listener() {
        @Override public FloatingCard.RenderState readState() {
            boolean canRetry = analysisShown && overlayAnalysisFailed && !subtitleShown
                    && analysisRetry != null && !analysisRetry.textQuestion;
            boolean streaming = analysisStream != null && !analysisStream.retry.textQuestion
                    && !analysisStream.visible.isEmpty();
            return new FloatingCard.RenderState(subtitleText.toString(), analysisResult, note,
                    opacityPercent, PALETTES[paletteIndex], analysisPending, subtitleShown, analysisShown,
                    overlayAnalysisFailed, subtitleActive, modelImage, modelAudio, audioSource, roundCorners,
                    edgeHighlight, canStartAnalysis(), canSwapContent(), canRetry, streaming);
        }

        @Override public void close() { closeOverlay(); }

        @Override public void act(FloatingCard.OverlayTouch action) {
            switch (action) {
                case ASK_AGAIN: retryAnalysis(true); break;
                case ANALYZE: analyzeScreen(null, AnalysisHistory.Source.WINDOW_IMAGE); break;
                case AUDIO: transcribeScreen(); break;
                case SUBTITLE: toggleSubtitles(); break;
                case SWAP_CONTENT: toggleAnalysisView(); break;
                default: break;
            }
        }

        @Override public void submitQuestion(String question, String context) {
            askTextQuestion(question, context, true);
        }

        @Override public boolean activityResumed() { return activityResumed; }

        @Override public void questionUnavailable() {
            updateStatus("请回到 SERANS-ATE 后再输入追问。");
        }

        @Override public boolean excludeFromCapture(FloatingCard view) {
            return ProbeActivity.this.excludeFromCapture(view);
        }

        @Override public void protectionUnavailable() {
            boolean captions = captionsOnOpen;
            closeOverlay();
            privacySessions.unsupportedSession();
            if (captions) toggleSubtitles();
            else showSkipUnavailable();
        }

        @Override public void surfaceReady(FloatingCard view) {
            if (captionsOnOpen) {
                view.post(() -> {
                    if (overlayWindow.owns(view) && captionsOnOpen) {
                        captionsOnOpen = false;
                        toggleSubtitles();
                    }
                });
            }
        }

        @Override public void framePresented(boolean compatibility) {
            updateStatus(compatibility
                    ? "兼容小窗已开启。截图可能被系统拦截，录屏也可能出现黑块。"
                    : "小窗已开启。截屏和录屏里不会出现它。");
            addDiagnostic(compatibility ? DiagnosticEvent.COMPATIBILITY_OPEN : DiagnosticEvent.STRICT_OPEN);
        }

        @Override public void suspended() { updateStatus("悬浮窗已暂停显示。"); }

        @Override public void detached() {
            resetOverlayState();
            updateStatus("系统已关闭悬浮窗。");
        }

        @Override public void lost(FloatingCard view, String code, String message) {
            overlayLost(view, code, message);
        }
    };

    private void attachOverlay(OverlayForm form, boolean compatibility) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (compatibility) {
            flags |= WindowManager.LayoutParams.FLAG_SECURE;
        }
        WindowManager.LayoutParams window = new WindowManager.LayoutParams(
                dp(FloatingCard.CARD_WIDTH), dp(FloatingCard.CARD_HEIGHT), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags, PixelFormat.TRANSLUCENT);
        window.gravity = Gravity.TOP | Gravity.LEFT;
        window.setFitInsetsTypes(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        window.setFitInsetsIgnoringVisibility(true);
        window.setTitle(getApplicationInfo().loadLabel(getPackageManager()));

        overlayFailure = "";
        FloatingCard view = new FloatingCard(this, overlayWindow, overlayPlacement,
                floatingCardListener, window, form, compatibility);
        island.setWindowOpen(true);
        try {
            overlayWindow.attach(view, getSystemService(WindowManager.class), window);
            windowHandler.postDelayed(overlayPermissionCheck, 750L);
        } catch (WindowManager.BadTokenException | SecurityException ex) {
            overlayLost(view, "attach_failed", "系统暂时无法显示悬浮窗。");
        }
    }

    private void refreshOverlayPermission() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        FloatingCard shown = overlayWindow.view();
        if (shown != null && !Settings.canDrawOverlays(this)) {
            overlayLost(shown, "overlay_permission_revoked", "悬浮窗权限已撤销，小窗已关闭。");
            return;
        }
        island.refresh();
        pushState();
    }

    private void overlayLost(FloatingCard view, String code, String message) {
        if (!overlayWindow.owns(view)) {
            return;
        }
        overlayFailure = code;
        boolean startCaptions = captionsOnOpen;
        closeOverlay();
        if (startCaptions) {
            toggleSubtitles();
            return;
        }
        updateStatus(message);
    }

    private boolean excludeFromCapture(SurfaceView view) {
        StrictSurfaceProtection.Outcome outcome = StrictSurfaceProtection.exclude(view);
        hiddenApiStatus = outcome.hiddenApiStatus;
        if (!outcome.failure.isEmpty()) overlayFailure = outcome.failure;
        return outcome == StrictSurfaceProtection.Outcome.EXCLUDED;
    }

    void closeOverlay() {
        OverlayWindowHost.Attachment<FloatingCard> closing = overlayWindow.retire();
        resetOverlayState();
        if (closing != null) closing.remove(FloatingCard::releaseControls);
        updateStatus(null);
    }

    private void resetOverlayState() {
        windowHandler.removeCallbacks(overlayPermissionCheck);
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
            FloatingCard shown = overlayWindow.view();
            if (shown != null && shown.isCompatibility()) {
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
        addDiagnostic(DiagnosticEvent.PROTECTION_UNAVAILABLE);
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
            OverlayRenderer.fill(canvas, paint, 0, 0, 40, 40, 7, 0xffe7eadc);
            OverlayRenderer.outline(canvas, paint, 0.5f, 0.5f, 39.5f, 39.5f, 7, 0xffc6ceb5);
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
                state.put("versionCode", versionCode);
                state.put("signingFingerprintSha256", signingFingerprint);
                CrashReports.Record crash = lastCrash;
                state.put("crashPending", crash != null && crash.isUnread());
                state.put("diagnosticExportStatus", diagnosticExportStatus);
                state.put("workspace", workspace.state().optBoolean("selected"));
                boolean overlayAllowed = Settings.canDrawOverlays(ProbeActivity.this);
                int protection = overlayAllowed ? overlayWindow.protection() : CAPTURE_NONE;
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
                state.put("oemBackgroundFamily", OemBackgroundSettings.family());
                state.put("overlayAllowed", overlayAllowed);
                state.put("reviewingAccess", reviewingAccess);
                AnalysisStatus analysis = webAnalysisStatus;
                state.put("analysisRevision", analysis.revision);
                state.put("analysisPending", analysis.pending);
                state.put("analysisFailed", analysis.failed);
                state.put("analysisIsText", analysis.textQuestion);
                state.put("analysisResult", analysis.result);
                state.put("analysisPartial", analysis.partial);
                state.put("analysisRetryable", analysis.retryable);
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
                clearAnalysisRetry(true);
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
            if ("oemStartup".equals(screen) || "oemBackground".equals(screen)) {
                runOnUiThread(() -> {
                    if (activityResumed && !OemBackgroundSettings.open(ProbeActivity.this, "oemStartup".equals(screen))) {
                        updateStatus(getString(R.string.oem_settings_unavailable));
                    }
                });
                return;
            }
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
        public String getDiagnosticReport() {
            return diagnosticReport().toString();
        }

        @JavascriptInterface
        public void exportDiagnosticReport() {
            runOnUiThread(ProbeActivity.this::chooseDiagnosticExport);
        }

        @JavascriptInterface
        public void dismissCrashNotice() {
            runOnUiThread(ProbeActivity.this::acknowledgeCrashNotice);
        }

        @JavascriptInterface
        public String getAppUpdate() {
            return appUpdates.snapshot();
        }

        @JavascriptInterface
        public void checkAppUpdate() {
            runOnUiThread(() -> { if (activityResumed) appUpdates.check(); });
        }

        @JavascriptInterface
        public void downloadAppUpdate() {
            runOnUiThread(() -> { if (activityResumed) appUpdates.download(); });
        }

        @JavascriptInterface
        public void chooseAppUpdateFile() {
            runOnUiThread(() -> { if (activityResumed) appUpdates.chooseFile(); });
        }

        @JavascriptInterface
        public void installAppUpdate() {
            runOnUiThread(() -> { if (activityResumed) appUpdates.install(); });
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
        public void retryAnalysis() {
            runOnUiThread(() -> ProbeActivity.this.retryAnalysis(false));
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
