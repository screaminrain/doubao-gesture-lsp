package swipe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.RemoteException;

import com.bytedance.android.input.basic.IAppGlobals;

import java.util.HashMap;
import java.util.Map;

import work.doubao.gesture.runtime.Bridge;

public final class SwipeManager {
    private static final Map<String, String> keyCache = new HashMap<>();

    private SwipeManager() {}

    static {
        try {
            loadConfigToMemory();
        } catch (Throwable error) {
            Log.e("SwipeManager", "loadConfigToMemory 失败（非主进程？）: " + error);
        }
        // Wallpaper changes can update the system palette used by swipe labels.
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override public void onReceive(Context context, Intent intent) {
                        work.doubao.gesture.runtime.PaletteColors.invalidate();
                        ThemeManager.invalidateSwipeLabels();
                    }
                };
                IntentFilter filter = new IntentFilter(Intent.ACTION_WALLPAPER_CHANGED);
                appContext().registerReceiver(receiver, filter,
                        Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_NOT_EXPORTED : 0);
            } catch (Throwable ignored) {
                // The host application context may be unavailable in a secondary process.
            }
        }
    }

    private static Context appContext() {
        return IAppGlobals.a.getContext();
    }

    public static SharedPreferences getSwipePreferences() {
        return appContext().getSharedPreferences("swipe_preferences", Context.MODE_PRIVATE);
    }

    public static void loadConfigToMemory() {
        SharedPreferences prefs = getSwipePreferences();
        if ("false".equals(prefs.getString("initialized", "false"))) {
            prefs.edit()
                    .putString("52", "copyall")
                    .putString("53", "cutall")
                    .putString("54", "paste")
                    .putString("67", "copyall")
                    .putString("88", "cutall")
                    .putString("86", "paste")
                    .putString("initialized", "true")
                    .commit();
        }
        // Restore the entire snapshot, including removal of keys absent from a backup.
        keyCache.clear();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) {
                keyCache.put(entry.getKey(), (String) value);
            }
        }
        Bridge.replaceConfig(keyCache);
    }

    public static String getConfigValue(String key) {
        String value = keyCache.get(key);
        return value == null || value.isEmpty() ? "none" : resolveMonetColor(value);
    }

    public static String getSwipeConfigRaw(String key) {
        String value = getSwipePreferences().getString(key, "none");
        return value == null || value.isEmpty() ? "none" : value;
    }

    public static void saveSwipeConfig(String key, String value) {
        if (value.isEmpty()) value = "none";
        SharedPreferences.Editor editor = getSwipePreferences().edit();
        if ("none".equals(value)) {
            editor.remove(key);
        } else {
            editor.putString(key, value);
        }
        editor.apply();
        keyCache.put(key, value);
        NativeManager.setConfigCache(key, value);
    }

    public static String resolveMonetColor(String value) {
        if (value == null || !value.startsWith("monet:") || Build.VERSION.SDK_INT < 31) {
            return value;
        }
        try {
            String[] parts = value.split(":");
            if (parts.length < 2) return value;
            int alpha = parts.length >= 3 ? Integer.parseInt(parts[2], 16) & 0xff : 0xff;
            Context context = appContext();
            int id = context.getResources().getIdentifier(parts[1], "color", "android");
            if (id == 0) return value;
            return String.format("#%08X", (context.getColor(id) & 0xffffff) | (alpha << 24));
        } catch (Exception ignored) {
            return value;
        }
    }

    /** Called by RuntimeBootstrap once per recognized down swipe, never on a tap. */
    public static void executeConfirmedSwipe(int code) throws RemoteException {
        if (code == 0 || ThemeManager.isNumberBoard()) return;
        String command = getConfigValue("swipe_custom_command_" + code);
        if (!"none".equals(command)) {
            FunctionManager.executeCustomCommand(command, code);
        } else {
            String action = getConfigValue(String.valueOf(code));
            if (FunctionManager.getActionIndex(action) == 0) return;
            if ("openapp".equals(action)) {
                FunctionManager.OpenApp(code);
            } else {
                FunctionManager.handleAction(action);
                // Committing pinyin here would disrupt the selection being copied.
                if (FunctionManager.isCopyAction(action)) return;
            }
        }
        Bridge.stopInputAndCommitPinyin();
    }
}
