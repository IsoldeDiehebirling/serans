package local.seransate;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import java.util.Arrays;

public final class WirelessPairingUi {
    private static final String CHANNEL = "wireless_debug_pairing";
    private static final String CODE = "wirelessPairingCode";
    private static final String REQUEST = "wirelessPairingRequest";
    private static final int NOTIFICATION = 9421;
    private static WirelessPairingUi current;
    private final Activity activity;
    private final PrivacySessionManager privacy;
    private final NotificationManager notifications;
    private String pending;

    WirelessPairingUi(Activity activity, PrivacySessionManager privacy) {
        this.activity = activity;
        this.privacy = privacy;
        notifications = activity.getSystemService(NotificationManager.class);
    }

    void show() {
        if (!privacy.isSelected(PrivacyBackend.Kind.WIRELESS)) {
            return;
        }
        AlertDialog.Builder guide = new AlertDialog.Builder(activity)
                .setTitle("配对本机无线调试")
                .setMessage("连接 Wi-Fi。在「开发者选项 → 无线调试」打开开关并选「使用配对码配对设备」。保持系统配对窗口打开，从通知栏展开 SERANS-ATE 的通知并输入 6 位数字。\n\n如果找不到开发者选项，在「关于手机」连续点按版本号 7 次。小米通常显示为 MIUI 或 HyperOS 版本。")
                .setNegativeButton("取消", null)
                .setNeutralButton("分屏输入", (dialog, which) -> showManual());
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL);
        if (notifications.areNotificationsEnabled()
                && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE)) {
            guide.setPositiveButton("打开开发者选项", (dialog, which) -> startNotification());
        } else {
            guide.setPositiveButton("开启配对通知", (dialog, which) -> openNotificationSettings(channel));
        }
        guide.show();
    }

    private void openNotificationSettings(NotificationChannel channel) {
        Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        if (notifications.areNotificationsEnabled() && channel != null) {
            settings.setAction(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
            settings.putExtra(Settings.EXTRA_CHANNEL_ID, channel.getId());
        }
        try {
            activity.startActivity(settings.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
        } catch (RuntimeException error) {
            toast("请在系统的应用通知设置中允许 SERANS-ATE 的配对通知。");
        }
    }

    private void startNotification() {
        if (current != null) {
            current.cancel();
        }
        current = this;
        pending = java.util.UUID.randomUUID().toString();
        NotificationChannel channel = new NotificationChannel(CHANNEL, "无线调试配对", NotificationManager.IMPORTANCE_DEFAULT);
        notifications.createNotificationChannel(channel);
        Intent request = new Intent(activity, ReplyReceiver.class).putExtra(REQUEST, pending);
        PendingIntent reply = PendingIntent.getBroadcast(activity, NOTIFICATION, request,
                PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_MUTABLE);
        RemoteInput input = new RemoteInput.Builder(CODE).setLabel("6 位配对码").build();
        Notification prompt = new Notification.Builder(activity, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("SERANS-ATE 本机无线调试")
                .setContentText("保持系统配对窗口打开，在这里输入配对码。")
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setTimeoutAfter(180_000L)
                .addAction(new Notification.Action.Builder(null, "输入配对码", reply)
                        .addRemoteInput(input).build())
                .build();
        notifications.notify(NOTIFICATION, prompt);
        try {
            activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (RuntimeException error) {
            toast("请手动打开「设置 → 开发者选项 → 无线调试」。");
        }
    }

    private void showManual() {
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        field.setHint("6 位配对码");
        field.setSaveEnabled(false);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("输入本机配对码")
                .setMessage("让系统配对窗口在分屏的另一侧保持打开，再输入 6 位数字。")
                .setView(field)
                .setNegativeButton("取消", null)
                .setPositiveButton("配对", (ignored, which) -> {
                    char[] code = readCode(field.getText());
                    field.getText().clear();
                    submit(code);
                })
                .create();
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    private void submit(char[] code) {
        if (code == null) {
            toast("配对码应为 6 位数字。");
            return;
        }
        cancel();
        try {
            privacy.pair(code, failure -> toast(failure == null
                    ? "本机无线调试已配对，可以返回开启严格小窗。"
                    : "配对未完成。请保持系统配对窗口打开，然后重新配对。"));
        } finally {
            Arrays.fill(code, '\0');
        }
    }

    void cancel() {
        pending = null;
        if (current == this) {
            current = null;
            notifications.cancel(NOTIFICATION);
        }
    }

    private void toast(String message) {
        Toast.makeText(activity.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }

    private static char[] readCode(CharSequence text) {
        if (text == null || text.length() != 6) {
            return null;
        }
        char[] code = new char[6];
        for (int i = 0; i < code.length; i++) {
            char digit = text.charAt(i);
            if (digit < '0' || digit > '9') {
                Arrays.fill(code, '\0');
                return null;
            }
            code[i] = digit;
        }
        return code;
    }

    public static final class ReplyReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            WirelessPairingUi owner = current;
            if (owner == null || owner.pending == null || !owner.pending.equals(intent.getStringExtra(REQUEST))) {
                return;
            }
            Bundle reply = RemoteInput.getResultsFromIntent(intent);
            owner.submit(readCode(reply == null ? null : reply.getCharSequence(CODE)));
        }
    }
}
