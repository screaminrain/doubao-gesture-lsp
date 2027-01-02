package work.doubao.gesture.runtime;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import java.util.List;

/** The IME and the standalone module each close only their own processes. */
final class SettingsExit {
    private SettingsExit() {}

    static void request(Activity activity, Button button, String preferences) {
        Context app = activity.getApplicationContext();
        if (!ownsPackage(app, HostBridgeService.TARGET_PACKAGE) || !button.isEnabled()
                || activity.isFinishing() || activity.isDestroyed()) return;
        button.setEnabled(false);
        CharSequence label = button.getText();
        button.setText("正在结束…");
        // Do not let the user edit another setting while the service connection is pending.
        View content = activity.findViewById(android.R.id.content);
        int previous = content.getImportantForAccessibility();
        content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        View shield = new View(activity);
        shield.setClickable(true);
        shield.setBackgroundColor(0x18000000);
        activity.addContentView(shield, new android.view.ViewGroup.LayoutParams(-1, -1));
        new Thread(() -> {
            boolean ready = flushPreferences(app, preferences, "settings_ui_preferences");
            boolean moduleAccepted = ready && HostBridgeClient.requestModuleExit(app);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (!ready) {
                    if (shield.getParent() instanceof android.view.ViewGroup) {
                        ((android.view.ViewGroup) shield.getParent()).removeView(shield);
                    }
                    content.setImportantForAccessibility(previous);
                    button.setText(label);
                    button.setEnabled(true);
                    Toast.makeText(app, "配置写入失败，已取消结束操作", Toast.LENGTH_LONG).show();
                    return;
                }
                if (!moduleAccepted) {
                    Toast.makeText(app, "模块服务未响应，仅结束输入法和其中的手势模块", Toast.LENGTH_LONG).show();
                }
                if (!activity.isDestroyed()) activity.finish();
                stopOwnProcesses(app);
            });
        }, "doubao-settings-exit").start();
    }

    private static boolean flushPreferences(Context app, String... names) {
        // A synchronous commit waits for preceding apply() writes to each file,
        // including the remembered 9-key / 26-key layout in settings_ui_preferences.
        for (String name : names) {
            try {
                if (!app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().commit()) {
                    Bridge.log("flush preferences failed: " + name);
                    return false;
                }
            } catch (RuntimeException error) {
                Bridge.logError("flush gesture preferences " + name, error);
                return false;
            }
        }
        return true;
    }

    static void closeModule(Context context) {
        if (ownsPackage(context, HostBridgeService.MODULE_PACKAGE)) stopOwnProcesses(context);
    }

    private static boolean ownsPackage(Context app, String name) {
        return app != null && name.equals(app.getPackageName()) && app.getApplicationInfo().uid == Process.myUid();
    }

    private static void stopOwnProcesses(Context context) {
        String owner = context.getPackageName();
        int self = Process.myPid();
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        // Remove only tasks launched by this package. Leave the user's other tasks intact.
        try {
            if (manager != null) for (ActivityManager.AppTask task : manager.getAppTasks()) {
                ComponentName base = task.getTaskInfo().baseIntent.getComponent();
                if (base != null && owner.equals(base.getPackageName())) task.finishAndRemoveTask();
            }
        } catch (RuntimeException error) {
            Bridge.logError("close settings task", error);
        }
        try {
            List<ActivityManager.RunningAppProcessInfo> processes = manager == null ? null : manager.getRunningAppProcesses();
            if (processes != null) {
                for (ActivityManager.RunningAppProcessInfo process : processes) {
                    if (process.uid != Process.myUid() || process.pid <= 0 || process.pid == self) continue;
                    String name = process.processName;
                    if (name != null && (owner.equals(name) || name.startsWith(owner + ":"))) {
                        Process.killProcess(process.pid);
                    }
                }
            }
        } catch (RuntimeException error) {
            Bridge.logError("close companion processes", error);
        }
        Process.killProcess(self);
    }
}
