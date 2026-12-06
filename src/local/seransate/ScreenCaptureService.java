package local.seransate;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ScreenCaptureService extends Service {
    private static final String START = "local.seransate.START_SCREEN_CAPTURE";
    private static final String STOP = "local.seransate.STOP_SCREEN_CAPTURE";
    private static final String RESULT_CODE = "consentResultCode";
    private static final String RESULT_DATA = "consentData";
    private static final String CHANNEL_ID = "screen_analysis_session";
    private static final int NOTIFICATION_ID = 771;
    private static final int MAX_IMAGE_EDGE = 1600;
    private static final long CAPTURE_TIMEOUT_MS = 5000;
    private static final int AUDIO_SAMPLE_RATE = 16000;
    private static final int AUDIO_CHANNELS = 1;
    private static final int AUDIO_BITS_PER_SAMPLE = 16;
    private static final int AUDIO_BYTES_PER_SAMPLE = AUDIO_BITS_PER_SAMPLE / 8;
    private static final int AUDIO_BYTE_RATE = AUDIO_SAMPLE_RATE * AUDIO_CHANNELS * AUDIO_BYTES_PER_SAMPLE;
    private static final int AUDIO_BLOCK_ALIGN = AUDIO_CHANNELS * AUDIO_BYTES_PER_SAMPLE;
    private static final int AUDIO_BUFFER_FACTOR = 4;
    private static final int AUDIO_MIN_SECONDS = 3;
    private static final int AUDIO_MAX_SECONDS = 20;
    private static final long AUDIO_READ_GRACE_MS = 1500;
    private static final String TAG = "ScreenAudioCapture";
    static final String OBSCURED_FRAME = "共享画面超过三分之二接近纯黑，可能被系统遮挡。可切换到内容清晰的画面后再试。";
    private static final String NOT_ACTIVE = "请先在主界面开启屏幕分析授权。";
    private static final String AUDIO_NO_PROJECTION = "请先在主界面授权屏幕分析。";
    private static final String AUDIO_NO_PERMISSION = "需要麦克风权限才能听取屏幕声音。";
    private static final String AUDIO_BUSY = "正在听取声音，请稍候。";
    private static final String AUDIO_STOPPED = "屏幕分析授权已停止，无法继续听取声音。";
    private static final String AUDIO_NO_SOUND = "没有取到屏幕声音，请确认设备正在播放音频。";
    private static final String AUDIO_FAILED = "无法听取屏幕声音，请稍后重试。";
    private static final String SUBTITLE_RUNNING = "正在持续听取声音，请先停止实时字幕。";
    private static final String SCREEN_BUSY = "正在读取屏幕，请稍候。";
    private static final int SUBTITLE_MIN_SECONDS = 2;
    private static final int SUBTITLE_MAX_SECONDS = 10;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Runnable> STATE_LISTENERS = new CopyOnWriteArrayList<>();

    private static volatile ScreenCaptureService activeInstance;
    private static volatile String lastError;
    private static volatile boolean lastReleaseWasIdle;

    private HandlerThread workerThread;
    private Handler worker;
    private ProjectionIdleTimer idleTimer;
    private volatile boolean destroyed;
    private volatile boolean sessionActive;
    private volatile boolean ending;
    private volatile boolean idleExpired;
    private int analysisHolds;
    private boolean projectionStopped;
    private MediaProjection projection;
    private MediaProjection.Callback projectionCallback;
    private VirtualDisplay display;
    private ImageReader reader;
    private CaptureCallback pending;
    private int displayWidth;
    private int displayHeight;
    private int density;
    private final Runnable captureTimeout = () -> failPending("没有收到屏幕画面，请稍后重试。");
    private final Object audioLock = new Object();
    private volatile AudioRecord audioRecord;
    private volatile boolean audioStopRequested;
    private volatile String audioAbortMessage;
    private AudioCallback audioCallback;
    // 占用与检查必须在同一把锁里完成，否则两路调用会同时通过“未在录制”的判断。
    private boolean audioCapturing;
    // 分段录制的会话标识：停止后主线程上仍在排队的旧分段靠它作废，不再回调。
    private volatile Object subtitleSession;
    private volatile boolean subtitleStopped;
    private volatile SubtitleCallback subtitleCallback;
    private volatile AudioRecord subtitleRecord;

    public interface CaptureCallback {
        void onCaptured(byte[] jpeg);
        void onError(String message);
    }

    public interface AudioCallback {
        void onCaptured(byte[] wav);
        void onError(String message);
    }

    public interface SubtitleCallback {
        void onChunk(byte[] wav);
        void onError(String message);
    }

    public static void start(Context context, int consentResultCode, Intent consentData) {
        if (consentResultCode != Activity.RESULT_OK || consentData == null) {
            throw new IllegalArgumentException("Screen capture consent was not granted");
        }
        lastError = null;
        lastReleaseWasIdle = false;
        Intent intent = new Intent(context, ScreenCaptureService.class).setAction(START)
                .putExtra(RESULT_CODE, consentResultCode)
                .putExtra(RESULT_DATA, consentData);
        context.startForegroundService(intent);
    }

    public static void stop(Context context) {
        ScreenCaptureService service = activeInstance;
        if (service != null) {
            service.ending = true;
            service.sessionActive = false;
        }
        context.stopService(new Intent(context, ScreenCaptureService.class));
    }

    public static boolean isActive() {
        ScreenCaptureService service = activeInstance;
        return service != null && service.sessionActive && !service.destroyed;
    }

    public static void cancelPendingCapture() {
        ScreenCaptureService service = activeInstance;
        if (service != null) {
            service.worker.post(() -> service.failPending("屏幕读取已取消。"));
            service.abortAudioCapture();
        }
    }

    public static String getLastError() {
        return lastError;
    }

    static boolean wasIdleRelease() {
        return lastReleaseWasIdle;
    }

    static AnalysisHold holdForAnalysis() {
        ScreenCaptureService service = activeInstance;
        if (service == null) return null;
        synchronized (service.audioLock) {
            if (!service.sessionActive || service.ending) return null;
            service.analysisHolds++;
        }
        service.refreshIdleTimer();
        return new AnalysisHold(service);
    }

    static final class AnalysisHold implements AutoCloseable {
        private ScreenCaptureService owner;

        AnalysisHold(ScreenCaptureService owner) {
            this.owner = owner;
        }

        @Override
        public synchronized void close() {
            ScreenCaptureService service = owner;
            if (service == null) return;
            owner = null;
            synchronized (service.audioLock) {
                service.analysisHolds--;
            }
            service.refreshIdleTimer();
        }
    }

    public static void addStateListener(Runnable listener) {
        STATE_LISTENERS.addIfAbsent(listener);
    }

    public static void removeStateListener(Runnable listener) {
        STATE_LISTENERS.remove(listener);
    }

    public static void capture(CaptureCallback callback) {
        if (callback == null) {
            return;
        }
        ScreenCaptureService service = activeInstance;
        Handler handler = service == null ? null : service.worker;
        if (handler == null || !handler.post(() -> service.requestFrame(callback))) {
            postError(callback, NOT_ACTIVE);
        }
    }

    public static void captureAudio(int seconds, AudioCallback callback) {
        if (callback == null) {
            return;
        }
        ScreenCaptureService service = activeInstance;
        Handler handler = service == null ? null : service.worker;
        if (handler == null || !handler.post(() -> service.beginAudioCapture(seconds, callback))) {
            postAudioError(callback, AUDIO_NO_PROJECTION);
        }
    }

    public static void startSubtitles(int chunkSeconds, SubtitleCallback callback) {
        if (callback == null) {
            return;
        }
        ScreenCaptureService service = activeInstance;
        Handler handler = service == null ? null : service.worker;
        if (service == null || handler == null) {
            postSubtitleError(callback, AUDIO_NO_PROJECTION);
            return;
        }
        // 在这里同步占位：连点两次时第二次立刻失败，而不是等 worker 排到时才发现已在录。
        Object token = service.claimSubtitles(callback);
        if (token == null) {
            postSubtitleError(callback, service.destroyed ? AUDIO_NO_PROJECTION : AUDIO_BUSY);
            return;
        }
        if (!handler.post(() -> service.startSubtitleRecording(token, chunkSeconds))) {
            service.abandonSubtitles(token);
            postSubtitleError(callback, AUDIO_NO_PROJECTION);
        }
    }

    public static void stopSubtitles() {
        ScreenCaptureService service = activeInstance;
        AudioRecord record = service == null ? null : service.endSubtitles();
        if (record != null) {
            // 阻塞中的 read() 只有 stop() 能唤醒，否则线程要等到下一段音频才退出。
            stopAudioRecord(record);
        }
    }

    public static boolean isSubtitlesActive() {
        ScreenCaptureService service = activeInstance;
        return service != null && service.subtitleSession != null && !service.subtitleStopped;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        workerThread = new HandlerThread("ScreenAnalysisCapture");
        workerThread.start();
        worker = new Handler(workerThread.getLooper());
        idleTimer = new ProjectionIdleTimer(worker::postDelayed, worker::removeCallbacks,
                this::projectionBusy, this::expireProjectionIfIdle);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (!START.equals(action)) {
            ending = true;
            sessionActive = false;
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        // 前台通知必须在本回调内尽快挂上，否则 startForegroundService 会超时。
        try {
            startForeground(NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } catch (RuntimeException exception) {
            lastError = "无法启动屏幕分析，请重新授权。";
            notifyStateChanged();
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        // 已有可用会话时忽略重复 START；创建过程中的重复由 worker 串行消化。
        if (destroyed || ending || sessionActive) {
            return START_NOT_STICKY;
        }

        int result = intent.getIntExtra(RESULT_CODE, Activity.RESULT_CANCELED);
        Intent consent = Build.VERSION.SDK_INT >= 33
                ? intent.getParcelableExtra(RESULT_DATA, Intent.class)
                : intent.getParcelableExtra(RESULT_DATA);
        worker.post(() -> startProjection(result, consent));
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (Build.VERSION.SDK_INT >= 34) {
            // Android 14 起由 onCapturedContentResize 上报真实捕获尺寸，这里不再重复重设。
            return;
        }
        Rect bounds = currentBounds();
        if (bounds == null) {
            return;
        }
        int width = bounds.width();
        int height = bounds.height();
        worker.post(() -> resizeProjection(width, height));
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        ending = true;
        sessionActive = false;
        publishInactive(null);
        final HandlerThread thread = workerThread;
        Handler handler = worker;
        Runnable cleanup = () -> {
            releaseProjection();
            if (thread != null) {
                thread.quitSafely();
            }
        };
        if (handler == null || !handler.post(cleanup)) {
            cleanup.run();
        }
        super.onDestroy();
    }

    private void startProjection(int result, Intent consent) {
        if (destroyed || ending || projection != null) {
            // 串行执行时已有投影说明这是重复 START，直接忽略，避免重复注册回调。
            return;
        }
        releaseProjection();
        try {
            MediaProjection next = getSystemService(MediaProjectionManager.class).getMediaProjection(result, consent);
            if (next == null) {
                throw new IllegalStateException("Missing screen projection");
            }
            projection = next;
            projectionStopped = false;
            projectionCallback = new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    if (projection != next) {
                        return;
                    }
                    projectionStopped = true;
                    endProjection(null);
                }

                @Override
                public void onCapturedContentResize(int width, int height) {
                    if (projection == next) {
                        resizeProjection(width, height);
                    }
                }
            };
            projection.registerCallback(projectionCallback, worker);

            Rect bounds = currentBounds();
            if (bounds == null) {
                throw new IllegalStateException("Missing display bounds");
            }
            displayWidth = bounds.width();
            displayHeight = bounds.height();
            density = getResources().getConfiguration().densityDpi;
            display = projection.createVirtualDisplay("Screen analysis", displayWidth, displayHeight,
                    density, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, worker);
            if (display == null) {
                throw new IllegalStateException("Missing virtual display");
            }
            if (ending || destroyed) {
                releaseProjection();
                return;
            }
            sessionActive = true;
            refreshIdleTimer();
            MAIN.post(() -> {
                if (!destroyed && !ending && sessionActive) {
                    activeInstance = this;
                    lastError = null;
                    notifyStateChanged();
                }
            });
        } catch (RuntimeException exception) {
            endProjection("未能启用屏幕分析，请重新完成系统授权。");
        }
    }

    private void endProjection(String error) {
        ending = true;
        sessionActive = false;
        releaseProjection();
        MAIN.post(() -> {
            if (destroyed) {
                return;
            }
            publishInactive(error);
            // 用无参 stopSelf：重复 START 会刷新 startId，带 startId 会停不掉。
            stopSelf();
        });
    }

    private void refreshIdleTimer() {
        Handler handler = worker;
        if (handler == null) return;
        if (Looper.myLooper() != handler.getLooper()) {
            handler.post(this::refreshIdleTimer);
            return;
        }
        idleTimer.update(sessionActive && !destroyed && !ending);
    }

    private boolean projectionBusy() {
        synchronized (audioLock) {
            return pending != null || audioCapturing || subtitleSession != null || analysisHolds > 0;
        }
    }

    private void expireProjectionIfIdle() {
        synchronized (audioLock) {
            if (destroyed || ending || !sessionActive || projectionBusy()) return;
            idleExpired = true;
            ending = true;
            sessionActive = false;
        }
        endProjection(null);
    }

    private void publishInactive(String error) {
        if (activeInstance == this) {
            activeInstance = null;
            sessionActive = false;
            lastError = error;
            lastReleaseWasIdle = idleExpired;
            notifyStateChanged();
        } else if (activeInstance == null && error != null) {
            lastError = error;
            notifyStateChanged();
        }
    }

    private static void notifyStateChanged() {
        for (Runnable listener : STATE_LISTENERS) {
            listener.run();
        }
    }

    private void resizeProjection(int width, int height) {
        if (destroyed || display == null || width <= 0 || height <= 0) {
            return;
        }
        int nextDensity = getResources().getConfiguration().densityDpi;
        if (width == displayWidth && height == displayHeight && nextDensity == density) {
            return;
        }
        // 尺寸变化后旧 reader 的缓冲区已不匹配，等待中的请求必须明确失败，不能静默丢掉。
        failPending("屏幕尺寸发生变化，请重新发起分析。");
        closeReader();
        try {
            display.resize(width, height, nextDensity);
        } catch (RuntimeException exception) {
            return;
        }
        displayWidth = width;
        displayHeight = height;
        density = nextDensity;
    }

    private void requestFrame(CaptureCallback callback) {
        if (destroyed || !sessionActive || display == null) {
            postError(callback, NOT_ACTIVE);
            return;
        }
        String busy = audioBusyMessage();
        if (busy != null) {
            postError(callback, busy);
            return;
        }
        if (pending != null) {
            postError(callback, "正在读取屏幕，请稍后再试。");
            return;
        }
        pending = callback;
        refreshIdleTimer();
        try {
            attachReader();
        } catch (RuntimeException exception) {
            failPending("无法读取当前屏幕。");
            return;
        }
        if (!worker.postDelayed(captureTimeout, CAPTURE_TIMEOUT_MS)) {
            failPending("无法读取当前屏幕。");
        }
    }

    private void attachReader() {
        closeReader();
        reader = ImageReader.newInstance(displayWidth, displayHeight, PixelFormat.RGBA_8888, 2);
        reader.setOnImageAvailableListener(this::onFrameAvailable, worker);
        display.setSurface(reader.getSurface());
    }

    private void onFrameAvailable(ImageReader source) {
        if (source != reader || pending == null) {
            return;
        }

        byte[] jpeg;
        try (Image frame = source.acquireLatestImage()) {
            if (frame == null) {
                return;
            }
            jpeg = toJpeg(frame);
        } catch (RuntimeException exception) {
            failPending("读取的屏幕画面无法处理。");
            return;
        }
        if (jpeg == null) {
            failPending(OBSCURED_FRAME);
            return;
        }
        CaptureCallback callback = takePending();
        if (callback == null) {
            return;
        }
        MAIN.post(() -> {
            if (activeInstance == this && sessionActive && !destroyed) {
                callback.onCaptured(jpeg);
            } else {
                callback.onError(NOT_ACTIVE);
            }
        });
    }

    private static byte[] toJpeg(Image frame) {
        Image.Plane plane = frame.getPlanes()[0];
        int width = frame.getWidth();
        int height = frame.getHeight();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        if (pixelStride < Integer.BYTES) {
            throw new IllegalArgumentException("Invalid RGBA pixel stride");
        }
        ByteBuffer pixels = plane.getBuffer().order(ByteOrder.BIG_ENDIAN);
        int origin = pixels.position();
        float scale = Math.min(1f, MAX_IMAGE_EDGE / (float) Math.max(width, height));
        int outputWidth = Math.max(1, Math.round(width * scale));
        int outputHeight = Math.max(1, Math.round(height * scale));
        int[] colors = new int[outputWidth * outputHeight];
        for (int y = 0; y < outputHeight; y++) {
            int row = origin + y * height / outputHeight * rowStride;
            for (int x = 0; x < outputWidth; x++) {
                int rgba = pixels.getInt(row + x * width / outputWidth * pixelStride);
                colors[y * outputWidth + x] = 0xff000000 | (rgba >>> 8);
            }
        }
        if (CaptureFrameVisibility.mostlyBlack(colors)) {
            return null;
        }
        Bitmap bitmap = Bitmap.createBitmap(colors, outputWidth, outputHeight, Bitmap.Config.ARGB_8888);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                throw new IllegalStateException("JPEG encoding failed");
            }
            return output.toByteArray();
        } finally {
            bitmap.recycle();
        }
    }

    private CaptureCallback takePending() {
        CaptureCallback callback = pending;
        pending = null;
        worker.removeCallbacks(captureTimeout);
        closeReader();
        if (callback != null) refreshIdleTimer();
        return callback;
    }

    private void failPending(String message) {
        CaptureCallback callback = takePending();
        if (callback != null) {
            postError(callback, message);
        }
    }

    private static void postError(CaptureCallback callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }

    private void closeReader() {
        ImageReader current = reader;
        reader = null;
        if (current == null) {
            return;
        }
        try {
            current.setOnImageAvailableListener(null, null);
        } catch (RuntimeException ignored) {
            // Listener removal is best effort.
        }
        if (display != null) {
            try {
                display.setSurface(null);
            } catch (RuntimeException ignored) {
                // Projection might already have ended.
            }
        }
        try {
            current.close();
        } catch (RuntimeException ignored) {
            // Closing an already released reader is harmless.
        }
    }

    private void releaseProjection() {
        if (idleTimer != null) idleTimer.update(false);
        abortAudioCapture();
        // 授权被撤销时字幕流必须自己结束；Service 销毁属于调用方主动收尾，不再回调。
        abortSubtitleCapture(destroyed ? null : AUDIO_STOPPED);
        failPending(NOT_ACTIVE);
        closeReader();
        VirtualDisplay endingDisplay = display;
        display = null;
        if (endingDisplay != null) {
            try {
                endingDisplay.release();
            } catch (RuntimeException ignored) {
                // Display might already have been released with the projection.
            }
        }
        MediaProjection endingProjection = projection;
        MediaProjection.Callback callback = projectionCallback;
        boolean alreadyStopped = projectionStopped;
        projection = null;
        projectionCallback = null;
        projectionStopped = false;
        if (endingProjection != null) {
            if (callback != null) {
                try {
                    endingProjection.unregisterCallback(callback);
                } catch (RuntimeException ignored) {
                    // Projection might already be gone.
                }
            }
            if (!alreadyStopped) {
                try {
                    endingProjection.stop();
                } catch (RuntimeException ignored) {
                    // The system may have stopped it first.
                }
            }
        }
    }

    private Rect currentBounds() {
        WindowManager manager = getSystemService(WindowManager.class);
        return manager == null ? null : manager.getMaximumWindowMetrics().getBounds();
    }

    private void beginAudioCapture(int seconds, AudioCallback callback) {
        if (destroyed || !sessionActive || projection == null) {
            postAudioError(callback, AUDIO_NO_PROJECTION);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            postAudioError(callback, AUDIO_NO_PERMISSION);
            return;
        }
        final MediaProjection source = projection;
        final int duration = Math.max(AUDIO_MIN_SECONDS, Math.min(AUDIO_MAX_SECONDS, seconds));
        if (pending != null) {
            postAudioError(callback, SCREEN_BUSY);
            return;
        }
        String busy = null;
        synchronized (audioLock) {
            if (audioCapturing) {
                busy = AUDIO_BUSY;
            } else if (subtitleSession != null) {
                // 会话还在收尾时可能仍占着 AudioRecord，宁可让调用方稍后重试。
                busy = subtitleStopped ? AUDIO_BUSY : SUBTITLE_RUNNING;
            } else {
                audioCapturing = true;
                audioCallback = callback;
                audioStopRequested = false;
                audioAbortMessage = null;
            }
        }
        if (busy != null) {
            postAudioError(callback, busy);
            return;
        }
        refreshIdleTimer();
        // 一次录制最长 20 秒，占住截帧 worker 会让截屏请求排队超时，所以另起线程。
        Thread thread = new Thread(() -> recordAudio(source, duration), "ScreenAudioCapture");
        try {
            thread.start();
        } catch (RuntimeException exception) {
            Log.w(TAG, "Cannot start audio capture thread", exception);
            finishAudioCapture(null, AUDIO_FAILED);
        }
    }

    private void recordAudio(MediaProjection source, int seconds) {
        AudioRecord record = null;
        ByteArrayOutputStream pcm = null;
        byte[] wav = null;
        String error = null;
        int total = 0;
        long limit = 0;
        Runnable deadline = null;
        final int targetBytes = AUDIO_BYTE_RATE * seconds;
        try {
            int bufferSize = playbackBufferSize();
            record = createPlaybackRecorder(source, bufferSize);
            synchronized (audioLock) {
                if (audioStopRequested) {
                    error = currentAudioAbortMessage();
                    return;
                }
                audioRecord = record;
            }
            if (audioStopRequested) {
                error = currentAudioAbortMessage();
            } else {
                record.startRecording();
                if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                    throw new IllegalStateException("AudioRecord did not start");
                }
                final AudioRecord started = record;
                long window = seconds * 1000L + AUDIO_READ_GRACE_MS;
                limit = SystemClock.elapsedRealtime() + window;
                // 没有匹配播放时部分设备会一直卡在 read()，看门狗负责唤醒并保证调用方有结果。
                deadline = () -> stopAudioRecord(started);
                MAIN.postDelayed(deadline, window);
                pcm = new ByteArrayOutputStream(targetBytes);
                byte[] chunk = new byte[bufferSize];
                while (!audioStopRequested && total < targetBytes && SystemClock.elapsedRealtime() <= limit) {
                    int read = record.read(chunk, 0, chunk.length);
                    if (read > 0) {
                        int take = Math.min(read, targetBytes - total);
                        pcm.write(chunk, 0, take);
                        total += take;
                    } else if (audioStopRequested || SystemClock.elapsedRealtime() >= limit) {
                        // stop() may interrupt read() with an error code. Keep the samples already read.
                        break;
                    } else if (read < 0) {
                        throw new IllegalStateException("AudioRecord read failed with " + read);
                    } else {
                        // 无播放时阻塞读可能反复立即返回 0，让出一点时间避免空转。
                        SystemClock.sleep(5);
                    }
                }
                if (audioStopRequested) {
                    error = currentAudioAbortMessage();
                } else if (total == 0) {
                    error = AUDIO_NO_SOUND;
                } else {
                    byte[] samples = pcm.toByteArray();
                    if (hasAudio(samples)) {
                        wav = toWav(samples);
                    } else {
                        error = AUDIO_NO_SOUND;
                    }
                }
            }
        } catch (SecurityException exception) {
            Log.w(TAG, "Audio capture permission lost", exception);
            error = AUDIO_NO_PERMISSION;
        } catch (RuntimeException exception) {
            if (audioStopRequested) {
                error = currentAudioAbortMessage();
            } else if (total == 0 && limit > 0 && SystemClock.elapsedRealtime() >= limit) {
                error = AUDIO_NO_SOUND;
            } else {
                Log.w(TAG, "Audio capture failed", exception);
                error = AUDIO_FAILED;
            }
        } finally {
            if (deadline != null) {
                MAIN.removeCallbacks(deadline);
            }
            releaseAudioRecord(record);
            finishAudioCapture(wav, error);
        }
    }

    private static int playbackBufferSize() {
        int minimum = AudioRecord.getMinBufferSize(AUDIO_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) {
            throw new IllegalStateException("Invalid audio buffer size " + minimum);
        }
        return minimum * AUDIO_BUFFER_FACTOR;
    }

    private static AudioRecord createPlaybackRecorder(MediaProjection source, int bufferSize) {
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(AUDIO_SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build();
        AudioPlaybackCaptureConfiguration playback = new AudioPlaybackCaptureConfiguration.Builder(source)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build();
        AudioRecord record = new AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .setAudioPlaybackCaptureConfig(playback)
                .build();
        if (record.getState() != AudioRecord.STATE_INITIALIZED) {
            releaseAudioRecord(record);
            throw new IllegalStateException("AudioRecord is not initialized");
        }
        return record;
    }

    private static void stopAudioRecord(AudioRecord record) {
        try {
            record.stop();
        } catch (RuntimeException ignored) {
            // 录制线程可能已经自行结束，这里只需要把阻塞中的 read() 唤醒。
        }
    }

    private static void releaseAudioRecord(AudioRecord record) {
        if (record == null) {
            return;
        }
        stopAudioRecord(record);
        try {
            record.release();
        } catch (RuntimeException exception) {
            Log.w(TAG, "Cannot release AudioRecord", exception);
        }
    }

    private void abortAudioCapture() {
        AudioRecord record;
        synchronized (audioLock) {
            if (!audioCapturing) {
                return;
            }
            audioStopRequested = true;
            audioAbortMessage = AUDIO_STOPPED;
            record = audioRecord;
        }
        if (record != null) {
            stopAudioRecord(record);
        }
    }

    private String currentAudioAbortMessage() {
        String message = audioAbortMessage;
        return message == null ? AUDIO_STOPPED : message;
    }

    private void finishAudioCapture(byte[] wav, String error) {
        AudioCallback callback;
        synchronized (audioLock) {
            if (audioStopRequested) {
                error = currentAudioAbortMessage();
            }
            audioCapturing = false;
            audioRecord = null;
            audioStopRequested = false;
            audioAbortMessage = null;
            callback = audioCallback;
            audioCallback = null;
        }
        refreshIdleTimer();
        if (callback == null) {
            return;
        }
        if (error != null) {
            postAudioError(callback, error);
        } else {
            MAIN.post(() -> {
                if (activeInstance == this && sessionActive && !destroyed) {
                    callback.onCaptured(wav);
                } else {
                    callback.onError(AUDIO_STOPPED);
                }
            });
        }
    }

    private static void postAudioError(AudioCallback callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }

    private static void postSubtitleError(SubtitleCallback callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }

    private String audioBusyMessage() {
        synchronized (audioLock) {
            if (subtitleSession != null && !subtitleStopped) {
                return SUBTITLE_RUNNING;
            }
            if (audioCapturing) {
                return AUDIO_BUSY;
            }
            return null;
        }
    }

    private Object claimSubtitles(SubtitleCallback callback) {
        Object token = new Object();
        synchronized (audioLock) {
            if (destroyed || ending || !sessionActive || subtitleSession != null || audioCapturing) {
                return null;
            }
            subtitleSession = token;
            subtitleCallback = callback;
            subtitleStopped = false;
            subtitleRecord = null;
        }
        refreshIdleTimer();
        return token;
    }

    private void abandonSubtitles(Object token) {
        synchronized (audioLock) {
            if (subtitleSession != token) {
                return;
            }
            subtitleSession = null;
            subtitleCallback = null;
            subtitleStopped = false;
            subtitleRecord = null;
        }
        refreshIdleTimer();
    }

    private AudioRecord endSubtitles() {
        synchronized (audioLock) {
            if (subtitleSession == null || subtitleStopped) {
                return null;
            }
            // 先作废会话：主线程上已排队的旧分段回调会自行丢弃，谁也不该在停止后再响。
            subtitleStopped = true;
            subtitleCallback = null;
            return subtitleRecord;
        }
    }

    private void startSubtitleRecording(Object token, int chunkSeconds) {
        if (subtitleStopped) {
            abandonSubtitles(token);
            return;
        }
        if (destroyed) {
            abandonSubtitles(token);
            return;
        }
        if (!sessionActive || projection == null) {
            finishSubtitleSession(token, AUDIO_NO_PROJECTION);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            finishSubtitleSession(token, AUDIO_NO_PERMISSION);
            return;
        }
        if (pending != null) {
            finishSubtitleSession(token, SCREEN_BUSY);
            return;
        }
        final MediaProjection source = projection;
        final int seconds = Math.max(SUBTITLE_MIN_SECONDS, Math.min(SUBTITLE_MAX_SECONDS, chunkSeconds));
        // 持续录制不能占用截帧的 worker，否则截屏请求会被一段段音频一直顶在后面。
        Thread thread = new Thread(() -> recordSubtitles(token, source, seconds), "ScreenSubtitleCapture");
        try {
            thread.start();
        } catch (RuntimeException exception) {
            Log.w(TAG, "Cannot start subtitle capture thread", exception);
            finishSubtitleSession(token, AUDIO_FAILED);
        }
    }

    private void recordSubtitles(Object token, MediaProjection source, int seconds) {
        AudioRecord record = null;
        String error = null;
        final int chunkBytes = AUDIO_BYTE_RATE * seconds;
        try {
            int bufferSize = playbackBufferSize();
            record = createPlaybackRecorder(source, bufferSize);
            synchronized (audioLock) {
                if (subtitleSession != token || subtitleStopped) {
                    return;
                }
                // 先登记再开录：stopSubtitles 只有拿到引用才能 stop() 唤醒阻塞中的 read()。
                subtitleRecord = record;
            }
            if (!subtitleStopped) {
                record.startRecording();
                if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                    throw new IllegalStateException("AudioRecord did not start");
                }
                byte[] pcm = new byte[chunkBytes];
                int offset = 0;
                while (!subtitleStopped && subtitleSession == token) {
                    int read = record.read(pcm, offset, Math.min(bufferSize, chunkBytes - offset));
                    if (read > 0) {
                        offset += read;
                        if (offset == chunkBytes) {
                            deliverSubtitleChunk(token, pcm);
                            offset = 0;
                        }
                    } else if (read < 0) {
                        throw new IllegalStateException("AudioRecord read failed with " + read);
                    } else {
                        // 无播放时阻塞读可能反复立即返回 0，让出一点时间避免空转。
                        SystemClock.sleep(5);
                    }
                }
            }
        } catch (SecurityException exception) {
            Log.w(TAG, "Subtitle audio permission lost", exception);
            error = subtitleStopped ? null : AUDIO_NO_PERMISSION;
        } catch (RuntimeException exception) {
            if (subtitleStopped || subtitleSession != token) {
                // 停止或撤销已经决定了结果，收尾时的异常不能再顶替它去回调。
                error = null;
            } else {
                Log.w(TAG, "Subtitle audio capture failed", exception);
                error = AUDIO_FAILED;
            }
        } finally {
            synchronized (audioLock) {
                if (subtitleRecord == record) {
                    subtitleRecord = null;
                }
            }
            releaseAudioRecord(record);
            finishSubtitleSession(token, error);
        }
    }

    private void deliverSubtitleChunk(Object token, byte[] pcm) {
        SubtitleCallback callback;
        synchronized (audioLock) {
            if (subtitleSession != token || subtitleStopped) {
                return;
            }
            callback = subtitleCallback;
        }
        if (callback == null || !hasAudio(pcm)) {
            return;
        }
        byte[] wav = toWav(pcm);
        // 封包在主线程之外完成；投递到主线程后再核对会话，停止之后不再有任何分段。
        MAIN.post(() -> {
            if (!destroyed && sessionActive && subtitleSession == token && !subtitleStopped) {
                callback.onChunk(wav);
            }
        });
    }

    private void finishSubtitleSession(Object token, String error) {
        SubtitleCallback callback = null;
        synchronized (audioLock) {
            if (subtitleSession != token) {
                return;
            }
            subtitleSession = null;
            subtitleRecord = null;
            subtitleStopped = false;
            if (error != null) {
                callback = subtitleCallback;
            }
            subtitleCallback = null;
        }
        refreshIdleTimer();
        if (callback != null && !destroyed) {
            postSubtitleError(callback, error);
        }
    }

    private void abortSubtitleCapture(String message) {
        SubtitleCallback callback = null;
        AudioRecord record;
        synchronized (audioLock) {
            if (subtitleSession == null || subtitleStopped) {
                return;
            }
            subtitleStopped = true;
            record = subtitleRecord;
            if (message != null) {
                callback = subtitleCallback;
            }
            subtitleCallback = null;
        }
        if (record != null) {
            stopAudioRecord(record);
        }
        if (callback != null) {
            // 授权撤销不是调用方要求的停止，字幕界面需要知道这条流已经结束。
            postSubtitleError(callback, message);
        }
    }

    private static boolean hasAudio(byte[] pcm) {
        for (byte sample : pcm) {
            if (sample != 0) {
                return true;
            }
        }
        return false;
    }

    private static byte[] toWav(byte[] pcm) {
        int dataSize = pcm.length;
        ByteBuffer wav = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        wav.putInt(36 + dataSize);
        wav.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        wav.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        wav.putInt(16);
        wav.putShort((short) 1);
        wav.putShort((short) AUDIO_CHANNELS);
        wav.putInt(AUDIO_SAMPLE_RATE);
        wav.putInt(AUDIO_BYTE_RATE);
        wav.putShort((short) AUDIO_BLOCK_ALIGN);
        wav.putShort((short) AUDIO_BITS_PER_SAMPLE);
        wav.put("data".getBytes(StandardCharsets.US_ASCII));
        wav.putInt(dataSize);
        wav.put(pcm);
        return wav.array();
    }

    private Notification buildNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL_ID, "屏幕分析",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, ProbeActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, ScreenCaptureService.class)
                .setAction(STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle(getApplicationInfo().loadLabel(getPackageManager()))
                .setContentText("可点按识图、听音，或开启实时字幕。")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "停止授权", stop).build())
                .build();
    }
}
