package swipe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

import work.doubao.gesture.runtime.AppLaunchSettings;
import work.doubao.gesture.runtime.AppLauncher;
import work.doubao.gesture.runtime.PerformanceDiagnostics;
import work.doubao.gesture.runtime.SettingsAugment;
import work.doubao.gesture.runtime.SettingsIcon;
import work.doubao.gesture.runtime.SettingsIcon.Shape;
import work.doubao.gesture.runtime.SettingsStyle;
import work.doubao.gesture.runtime.UpdateChecker;

/** Built inside the IME activity. Keep the two reflective entry points public. */
public final class SwipeSettingsUI {
    private SwipeSettingsUI() {}

    public static void clearStaticRefs() {
        AppLaunchSettings.release();
    }

    static String value(String key) {
        String value = SwipeManager.getConfigValue(key);
        return "none".equals(value) ? "" : value;
    }

    public static void createSettingsUI(Activity activity) {
        SettingsStyle ui = new SettingsStyle(activity);
        LinearLayout page = ui.screen(activity, false);
        LinearLayout header = ui.row();
        View back = SettingsIcon.view(ui, Shape.BACK, ui.ink, 22);
        back.setContentDescription("返回");
        back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        back.setBackground(ui.touch(ui.surface, 22));
        back.setOnClickListener(v -> activity.finish());
        header.addView(back, ui.square(44));
        TextView title = ui.text("下滑手势", 23, ui.ink, true);
        title.setPadding(ui.dp(13), 0, 0, 0);
        header.addView(title, ui.flex());
        header.addView(ui.text("v" + UpdateChecker.CURRENT_VERSION, 13, ui.secondary, false));
        page.addView(header, ui.block(2));
        page.addView(SettingsAugment.testInput(activity), ui.block(16));

        LinearLayout keyboard = ui.card();
        Fold keys = new Fold(ui, keyboard, "按键配置", Shape.KEYBOARD);
        keys.detail("9 键 / 26 键");
        keys.body.setPadding(ui.dp(11), 0, ui.dp(11), ui.dp(2));
        keys.onFirstOpen = () -> {
            GestureKeyboard grid = new GestureKeyboard(keys.body, ui);
            keys.expandedAccessory(grid.tabs);
            ui.divider(keys.body, 6);
            toggle(ui, keys.body, "显示下滑功能标签", "show_swipe_label");
        };
        page.addView(keyboard, ui.block(14));

        LinearLayout menu = ui.card();
        Fold style = new Fold(ui, menu, "标签与符号样式", Shape.TYPE);
        style.onFirstOpen = () -> appearance(ui, style.body);
        Fold options = new Fold(ui, menu, "附加功能", Shape.TUNE);
        options.onFirstOpen = () -> extras(ui, options.body);
        Fold backup = new Fold(ui, menu, "备份与恢复", Shape.BOX);
        backup.body.setPadding(ui.dp(18), 0, ui.dp(18), ui.dp(18));
        backup.onFirstOpen = () -> SettingsAugment.addBackupControls(backup.body, activity);
        page.addView(menu, ui.block(14));
        SettingsAugment.addSettingsFooter(page, activity);
    }

    private static LinearLayout option(SettingsStyle ui, LinearLayout parent, String title) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(6), ui.dp(5), ui.dp(6), ui.dp(5));
        row.setMinimumHeight(ui.dp(54));
        TextView text = ui.text(title, 15, ui.ink, false);
        text.setPadding(0, 0, ui.dp(4), 0);
        row.addView(text, ui.flex());
        parent.addView(row, ui.block(0));
        return row;
    }

    private static void toggle(SettingsStyle ui, LinearLayout parent, String title, String key) {
        LinearLayout row = option(ui, parent, title);
        Switch control = new Switch(ui.context);
        boolean toolbar = TextEditPanel.CFG_TOOLBAR_ICON.equals(key);
        control.setChecked(toolbar ? TextEditPanel.isEnabled() : "true".equals(value(key)));
        GradientDrawable track = ui.round(Color.WHITE, 13);
        track.setSize(ui.dp(44), ui.dp(26));
        control.setTrackDrawable(track);
        ColorStateList trackColor = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{SettingsStyle.BLUE, ui.dark ? 0xff576581 : 0xffb6c3d8});
        control.setTrackTintList(trackColor);
        control.setSwitchMinWidth(ui.dp(44));
        GradientDrawable thumb = ui.round(Color.WHITE, 13);
        thumb.setSize(ui.dp(26), ui.dp(26));
        thumb.setStroke(ui.dp(3), trackColor);
        control.setThumbTintList(null);
        control.setThumbDrawable(thumb);
        control.setSplitTrack(false);
        control.setContentDescription(title);
        control.setOnCheckedChangeListener((v, on) -> SwipeManager.saveSwipeConfig(key,
                on ? "true" : toolbar ? "false" : "none"));
        row.addView(control);
        row.setBackground(ui.touch(Color.TRANSPARENT, 12));
        row.setOnClickListener(v -> control.toggle());
    }

    private static void number(SettingsStyle ui, LinearLayout parent, String title, String key, String hint) {
        LinearLayout row = option(ui, parent, title);
        EditText edit = input(ui, key, hint, true);
        edit.setContentDescription(title);
        edit.setGravity(Gravity.CENTER);
        edit.setHorizontallyScrolling(false);
        edit.addTextChangedListener(new ConfigTextWatcher(key));
        row.addView(edit, new LinearLayout.LayoutParams(ui.dp(82), -2));
    }

    private static EditText input(SettingsStyle ui, String key, String hint, boolean numeric) {
        EditText edit = new EditText(ui.context);
        edit.setSingleLine(true);
        if (numeric) edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        edit.setHint(hint);
        edit.setTextSize(14);
        edit.setText(value(key));
        ui.styleInput(edit);
        return edit;
    }

    private static void heading(SettingsStyle ui, LinearLayout body, String title) {
        TextView text = ui.text(title, 14, ui.accent, true);
        text.setPadding(ui.dp(6), ui.dp(4), 0, ui.dp(4));
        body.addView(text, ui.block(9));
    }

    private static void extras(SettingsStyle ui, LinearLayout body) {
        heading(ui, body, "手势灵敏度 · dp");
        number(ui, body, "下滑触发距离", "swipe_down_threshold", "30");
        number(ui, body, "滑选与滑移 · 上下", "move_threshold_ud", "25");
        number(ui, body, "滑选与滑移 · 左右", "move_threshold_lr", "15");
        speedPicker(ui, body);
        ui.divider(body, 6);
        heading(ui, body, "剪贴板与常用语");
        toggle(ui, body, "剪贴板自动关闭", "clipboard_auto_close");
        toggle(ui, body, "剪贴板点击置顶", "clipboard_move_to_top");
        toggle(ui, body, "常用语自动关闭", "common_phrase_auto_close");
        ui.divider(body, 6);
        heading(ui, body, "键盘与工具栏");
        toggle(ui, body, "横屏 9 键数字全宽（重启输入法生效）", "landscape_numeric_fullwidth");
        toggle(ui, body, "数字键盘顶部符号栏", "number_symbol_bar_enabled");
        toggle(ui, body, "工具栏显示「文字编辑」", TextEditPanel.CFG_TOOLBAR_ICON);
        ui.divider(body, 6);
        Fold diagnostics = new Fold(ui, body, "性能诊断");
        diagnostics.onOpen = () -> diagnostics(ui, diagnostics.body);
    }

    private static void appearance(SettingsStyle ui, LinearLayout body) {
        heading(ui, body, "下滑标签");
        number(ui, body, "标签字号", "swipe_label_size", "20");
        colorRow(ui, body, "swipe_label_color", "", null);
        ui.divider(body, 6);
        heading(ui, body, "上滑符号");
        number(ui, body, "符号字号", "swipe_symbol_size", "0");
        colorRow(ui, body, "swipe_symbol_color", "", null);
    }

    private static final String[] SPEED_VALUES = {"fine", "normal", "fast", "adaptive"};
    private static final String[] SPEED_NAMES = {"精细", "标准", "快速", "自适应"};

    private static int speedIndex() {
        String saved = SwipeManager.getConfigValue("move_speed");
        for (int i = 1; i < SPEED_VALUES.length; i++) if (SPEED_VALUES[i].equals(saved)) return i;
        return 0;
    }

    static void speedPicker(SettingsStyle ui, LinearLayout parent) {
        Fold speed = new Fold(ui, parent, "滑选与光标移动速度");
        TextView current = speed.detail(SPEED_NAMES[speedIndex()]);
        current.setTextColor(ui.accent);
        String[] intervals = {"60 毫秒（默认）", "40 毫秒", "25 毫秒", "25–60 毫秒"};
        TextView[] choices = new TextView[SPEED_NAMES.length];
        speed.onOpen = () -> {
            int selected = speedIndex();
            for (int i = 0; i < choices.length; i++) {
                TextView choice = choices[i];
                choice.setSelected(i == selected);
                choice.setTextColor(i == selected ? ui.accent : ui.secondary);
                choice.setBackground(ui.touch(i == selected ? ui.tint : Color.TRANSPARENT, 12));
            }
        };
        for (int i = 0; i < choices.length; i++) {
            final int index = i;
            TextView choice = ui.text(SPEED_NAMES[i] + "  ·  " + intervals[i], 14, ui.secondary, false);
            choices[i] = choice;
            choice.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            choice.setMinimumHeight(ui.dp(46));
            choice.setFocusable(true);
            choice.setOnClickListener(v -> {
                if (index != speedIndex()) SwipeManager.saveSwipeConfig("move_speed", SPEED_VALUES[index]);
                current.setText(SPEED_NAMES[index]);
                speed.setOpen(false);
            });
            speed.body.addView(choice, ui.block(0));
        }
    }

    private static void diagnostics(SettingsStyle ui, LinearLayout body) {
        body.removeAllViews();
        body.addView(ui.text(PerformanceDiagnostics.report(), 13, ui.secondary, false));
        LinearLayout actions = ui.row();
        boolean running = PerformanceDiagnostics.running();
        Button sample = ui.button(running ? "停止采样" : "开始采样", true);
        sample.setOnClickListener(v -> {
            if (running) PerformanceDiagnostics.stop();
            else PerformanceDiagnostics.start();
            diagnostics(ui, body);
        });
        actions.addView(sample, ui.flex());
        Button update = ui.button(running ? "刷新" : "清空", false);
        update.setOnClickListener(v -> {
            if (!running) PerformanceDiagnostics.clear();
            diagnostics(ui, body);
        });
        LinearLayout.LayoutParams lp = ui.flex();
        lp.leftMargin = ui.dp(8);
        actions.addView(update, lp);
        body.addView(actions, ui.block(12));
    }

    static void endInput(View root) {
        View focused = root.findFocus();
        if (!(focused instanceof EditText)) return;
        android.view.inputmethod.InputMethodManager ime =
                root.getContext().getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (ime != null) ime.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        focused.clearFocus();
    }

    /** Scroll only as much as needed for the start of a newly opened section. */
    static void reveal(View content, int above, int height) {
        // A post() can run before the newly shown views have been measured.
        android.view.ViewTreeObserver tree = content.getViewTreeObserver();
        tree.addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (tree.isAlive()) tree.removeOnPreDrawListener(this);
                else content.getViewTreeObserver().removeOnPreDrawListener(this);
                if (content.isShown()) {
                    content.requestRectangleOnScreen(new android.graphics.Rect(0, -above,
                            content.getWidth(), Math.min(height, content.getHeight())));
                }
                return true;
            }
        });
        content.invalidate();
    }

    private static final class Fold {
        final LinearLayout trigger, body;
        final View arrow, mark;
        private final SettingsStyle ui;
        private View accessory;
        private TextView detail;
        Runnable onFirstOpen, onOpen;

        Fold(SettingsStyle ui, LinearLayout parent, String label) {
            this(ui, parent, label, null);
        }

        Fold(SettingsStyle ui, LinearLayout parent, String label, Shape icon) {
            this.ui = ui;
            boolean main = icon != null;
            if (main && parent.getChildCount() > 0) ui.divider(parent, 62);
            trigger = ui.row();
            trigger.setBackground(ui.touch(Color.TRANSPARENT, main ? 16 : 10));
            trigger.setMinimumHeight(ui.dp(main ? 62 : 48));
            int side = ui.dp(main ? 16 : 6);
            int inset = ui.dp(main ? 10 : 0);
            trigger.setPadding(side, inset, side, inset);
            mark = main ? SettingsIcon.view(ui, icon, ui.accent, 20) : null;
            if (main) {
                mark.setBackground(ui.round(ui.tint, 11));
                LinearLayout.LayoutParams markLp = ui.square(34);
                markLp.rightMargin = ui.dp(12);
                trigger.addView(mark, markLp);
            }
            TextView title = ui.text(label, main ? 15 : 14, ui.ink, true);
            if (icon == Shape.KEYBOARD) {
                title.setMaxLines(1);
                title.setHorizontallyScrolling(false);
                title.setAutoSizeTextTypeUniformWithConfiguration(12, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            trigger.addView(title, ui.flex());
            arrow = SettingsIcon.view(ui, Shape.NEXT, ui.muted, 17);
            trigger.addView(arrow, ui.square(20));
            parent.addView(trigger, ui.block(0));
            body = ui.stack();
            int pad = ui.dp(main ? 12 : 5);
            body.setPadding(pad, 0, pad, pad);
            body.setVisibility(View.GONE);
            parent.addView(body, ui.block(0));
            trigger.setOnClickListener(v -> setOpen(body.getVisibility() != View.VISIBLE));
            trigger.setFocusable(true);
            if (android.os.Build.VERSION.SDK_INT >= 30) trigger.setStateDescription("已收起");
        }

        TextView detail(String text) {
            detail = ui.text(text, 13, ui.muted, false);
            detail.setPadding(ui.dp(4), 0, ui.dp(6), 0);
            trigger.addView(detail, trigger.getChildCount() - 1);
            return detail;
        }

        void expandedAccessory(View view) {
            accessory = view;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = ui.dp(6);
            trigger.addView(view, trigger.getChildCount() - 1, lp);
        }

        void open() { setOpen(true); }

        void setOpen(boolean open) {
            if (open == (body.getVisibility() == View.VISIBLE)) return;
            if (open && onFirstOpen != null) {
                onFirstOpen.run();
                onFirstOpen = null;
            }
            if (open && onOpen != null) onOpen.run();
            if (!open) endInput(body);
            if (accessory != null) {
                accessory.setVisibility(open ? View.VISIBLE : View.GONE);
                mark.setVisibility(open ? View.GONE : View.VISIBLE);
                detail.setVisibility(open ? View.GONE : View.VISIBLE);
            }
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            if (android.os.Build.VERSION.SDK_INT >= 30) trigger.setStateDescription(open ? "已展开" : "已收起");
            float rotation = open ? 90f : 0f;
            if (arrow.isLaidOut()) arrow.animate().rotation(rotation).setDuration(150).start();
            else arrow.setRotation(rotation);
            if (open && trigger.isLaidOut()) reveal(body, trigger.getHeight(), ui.dp(210));
        }
    }

    private static EditText field(SettingsStyle ui, LinearLayout parent, Map<String, EditText> fields,
                                  String key, String title, String hint, boolean numeric) {
        TextView label = ui.text(title, 13, ui.secondary, false);
        parent.addView(label, ui.block(10));
        EditText input = input(ui, key, hint, numeric);
        input.setId(View.generateViewId());
        label.setLabelFor(input.getId());
        parent.addView(input, ui.block(5));
        fields.put(key, input);
        return input;
    }

    private static void styleGroup(SettingsStyle ui, LinearLayout parent, String kind, String suffix,
                                   Map<String, EditText> fields, Map<String, String> colors) {
        String prefix = "swipe_" + kind;
        heading(ui, parent, kind.equals("label") ? "下滑标签" : "上滑符号");
        LinearLayout row = ui.row();
        String[] props = {"_size", "_offset_x", "_offset_y"};
        String[] captions = {"字号", "水平偏移", "垂直偏移"};
        for (int i = 0; i < props.length; i++) {
            LinearLayout cell = ui.stack();
            LinearLayout.LayoutParams lp = ui.flex();
            if (i > 0) lp.leftMargin = ui.dp(6);
            row.addView(cell, lp);
            field(ui, cell, fields, prefix + props[i] + suffix, captions[i], i == 0 ? "默认" : "0", true);
        }
        parent.addView(row, ui.block(0));
        colorRow(ui, parent, prefix + "_color", suffix, colors);
    }

    static void showKeyConfigDialog(SettingsStyle ui, int code, Runnable onDismiss) {
        LinearLayout panel = new KeyDialogColumn(ui.context);
        panel.setFocusableInTouchMode(true);
        LinearLayout header = ui.row();
        header.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(6));
        TextView keyCap = ui.text(GestureKeyboard.name(code), 16, ui.accent, true);
        keyCap.setBackground(ui.round(ui.tint, 12));
        keyCap.setGravity(Gravity.CENTER);
        keyCap.setMinWidth(ui.dp(40));
        keyCap.setMinHeight(ui.dp(40));
        keyCap.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        header.addView(keyCap);
        TextView title = ui.text("按键设置", 19, ui.ink, true);
        title.setPadding(ui.dp(12), 0, 0, 0);
        header.addView(title, ui.flex());
        panel.addView(header, ui.block(0));

        // Keep the current key and the action buttons visible while the form scrolls.
        ScrollView scroll = new ScrollView(ui.context);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout body = ui.stack();
        body.setPadding(ui.dp(18), 0, ui.dp(18), ui.dp(4));
        scroll.addView(body);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        ui.divider(panel, 16);
        LinearLayout footer = ui.stack();
        footer.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(16));
        panel.addView(footer, ui.block(0));
        AlertDialog dialog = ui.dialog().setView(panel).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            if (AppLaunchSettings.boundKeyCode() == code) AppLaunchSettings.release();
            onDismiss.run();
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }

        String suffix = "_" + code;
        Map<String, EditText> fields = new LinkedHashMap<>();
        Map<String, String> colors = new LinkedHashMap<>();
        AppLaunchSettings.release();
        int actionIndex = FunctionManager.getActionIndex(SwipeManager.getConfigValue(String.valueOf(code)));
        Spinner action = ui.picker(FunctionManager.DISPLAY_NAMES, actionIndex);
        action.setContentDescription("下滑动作");
        heading(ui, body, "下滑动作");
        body.addView(action, ui.block(4));
        field(ui, body, fields, "label" + suffix, "下滑标签", "默认使用动作名称", false);
        heading(ui, body, "上滑符号");
        LinearLayout symbols = ui.row();
        LinearLayout symbol = ui.stack();
        LinearLayout display = ui.stack();
        field(ui, symbol, fields, "swipe_symbol" + suffix, "输入内容", "如 ？", false);
        field(ui, display, fields, "swipe_symbol_display" + suffix, "键帽显示", "同输入内容", false);
        symbols.addView(symbol, ui.flex());
        LinearLayout.LayoutParams lp = ui.flex();
        lp.leftMargin = ui.dp(10);
        symbols.addView(display, lp);
        body.addView(symbols, ui.block(0));
        body.addView(new View(ui.context), new LinearLayout.LayoutParams(-1, ui.dp(14)));
        ui.divider(body, 4);
        LinearLayout style = new Fold(ui, body, "字号、偏移与配色").body;
        style.addView(ui.text("正值向右、向下移动，负值向左、向上移动。", 12, ui.muted, false));
        styleGroup(ui, style, "label", suffix, fields, colors);
        styleGroup(ui, style, "symbol", suffix, fields, colors);
        ui.divider(body, 4);
        Fold command = new Fold(ui, body, "自定义下滑指令");
        EditText custom = field(ui, command.body, fields, "swipe_custom_command" + suffix,
                "指令优先于下滑动作，多条用 ;; 分隔", "留空使用上方动作", false);
        custom.setSingleLine(false);
        custom.setMinLines(2);
        custom.setGravity(Gravity.TOP | Gravity.START);
        if (custom.length() > 0) command.setOpen(true);
        ui.divider(body, 4);
        Fold apps = new Fold(ui, body, "打开应用与小窗");
        // A closed, untouched group keeps its saved app and launch mode.
        apps.onFirstOpen = () -> AppLaunchSettings.addSection(ui.context, code, apps.body, action);
        action.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (action.isAttachedToWindow() && "openapp".equals(FunctionManager.getActionByIndex(position))
                        && apps.body.getVisibility() != View.VISIBLE) {
                    apps.open();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        LinearLayout actions = ui.row();
        Button clear = ui.button("清除", false);
        clear.setTextColor(ui.danger);
        clear.setBackground(ui.touch(Color.TRANSPARENT, 14));
        actions.addView(clear, ui.flex());
        Button cancel = ui.button("取消", false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        actions.addView(cancel, ui.flex());
        Button save = ui.button("保存", true);
        LinearLayout.LayoutParams saveLp = ui.flex();
        saveLp.leftMargin = ui.dp(8);
        actions.addView(save, saveLp);
        footer.addView(actions, ui.block(0));
        save.setOnClickListener(v -> {
            SwipeManager.saveSwipeConfig(String.valueOf(code),
                    FunctionManager.getActionByIndex(action.getSelectedItemPosition()));
            if (AppLaunchSettings.boundKeyCode() == code) {
                SwipeManager.saveSwipeConfig(AppLaunchSettings.pkgKey(code), AppLaunchSettings.currentPkg());
                SwipeManager.saveSwipeConfig(AppLaunchSettings.modeKey(code), AppLaunchSettings.currentMode());
                SwipeManager.saveSwipeConfig(AppLaunchSettings.actKey(code), AppLaunchSettings.currentActivity());
            } else if (value(AppLaunchSettings.modeKey(code)).isEmpty()) {
                // The old, always-visible app picker defaulted to automatic window mode on save.
                SwipeManager.saveSwipeConfig(AppLaunchSettings.modeKey(code), AppLauncher.SPEC_AUTO);
            }
            for (Map.Entry<String, EditText> entry : fields.entrySet()) {
                String updated = entry.getValue().getText().toString().trim();
                if (!updated.equals(value(entry.getKey()))) SwipeManager.saveSwipeConfig(entry.getKey(), updated);
            }
            for (Map.Entry<String, String> entry : colors.entrySet()) {
                SwipeManager.saveSwipeConfig(entry.getKey(), entry.getValue());
            }
            dialog.dismiss();
        });
        LinearLayout confirm = ui.stack();
        confirm.setVisibility(View.GONE);
        confirm.addView(ui.text("清除「" + GestureKeyboard.name(code) + "」的所有动作和样式？", 14, ui.danger, true));
        LinearLayout confirmRow = ui.row();
        Button keep = ui.button("保留", false);
        Button remove = ui.button("确认清除", false);
        remove.setTextColor(Color.WHITE);
        remove.setBackground(ui.touch(0xffbd3641, 14));
        confirmRow.addView(keep, ui.flex());
        LinearLayout.LayoutParams removeLp = ui.flex();
        removeLp.leftMargin = ui.dp(8);
        confirmRow.addView(remove, removeLp);
        confirm.addView(confirmRow, ui.block(10));
        footer.addView(confirm, ui.block(0));
        clear.setOnClickListener(v -> {
            endInput(body);
            actions.setVisibility(View.GONE);
            confirm.setVisibility(View.VISIBLE);
        });
        keep.setOnClickListener(v -> {
            confirm.setVisibility(View.GONE);
            actions.setVisibility(View.VISIBLE);
        });
        remove.setOnClickListener(v -> {
            for (String key : fields.keySet()) SwipeManager.saveSwipeConfig(key, "none");
            for (String key : new String[]{Integer.toString(code), AppLaunchSettings.pkgKey(code),
                    AppLaunchSettings.modeKey(code), AppLaunchSettings.actKey(code),
                    "swipe_label_color_light" + suffix, "swipe_label_color_dark" + suffix,
                    "swipe_symbol_color_light" + suffix, "swipe_symbol_color_dark" + suffix}) {
                SwipeManager.saveSwipeConfig(key, "none");
            }
            dialog.dismiss();
        });
        dialog.show();
        ui.decorate(dialog);
        dialog.getWindow().getDecorView().requestApplyInsets();
    }

    /** Caps the dialog height to the visible window area (including soft keyboard insets). */
    static final class KeyDialogColumn extends LinearLayout {
        private int keyboardInsetBottom;

        KeyDialogColumn(android.content.Context context) {
            super(context);
            setOrientation(VERTICAL);
            setOnApplyWindowInsetsListener((v, insets) -> {
                int extra = 0;
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    int imeBottom = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom;
                    int navBottom = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
                    extra = Math.max(0, imeBottom - navBottom);
                }
                if (extra != keyboardInsetBottom) {
                    keyboardInsetBottom = extra;
                    requestLayout();
                }
                return insets;
            });
        }

        private int heightCap() {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int screenH = dm.heightPixels;
            int configH = Math.round(getResources().getConfiguration().screenHeightDp * dm.density);
            if (configH > 0) screenH = Math.min(screenH, configH);
            int cap = Math.round(screenH * 0.88f) - keyboardInsetBottom;
            View root = getRootView();
            try {
                android.graphics.Rect visible = new android.graphics.Rect();
                (root != null ? root : this).getWindowVisibleDisplayFrame(visible);
                int visibleCap = visible.height() - Math.round(24 * dm.density);
                if (visible.height() < screenH - keyboardInsetBottom / 2) {
                    cap = Math.min(cap, visibleCap);
                }
            } catch (Throwable ignored) {}
            return Math.max(Math.round(160 * dm.density), cap);
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int parentH = MeasureSpec.getSize(heightMeasureSpec);
            int cap = heightCap();
            if (mode != MeasureSpec.UNSPECIFIED) cap = Math.min(cap, parentH);

            int n = getChildCount();
            int[] childHeights = new int[n];
            int[] margins = new int[n];
            int chrome = getPaddingTop() + getPaddingBottom();
            int scrollIndex = -1;
            int width = getSuggestedMinimumWidth();
            for (int i = 0; i < n; i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                margins[i] = lp.topMargin + lp.bottomMargin;
                if (child instanceof ScrollView) {
                    scrollIndex = i;
                    continue;
                }
                int childWSpec = getChildMeasureSpec(widthMeasureSpec,
                        getPaddingLeft() + getPaddingRight() + lp.leftMargin + lp.rightMargin, lp.width);
                child.measure(childWSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                childHeights[i] = child.getMeasuredHeight();
                chrome += childHeights[i] + margins[i];
                width = Math.max(width, child.getMeasuredWidth() + lp.leftMargin + lp.rightMargin
                        + getPaddingLeft() + getPaddingRight());
            }

            if (scrollIndex >= 0) {
                View scroll = getChildAt(scrollIndex);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) scroll.getLayoutParams();
                int available = Math.max(0, cap - chrome - lp.topMargin - lp.bottomMargin);
                int childWSpec = getChildMeasureSpec(widthMeasureSpec,
                        getPaddingLeft() + getPaddingRight() + lp.leftMargin + lp.rightMargin, lp.width);
                scroll.measure(childWSpec, MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST));
                childHeights[scrollIndex] = scroll.getMeasuredHeight();
            }

            int totalH = getPaddingTop() + getPaddingBottom();
            for (int i = 0; i < n; i++) {
                if (getChildAt(i).getVisibility() != GONE) totalH += childHeights[i] + margins[i];
            }
            setMeasuredDimension(resolveSize(width, widthMeasureSpec), Math.min(totalH, cap));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int y = getPaddingTop();
            int contentWidth = getWidth() - getPaddingLeft() - getPaddingRight();
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                y += lp.topMargin;
                int childWidth = child.getMeasuredWidth();
                int childHeight = child.getMeasuredHeight();
                int left = getPaddingLeft() + lp.leftMargin + Math.max(0, (contentWidth - childWidth) / 2);
                child.layout(left, y, left + childWidth, y + childHeight);
                y += childHeight + lp.bottomMargin;
            }
        }
    }

    private static void colorRow(SettingsStyle ui, LinearLayout parent, String base, String suffix,
                                 Map<String, String> draft) {
        LinearLayout row = option(ui, parent, "颜色");
        LinearLayout picker = ui.stack();
        picker.setVisibility(View.GONE);
        parent.addView(picker, ui.block(0));
        for (boolean night : new boolean[]{false, true}) {
            String key = base + (night ? "_dark" : "_light") + suffix;
            String fallback = night ? "#F2FFFFFF" : "#FF000000";
            String inherited = value(base + (night ? "_dark" : "_light"));
            if (!inherited.isEmpty()) {
                try { Color.parseColor(inherited); }
                catch (IllegalArgumentException ignored) { inherited = ""; }
            }
            String defaultValue = suffix.isEmpty() || inherited.isEmpty() ? fallback : inherited;
            LinearLayout item = ui.row();
            item.setMinimumHeight(ui.dp(48));
            item.setBackground(ui.touch(Color.TRANSPARENT, 14));
            item.setPadding(ui.dp(8), 0, ui.dp(6), 0);
            TextView name = ui.text(night ? "深色" : "浅色", 13, ui.secondary, false);
            name.setPadding(0, 0, ui.dp(6), 0);
            item.addView(name);
            View sample = new View(ui.context);
            int color;
            try { color = Color.parseColor(value(key).isEmpty() ? defaultValue : value(key)); }
            catch (IllegalArgumentException ignored) { color = Color.parseColor(fallback); }
            InlineColorPicker.swatch(ui, sample, color);
            item.addView(sample, ui.square(26));
            item.setFocusable(true);
            item.setOnClickListener(v -> {
                if (picker.getTag() == item) {
                    InlineColorPicker.close(picker);
                    return;
                }
                String current = draft != null && draft.containsKey(key)
                        ? draft.get(key) : SwipeManager.getSwipeConfigRaw(key);
                new InlineColorPicker(ui, picker, item, night, current, defaultValue, chosen -> {
                    if (draft != null) draft.put(key, chosen);
                    else SwipeManager.saveSwipeConfig(key, chosen);
                    String raw = chosen.equals("none") ? defaultValue : chosen;
                    InlineColorPicker.swatch(ui, sample, Color.parseColor(SwipeManager.resolveMonetColor(raw)));
                });
            });
            row.addView(item);
        }
    }

    static class ConfigTextWatcher implements TextWatcher {
        private String configKey;

        ConfigTextWatcher(String str) {
            this.configKey = str;
        }

        @Override
        public void afterTextChanged(Editable editable) throws NumberFormatException {
            SwipeManager.saveSwipeConfig(this.configKey, editable.toString());
        }

        @Override
        public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }

        @Override
        public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }
    }

    public static String getMonetColorName(int i, int i2) {
        return getMonetPrefixName(i) + "_" + getMonetToneName(i2);
    }

    public static String getMonetPrefixLabel(int i) {
        switch (i) {
            case 1: return "强调色2";
            case 2: return "强调色3";
            case 3: return "中性色1";
            case 4: return "中性色2";
        }
        return "强调色1";
    }

    public static String getMonetPrefixName(int i) {
        switch (i) {
            case 1: return "system_accent2";
            case 2: return "system_accent3";
            case 3: return "system_neutral1";
            case 4: return "system_neutral2";
        }
        return "system_accent1";
    }

    public static String getMonetToneName(int i) {
        switch (i) {
            case 0: return "0";
            case 1: return "10";
            case 2: return "50";
            case 4: return "200";
            case 5: return "300";
            case 6: return "400";
            case 7: return "500";
            case 8: return "600";
            case 9: return "700";
            case 10: return "800";
            case 11: return "900";
            case 12: return "1000";
        }
        return "100";
    }

}
