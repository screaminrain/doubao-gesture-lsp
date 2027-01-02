package swipe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.RemoteException;

import com.bytedance.android.input.basic.IAppGlobals;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import work.doubao.gesture.runtime.Bridge;

public final class SwipeManager {
    /**
     * Immutable snapshot replaced as a whole.  The previous HashMap was
     * cleared and refilled in place, so a reader on another thread could see a
     * half-restored configuration (every missing key momentarily became
     * "none").  Volatile reference publication gives readers a consistent map.
     */
    private static volatile Map<String, String> keyCache = Collections.emptyMap();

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
                        monetCache.clear();
                        work.doubao.gesture.runtime.PaletteColors.invalidate();
                        ThemeManager.invalidateSwipeLabels();
                    }
                };
                IntentFilter filter = new IntentFilter(Intent.ACTION_WALLPAPER_CHANGED);
                // A UI-mode/theme change also changes the resolved Monet colors
                // without sending ACTION_WALLPAPER_CHANGED.
                filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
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

    public static synchronized void loadConfigToMemory() {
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
                    .apply();
        }
        // Restore the entire snapshot, including removal of keys absent from a backup.
        Map<String, String> next = new HashMap<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) {
                next.put(entry.getKey(), (String) value);
            }
        }
        Map<String, String> snapshot = Collections.unmodifiableMap(next);
        keyCache = snapshot;
        Bridge.replaceConfig(snapshot);
    }

    public static String getConfigValue(String key) {
        String value = keyCache.get(key);
        return value == null || value.isEmpty() ? "none" : resolveMonetColor(value);
    }

    public static String getSwipeConfigRaw(String key) {
        String value = getSwipePreferences().getString(key, "none");
        return value == null || value.isEmpty() ? "none" : value;
    }

    public static synchronized void saveSwipeConfig(String key, String value) {
        if (value.isEmpty()) value = "none";
        SharedPreferences.Editor editor = getSwipePreferences().edit();
        if ("none".equals(value)) {
            editor.remove(key);
        } else {
            editor.putString(key, value);
        }
        editor.apply();
        Map<String, String> next = new HashMap<>(keyCache);
        next.put(key, value);
        keyCache = Collections.unmodifiableMap(next);
        NativeManager.setConfigCache(key, value);
    }

    /** Resolved Monet tokens; cleared on wallpaper/theme changes. */
    private static final Map<String, String> monetCache = new java.util.concurrent.ConcurrentHashMap<>();

    public static String resolveMonetColor(String value) {
        if (value == null || !value.startsWith("monet:") || Build.VERSION.SDK_INT < 31) {
            return value;
        }
        String cached = monetCache.get(value);
        if (cached != null) return cached;
        String resolved = value;
        try {
            String[] parts = value.split(":");
            if (parts.length >= 2) {
                int alpha = parts.length >= 3 ? Integer.parseInt(parts[2], 16) & 0xff : 0xff;
                Context context = appContext();
                int id = context.getResources().getIdentifier(parts[1], "color", "android");
                if (id != 0) {
                    resolved = String.format("#%08X", (context.getColor(id) & 0xffffff) | (alpha << 24));
                }
            }
        } catch (Exception ignored) {
        }
        monetCache.put(value, resolved);
        return resolved;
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
