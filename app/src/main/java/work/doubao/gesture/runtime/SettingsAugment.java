package work.doubao.gesture.runtime;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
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

    private static int statusBarHeight(Context context) {
        try {
            int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (id > 0) return context.getResources().getDimensionPixelSize(id);
        } catch (Throwable ignored) {
        }
        return dp(context, 24);
    }

    /** Called from the patched swipe.SwipeSettingsUI.createSettingsUI(). */
    public static void addBackupSection(LinearLayout parent, Activity activity) {
        try {
            Context context = activity;
            repairScrollContainer(parent, context);
            // The donor screen had a tall disclaimer at the top. After it was
            // removed, the first collapsible row sat underneath the status bar
            // / cutout and its touches were intercepted by the system bar.
            // Move the retained content below the inset with a visual gap.
            parent.setPadding(dp(context, 16), statusBarHeight(context) + dp(context, 12),
                    dp(context, 16), dp(context, 20));
            tuneTopSections(parent, context);
            addTestInputCard(parent, context);
            // Flexible spacer between the 4 top sections and the bottom cards
            // so "备份与恢复" and "检测更新" stay anchored to the bottom.
            View spacer = new View(context);
            parent.addView(spacer, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 14));
            GradientDrawable background = new GradientDrawable();
            background.setColor(Color.WHITE);
            background.setCornerRadius(dp(context, 12));
            card.setBackground(background);
            card.setElevation(dp(context, 1));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.setMargins(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 6));
            parent.addView(card, cardLp);

            TextView title = new TextView(context);
            title.setText("备份与恢复");
            title.setTextColor(Color.rgb(32, 36, 43));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(title);

            TextView hint = new TextView(context);
            hint.setText("备份 9 键和 26 键的下滑动作、滑选阈值和速度、自定义指令、标签和上滑符号。恢复会替换现有手势配置。");
            hint.setTextColor(Color.rgb(108, 116, 128));
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            hint.setLineSpacing(dp(context, 2), 1f);
            LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hintLp.topMargin = dp(context, 6);
            card.addView(hint, hintLp);

            LinearLayout buttons = new LinearLayout(context);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            buttonsLp.topMargin = dp(context, 10);

            Button export = makeButton(context, "备份配置", Color.rgb(70, 108, 255), Color.WHITE);
            export.setOnClickListener(v -> startExport(activity));
            buttons.addView(export, new LinearLayout.LayoutParams(0, dp(context, 40), 1f));

            Button restore = makeButton(context, "恢复配置", Color.rgb(235, 240, 255), Color.rgb(44, 78, 190));
            LinearLayout.LayoutParams restoreLp = new LinearLayout.LayoutParams(0, dp(context, 40), 1f);
            restoreLp.leftMargin = dp(context, 8);
            restore.setOnClickListener(v -> startImport(activity));
            buttons.addView(restore, restoreLp);
            card.addView(buttons, buttonsLp);

            // 2.1.20: bottom-of-settings update check (GitHub Releases API, no server).
            UpdateChecker.addSection(parent, activity);
        } catch (Throwable error) {
            Bridge.logError("add backup section", error);
        }
    }

    /** Test field at the top so keyboard gestures can be tried without leaving settings. */
    private static void addTestInputCard(LinearLayout parent, Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 14));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(context, 12));
        card.setBackground(background);
        card.setElevation(dp(context, 1));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(dp(context, 10), 0, dp(context, 10), dp(context, 8));
        parent.addView(card, 0, cardLp);

        TextView title = new TextView(context);
        title.setText("测试输入框");
        title.setTextColor(Color.rgb(32, 36, 43));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        EditText input = new EditText(context);
        input.setHint("点这里唤起键盘，测试下滑 / 滑选 / 上滑符号");
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setSingleLine(true);
        input.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        GradientDrawable fieldBg = new GradientDrawable();
        fieldBg.setColor(Color.rgb(244, 247, 252));
        fieldBg.setCornerRadius(dp(context, 10));
        input.setBackground(fieldBg);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = dp(context, 10);
        card.addView(input, inputLp);
    }

    /**
     * Legacy 1.5.10 runtime still uses TableRow spacer views with height=WRAP_CONTENT
     * and non-zero weight, which lets LinearLayout's vertical weight pass stretch the
     * spacer to fill the viewport and push the third key row and later cards off-screen.
     * Give those spacers a 1px fixed height while keeping their horizontal weight.
     */
    private static void repairScrollContainer(LinearLayout parent, Context context) {
        try {
            ViewParent parentView = parent.getParent();
            if (parentView instanceof ScrollView) {
                parent.setLayoutParams(new ScrollView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            for (int i = 0; i < parent.getChildCount(); i++) {
                repairTableRows(parent.getChildAt(i), context);
            }
        } catch (Throwable error) {
            Bridge.logError("repair settings scroll container", error);
        }
    }

    private static void repairTableRows(View view, Context context) {
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        if (view instanceof TableLayout) {
            for (int r = 0; r < group.getChildCount(); r++) {
                View rowView = group.getChildAt(r);
                if (!(rowView instanceof TableRow)) continue;
                TableRow row = (TableRow) rowView;
                for (int c = 0; c < row.getChildCount(); c++) {
                    View cell = row.getChildAt(c);
                    ViewGroup.LayoutParams raw = cell.getLayoutParams();
                    if (raw instanceof TableRow.LayoutParams
                            && raw.width == 0 && ((TableRow.LayoutParams) raw).weight > 0f
                            && !(cell instanceof TextView) && !(cell instanceof Button)) {
                        ViewGroup.LayoutParams lp = new TableRow.LayoutParams(0, Math.max(1, Math.round(context.getResources().getDisplayMetrics().density)), ((TableRow.LayoutParams) raw).weight);
                        cell.setLayoutParams(lp);
                    }
                }
            }
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            repairTableRows(group.getChildAt(i), context);
        }
    }

    /** 2.1.23: shrink the four top collapsible bars and move them toward the centre. */
    private static void tuneTopSections(LinearLayout parent, Context context) {
        try {
            // createSettingsUI adds 4 collapsible sections, each contributing two
            // children: the header MaterialCardView and its collapsible body LinearLayout.
            int sectionCount = Math.min(4, parent.getChildCount() / 2);
            for (int s = 0; s < sectionCount; s++) {
                View cardView = parent.getChildAt(s * 2);
                View bodyView = parent.getChildAt(s * 2 + 1);
                for (View child : new View[]{cardView, bodyView}) {
                    if (!(child.getLayoutParams() instanceof LinearLayout.LayoutParams)) continue;
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                    lp.leftMargin = dp(context, 30);
                    lp.rightMargin = dp(context, 30);
                    if (child == cardView) {
                        lp.topMargin = dp(context, s == 0 ? 40 : 6);
                        lp.bottomMargin = dp(context, 2);
                    } else {
                        lp.topMargin = 0;
                        lp.bottomMargin = dp(context, s == sectionCount - 1 ? 28 : 6);
                    }
                    child.setLayoutParams(lp);
                }
            }
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                if (child instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) child;
                    if (group instanceof com.google.android.material.card.MaterialCardView
                            && group.getChildCount() == 1) {
                        View inner = group.getChildAt(0);
                        if (inner instanceof ViewGroup) {
                            ViewGroup innerGroup = (ViewGroup) inner;
                            for (int j = 0; j < innerGroup.getChildCount(); j++) {
                                View innerChild = innerGroup.getChildAt(j);
                                if (innerChild instanceof TextView) {
                                    ((TextView) innerChild).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                                }
                            }
                            inner.setPadding(dp(context, 20), dp(context, 12),
                                    dp(context, 20), dp(context, 12));
                        }
                    }
                }
            }
        } catch (Throwable error) {
            Bridge.logError("tune top sections", error);
        }
    }

    private static Button makeButton(Context context, String text, int background, int foreground) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(foreground);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(background);
        bg.setCornerRadius(dp(context, 10));
        button.setBackground(bg);
        return button;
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
