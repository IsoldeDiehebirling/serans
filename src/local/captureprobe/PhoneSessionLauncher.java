package local.captureprobe;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;

import java.util.function.Consumer;

import rikka.shizuku.Shizuku;

final class PhoneSessionLauncher {
    static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final int PERMISSION_REQUEST = 417;
    private static final long START_TIMEOUT_MS = 20000;
    private static final String DESCRIPTOR = "local.captureprobe.PhoneSessionService";

    private final Consumer<String> status;
    private final Shizuku.UserServiceArgs serviceArgs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finish("手机端会话启动超时，请重试。");
    private final Shizuku.OnRequestPermissionResultListener permissionListener = this::onPermissionResult;
    private boolean pending;
    private boolean bound;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            if (!pending) {
                return;
            }
            Parcel request = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                request.writeInterfaceToken(DESCRIPTOR);
                if (!service.transact(IBinder.FIRST_CALL_TRANSACTION, request, reply, 0)) {
                    finish("手机端启动服务暂不可用。");
                    return;
                }
                reply.readException();
                reply.readInt();
                status.accept("正在重新开启隐私小窗，应用会自动重开。");
            } catch (RemoteException | RuntimeException error) {
                finish("手机端启动服务连接失败，请重试。");
            } finally {
                reply.recycle();
                request.recycle();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (pending) {
                finish("手机端启动服务已断开，请重试。");
            }
        }
    };

    PhoneSessionLauncher(Activity activity, Consumer<String> status) {
        this.status = status;
        serviceArgs = new Shizuku.UserServiceArgs(new ComponentName(activity, PhoneSessionService.class))
                .processNameSuffix("privacy-session")
                .daemon(true)
                .version(11);
        Shizuku.addRequestPermissionResultListener(permissionListener);
    }

    boolean start() {
        if (pending) {
            return true;
        }
        if (!Shizuku.pingBinder()) {
            return false;
        }
        pending = true;
        main.postDelayed(timeout, START_TIMEOUT_MS);
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bind();
            } else {
                status.accept("请在系统弹窗中允许 Shizuku 为本应用启动隐私会话。");
                Shizuku.requestPermission(PERMISSION_REQUEST);
            }
        } catch (RuntimeException error) {
            finish("无法连接 Shizuku，请打开 Shizuku 查看运行状态。");
        }
        return true;
    }

    private void onPermissionResult(int requestCode, int grantResult) {
        if (!pending || requestCode != PERMISSION_REQUEST) {
            return;
        }
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            bind();
        } else {
            finish("本次未授权手机端启动。");
        }
    }

    private void bind() {
        status.accept("正在连接手机端隐私会话服务…");
        try {
            Shizuku.bindUserService(serviceArgs, connection);
            bound = true;
        } catch (RuntimeException error) {
            finish("手机端启动服务无法连接，请重试。");
        }
    }

    private void finish(String message) {
        pending = false;
        main.removeCallbacks(timeout);
        unbind();
        status.accept(message);
    }

    void destroy() {
        main.removeCallbacks(timeout);
        Shizuku.removeRequestPermissionResultListener(permissionListener);
        pending = false;
        unbind();
    }

    private void unbind() {
        if (bound) {
            bound = false;
            if (Shizuku.pingBinder()) {
                try {
                    Shizuku.unbindUserService(serviceArgs, connection, false);
                } catch (RuntimeException ignored) {
                    // Shizuku may have stopped since the last binder check.
                }
            }
        }
    }
}
