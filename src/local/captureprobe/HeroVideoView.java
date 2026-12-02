package local.captureprobe;

import android.content.Context;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.graphics.SurfaceTexture;
import android.util.Log;
import android.view.TextureView;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 首页/开屏的三维画面：播放 Blender/Chrome 抓帧合成的视频。
 *
 * 支持三段：
 *   hero.mp4     闭合单角站立，循环
 *   expand.mp4   展开（进入子页时播一次）
 *   collapse.mp4 收拢（返回时播一次，结束再切回循环）
 */
public final class HeroVideoView extends TextureView
        implements TextureView.SurfaceTextureListener, MediaPlayer.OnPreparedListener,
        MediaPlayer.OnCompletionListener {

    private MediaPlayer player;
    private SurfaceTexture surface;
    private String pendingAsset;
    private boolean pendingLoop;
    private Runnable pendingEnd;
    private boolean playing;

    public HeroVideoView(Context context) {
        super(context);
        setOpaque(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setSurfaceTextureListener(this);
    }

    public void play(String asset, boolean loop, Runnable onEnd) {
        pendingAsset = asset;
        pendingLoop = loop;
        pendingEnd = onEnd;
        if (surface != null) {
            startPlayer();
        }
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        surface = texture;
        if (pendingAsset != null) {
            startPlayer();
        }
    }

    private void startPlayer() {
        stopPlayer();
        try {
            File clip = new File(getContext().getFilesDir(), pendingAsset);
            InputStream probe = getContext().getAssets().open(pendingAsset);
            long expected = probe.available();
            probe.close();
            if (!clip.exists() || clip.length() != expected) {
                InputStream in = getContext().getAssets().open(pendingAsset);
                try (FileOutputStream out = new FileOutputStream(clip)) {
                    byte[] buffer = new byte[16384];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                    }
                } finally {
                    in.close();
                }
            }
            player = new MediaPlayer();
            player.setDataSource(clip.getAbsolutePath());
            player.setSurface(new android.view.Surface(surface));
            player.setVolume(0f, 0f);
            player.setLooping(pendingLoop);
            player.setOnPreparedListener(this);
            player.setOnCompletionListener(this);
            player.prepareAsync();
            playing = true;
        } catch (Exception error) {
            Log.e("HeroVideo", "play failed " + pendingAsset + ": " + error);
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
                // 已停止
            }
            player.release();
            player = null;
        }
        playing = false;
    }

    @Override
    public void onPrepared(MediaPlayer mp) {
        mp.start();
    }

    @Override
    public void onCompletion(MediaPlayer mp) {
        if (pendingLoop) {
            return;
        }
        Runnable callback = pendingEnd;
        pendingEnd = null;
        if (callback != null) {
            callback.run();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        stopPlayer();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) {
    }

    public void release() {
        stopPlayer();
    }
}
