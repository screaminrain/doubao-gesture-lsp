package work.doubao.gesture.runtime;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Added to the recovered settings screen by the patched SwipeSettingsUI.
 * Exports/imports only key gesture, symbol, label and command preferences.
 */
public final class SettingsAugment {
    private static final String PREFS = "swipe_preferences";
    private static final String MOVE_SPEED = "move_speed";
    private static final String DEFAULT_MOVE_SPEED = "fine";
    private static final String FORMAT = "doubao-swipe-backup";
    private static final int VERSION = 1;
    private static final int REQ_EXPORT = 0x4745;
    private static final int REQ_IMPORT = 0x4746;
    private static final int REQ_NONE = -1;
    private static final int MAX_BACKUP_BYTES = 2 * 1024 * 1024;

    private static volatile WeakReference<Activity> pendingActivity;
    private static volatile int pendingRequest = REQ_NONE;
    private static final java.util.concurrent.atomic.AtomicBoolean backupBusy =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private SettingsAugment() {
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Only the settings screen inside the IME can close the keyboard process. */
    public static void addSettingsFooter(LinearLayout parent, Activity activity) {
        UpdateChecker.addSection(parent, activity);
        SettingsStyle ui = new SettingsStyle(activity);
        LinearLayout exitHolder = ui.stack();
        exitHolder.setGravity(Gravity.CENTER_HORIZONTAL);
        buildExitButton(exitHolder, activity);
        parent.addView(exitHolder, new SettingsStyle(activity).block(6));
    }

    private static void buildExitButton(LinearLayout exit, Activity activity) {
        SettingsStyle ui = new SettingsStyle(activity);
        exit.setGravity(Gravity.CENTER_HORIZONTAL);
        Button stop = ui.button("结束豆包输入法", false);
        stop.setTextColor(ui.danger);
        stop.setBackground(ui.touch(ui.dark ? 0xff412933 : 0xffffebec, 24));
        stop.setCompoundDrawables(new SettingsIcon(SettingsIcon.Shape.POWER, ui.danger, ui.dp(18)),
                null, null, null);
        stop.setCompoundDrawablePadding(ui.dp(7));
        stop.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(8));
        stop.setFilterTouchesWhenObscured(true);
        stop.setContentDescription("结束豆包输入法和手势模块");
        stop.setOnClickListener(v -> {
            if (pendingRequest != REQ_NONE || backupBusy.get()) {
                toast(activity, "请等备份或恢复完成后再结束输入法");
                return;
            }
            SettingsExit.request(activity, stop, PREFS);
        });
        exit.addView(stop, new LinearLayout.LayoutParams(-2, -2));
        TextView note = ui.text("同时结束手势模块，保留已保存的配置", 12, ui.muted, false);
        note.setGravity(Gravity.CENTER);
        exit.addView(note, ui.block(8));
    }

    public static LinearLayout testInput(Activity activity) {
        SettingsStyle ui = new SettingsStyle(activity);
        LinearLayout row = ui.row();
        row.setBackground(ui.round(ui.surface, 18));
        row.setPadding(ui.dp(16), ui.dp(3), ui.dp(4), ui.dp(3));
        row.addView(SettingsIcon.view(ui, SettingsIcon.Shape.KEYBOARD, ui.accent, 23), ui.square(24));
        EditText input = new EditText(activity);
        input.setHint("点这里试打，测试滑动手势");
        input.setContentDescription("测试输入框");
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setSingleLine(true);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setBackground(null);
        input.setTextColor(ui.ink);
        input.setHintTextColor(ui.muted);
        input.setMinimumHeight(ui.dp(48));
        input.setPadding(ui.dp(12), ui.dp(6), 0, ui.dp(6));
        row.addView(input, ui.flex());
        View clear = SettingsIcon.view(ui, SettingsIcon.Shape.CLOSE, ui.muted, 19);
        clear.setBackground(ui.touch(Color.TRANSPARENT, 22));
        clear.setContentDescription("清空测试内容");
        clear.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> input.getText().clear());
        row.addView(clear, ui.square(46));
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
        });
        return row;
    }

    public static void addBackupControls(LinearLayout card, Activity activity) {
        SettingsStyle ui = new SettingsStyle(activity);
        card.addView(ui.text("备份按键动作、滑选阈值和速度、自定义指令、标签和上滑符号。", 14, ui.secondary, false), ui.block(6));
        card.addView(ui.text("恢复会替换现有手势配置。", 13, ui.danger, false), ui.block(6));
        LinearLayout buttons = ui.row();
        Button export = ui.button("备份配置", true);
        export.setOnClickListener(v -> startExport(activity));
        buttons.addView(export, ui.flex());
        Button restore = ui.button("恢复配置", false);
        restore.setOnClickListener(v -> startImport(activity));
        LinearLayout.LayoutParams restoreLp = ui.flex();
        restoreLp.leftMargin = ui.dp(10);
        buttons.addView(restore, restoreLp);
        card.addView(buttons, ui.block(16));
    }

    private static void startExport(Activity activity) {
        try {
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "doubao-swipe-backup-" + stamp + ".json");
            pendingActivity = new WeakReference<>(activity);
            pendingRequest = REQ_EXPORT;
            activity.startActivityForResult(intent, REQ_EXPORT);
        } catch (Throwable error) {
            pendingActivity = null;
            pendingRequest = REQ_NONE;
            toast(activity, "无法打开备份文件选择器：" + error.getClass().getSimpleName());
        }
    }

    private static void startImport(Activity activity) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES,
                    new String[]{"application/json", "text/plain", "application/octet-stream"});
            pendingActivity = new WeakReference<>(activity);
            pendingRequest = REQ_IMPORT;
            activity.startActivityForResult(intent, REQ_IMPORT);
        } catch (Throwable error) {
            pendingActivity = null;
            pendingRequest = REQ_NONE;
            toast(activity, "无法打开文件选择器：" + error.getClass().getSimpleName());
        }
    }

    /** Hooked from Activity.onActivityResult in the main target process. */
    public static boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data) {
        if (activity == null || pendingRequest == REQ_NONE || requestCode != pendingRequest) {
            return false;
        }
        int mode = requestCode;
        pendingActivity = null;
        pendingRequest = REQ_NONE;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return true;
        }
        Uri uri = data.getData();
        if (mode == REQ_EXPORT) {
            exportTo(activity, uri);
        } else if (mode == REQ_IMPORT) {
            importFrom(activity, uri);
        }
        return true;
    }

    static JSONObject exportValues(SharedPreferences prefs) throws JSONException {
        JSONObject values = new JSONObject();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (!isSwipeKey(entry.getKey()) || !(entry.getValue() instanceof String)) continue;
            values.put(entry.getKey(), (String) entry.getValue());
        }
        if (values.length() == 0) throw new IllegalArgumentException("没有可备份的手势配置");
        // The default is normally absent in preferences. Its presence in a backup is explicit.
        if (!validMoveSpeed(values.opt(MOVE_SPEED))) values.put(MOVE_SPEED, DEFAULT_MOVE_SPEED);
        return values;
    }

    private static void exportTo(final Activity activity, final Uri uri) {
        if (activity == null || uri == null) return;
        if (!backupBusy.compareAndSet(false, true)) {
            toast(activity, "正在处理上一次备份，请稍候");
            return;
        }
        final Context appContext = activity.getApplicationContext();
        new Thread(() -> {
            String message;
            try {
                // SAF document I/O, JSON building and preference reads run off
                // the main thread; only the toast is posted back.
                JSONObject values = exportValues(appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE));
                JSONObject root = new JSONObject();
                root.put("includesMoveThresholds", true);
                root.put("format", FORMAT);
                root.put("version", VERSION);
                root.put("exportedAt", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(new Date()));
                root.put("values", values);
                byte[] bytes = root.toString(2).getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = appContext.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IllegalStateException("无法写入所选文件");
                    out.write(bytes);
                    out.flush();
                }
                message = "已备份 " + values.length() + " 项下滑/上滑配置";
            } catch (Throwable error) {
                Bridge.logError("export swipe backup", error);
                message = "备份失败：" + error.getMessage();
            } finally {
                backupBusy.set(false);
            }
            final String text = message;
            new Handler(Looper.getMainLooper()).post(() -> toast(appContext, text));
        }, "doubao-backup-export").start();
    }

    private static void importFrom(final Activity activity, final Uri uri) {
        if (activity == null || uri == null) return;
        if (!backupBusy.compareAndSet(false, true)) {
            toast(activity, "正在处理上一次备份，请稍候");
            return;
        }
        final Context appContext = activity.getApplicationContext();
        final WeakReference<Activity> activityRef = new WeakReference<>(activity);
        new Thread(() -> {
            String message;
            boolean restored = false;
            try {
                byte[] bytes;
                try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IllegalStateException("无法读取所选文件");
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = in.read(chunk)) > 0) {
                        if (buffer.size() + n > MAX_BACKUP_BYTES) {
                            throw new IllegalStateException("备份文件过大");
                        }
                        buffer.write(chunk, 0, n);
                    }
                    bytes = buffer.toByteArray();
                }
                JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
                if (!FORMAT.equals(root.optString("format"))) {
                    throw new IllegalArgumentException("不是豆包下滑手势的备份文件");
                }
                if (root.optInt("version", 0) != VERSION) {
                    throw new IllegalArgumentException("不支持的备份版本");
                }
                JSONObject values = root.optJSONObject("values");
                if (values == null) throw new IllegalArgumentException("备份内容为空");

                SharedPreferences prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                int applied = restoreValues(prefs, values, root.optBoolean("includesMoveThresholds", false));
                RuntimeBootstrap.reloadSwipeConfig();
                message = "已恢复 " + applied + " 项配置";
                restored = true;
            } catch (Throwable error) {
                Bridge.logError("import swipe backup", error);
                message = "恢复失败：" + error.getMessage();
            } finally {
                backupBusy.set(false);
            }
            final String text = message;
            final boolean rebuild = restored;
            new Handler(Looper.getMainLooper()).post(() -> {
                toast(appContext, text);
                if (rebuild) {
                    try {
                        Activity current = activityRef.get();
                        if (current != null && !current.isFinishing() && !current.isDestroyed()) {
                            current.recreate();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        }, "doubao-backup-import").start();
    }

    static int restoreValues(SharedPreferences prefs, JSONObject values, boolean includesMoveThresholds) {
        // Validate the complete replacement before staging any changes.
        Map<String, String> next = new java.util.HashMap<>();
        java.util.Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = values.opt(key);
            if (!isSwipeKey(key) || !(value instanceof String) || ((String) value).isEmpty()
                    || "none".equals(value)) {
                throw new IllegalArgumentException("备份包含无法识别的配置");
            }
            if (MOVE_SPEED.equals(key) && !validMoveSpeed(value)) {
                throw new IllegalArgumentException("滑选速度无效");
            }
            if (moveThreshold(key) || "swipe_down_threshold".equals(key)) {
                try {
                    if (!Float.isFinite(Float.parseFloat((String) value))) throw new NumberFormatException();
                } catch (NumberFormatException invalid) {
                    throw new IllegalArgumentException("滑动阈值无效");
                }
            }
            next.put(key, (String) value);
        }
        if (next.isEmpty()) throw new IllegalArgumentException("备份中没有手势配置");
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            // Older backups can include thresholds without speed. Only an explicit value replaces it.
            if (MOVE_SPEED.equals(key)) continue;
            if (isSwipeKey(key) && (includesMoveThresholds || !moveThreshold(key))) editor.remove(key);
        }
        for (Map.Entry<String, String> entry : next.entrySet()) {
            editor.putString(entry.getKey(), entry.getValue());
        }
        if (!editor.commit()) throw new IllegalStateException("写入配置失败");
        return next.size();
    }

    private static boolean validMoveSpeed(Object speed) {
        return DEFAULT_MOVE_SPEED.equals(speed) || "normal".equals(speed)
                || "fast".equals(speed) || "adaptive".equals(speed);
    }

    private static boolean moveThreshold(String key) {
        return "move_threshold_lr".equals(key) || "move_threshold_ud".equals(key);
    }

    private static final java.util.regex.Pattern GLOBAL_SWIPE_KEY = java.util.regex.Pattern.compile(
            "swipe_(label|symbol)_(offset_[xy]|size|color_(light|dark))");
    private static final java.util.regex.Pattern NUMBERED_SWIPE_KEY = java.util.regex.Pattern.compile(
            "(label|swipe_custom_command|swipe_open_app_(pkg|act|mode)|swipe_symbol(_display)?|swipe_(label|symbol)_(offset_[xy]|size|color_(light|dark)))_[0-9]{2}");

    static boolean isSwipeKey(String key) {
        if (key == null || key.isEmpty()) return false;
        if (MOVE_SPEED.equals(key) || moveThreshold(key) || "swipe_down_threshold".equals(key) || "show_swipe_label".equals(key)
                || "number_symbol_bar_enabled".equals(key)) {
            return true;
        }
        if (GLOBAL_SWIPE_KEY.matcher(key).matches()) return true;
        if (key.indexOf('_') >= 0) {
            if (!NUMBERED_SWIPE_KEY.matcher(key).matches()) return false;
            key = key.substring(key.lastIndexOf('_') + 1);
        }
        try {
            int code = Integer.parseInt(key);
            return (code >= 48 && code <= 57) || (code >= 65 && code <= 90);
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static void toast(Context context, String message) {
        try {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }
}
