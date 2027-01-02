package swipe;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import work.doubao.gesture.runtime.SettingsStyle;

/** Settings-only preview. Its key codes are the same ASCII codes used in swipe_preferences. */
final class GestureKeyboard {
    private static final String UI_PREFS = "settings_ui_preferences";
    private static final String LAYOUT_PREF_KEY = "keyboard_layout";

    private final SettingsStyle ui;
    private final TextView nine, letters;
    private final LinearLayout numberPad, qwerty;
    private final TextView hint;
    final LinearLayout tabs;

    GestureKeyboard(LinearLayout panel, SettingsStyle ui) {
        this.ui = ui;
        tabs = ui.row();
        tabs.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        tabs.setBackground(ui.round(ui.field, 15));
        nine = tab("9 键");
        letters = tab("26 键");
        tabs.addView(nine);
        tabs.addView(letters);
        hint = ui.text("", 13, ui.muted, false);
        hint.setPadding(ui.dp(6), 0, ui.dp(6), 0);
        panel.addView(hint, ui.block(1));
        numberPad = ui.stack();
        qwerty = ui.stack();
        panel.addView(numberPad, ui.block(10));
        panel.addView(qwerty, ui.block(10));
        row(numberPad, "123", 0);
        row(numberPad, "456", 0);
        row(numberPad, "789", 0);
        nine.setOnClickListener(v -> select(false, true));
        letters.setOnClickListener(v -> select(true, true));
        panel.addView(new View(ui.context), new LinearLayout.LayoutParams(-1, ui.dp(7)));
        select(isSavedLettersMode(), false);
    }

    private TextView tab(String title) {
        TextView v = ui.text(title, 14, ui.secondary, true);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(ui.dp(60));
        v.setMaxWidth(ui.dp(72));
        v.setMaxLines(1);
        v.setHorizontallyScrolling(false);
        v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        v.setMinHeight(ui.dp(36));
        v.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        v.setFocusable(true);
        return v;
    }

    private void highlight(TextView v, boolean on) {
        v.setSelected(on);
        v.setTextColor(on ? Color.WHITE : ui.secondary);
        v.setBackground(ui.touch(on ? SettingsStyle.BLUE : Color.TRANSPARENT, 12));
    }

    private boolean isSavedLettersMode() {
        return "letters".equals(preferences(ui.context).getString(LAYOUT_PREF_KEY, "nine"));
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE);
    }

    private void select(boolean showLetters, boolean persist) {
        if (showLetters && qwerty.getChildCount() == 0) {
            row(qwerty, "QWERTYUIOP", 0);
            row(qwerty, "ASDFGHJKL", 0.5f);
            row(qwerty, "ZXCVBNM", 1.5f);
        }
        highlight(nine, !showLetters);
        highlight(letters, showLetters);
        numberPad.setVisibility(showLetters ? View.GONE : View.VISIBLE);
        qwerty.setVisibility(showLetters ? View.VISIBLE : View.GONE);
        hint.setText(showLetters ? "点击字母键，设置下滑动作与上滑符号" : "点击按键，设置下滑动作与上滑符号");
        if (persist) {
            preferences(ui.context).edit().putString(LAYOUT_PREF_KEY, showLetters ? "letters" : "nine").apply();
        }
    }

    private void row(LinearLayout group, String keys, float inset) {
        LinearLayout row = ui.row();
        if (inset > 0) row.addView(new View(ui.context), new LinearLayout.LayoutParams(0, 1, inset));
        for (int i = 0; i < keys.length(); i++) row.addView(cell(keys.charAt(i)));
        if (inset > 0) row.addView(new View(ui.context), new LinearLayout.LayoutParams(0, 1, inset));
        group.addView(row, ui.block(0));
    }

    private TextView caption(String text, int size, int color, boolean bold) {
        TextView view = ui.text(text, size, color, bold);
        view.setGravity(Gravity.CENTER);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        view.setSingleLine(true);
        view.setHorizontallyScrolling(false);
        view.setEllipsize(null);
        return view;
    }

    /** Keep captions on one line by shrinking text to fit the real key width. */
    static void fitLabel(TextView view, float maxSp, float minSp) {
        view.setSingleLine(true);
        view.setMaxLines(1);
        view.setHorizontallyScrolling(false);
        view.setEllipsize(null);
        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) fitLabelNow(view, maxSp, minSp);
        });
        view.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                fitLabelNow(view, maxSp, minSp);
            }
        });
        view.post(() -> fitLabelNow(view, maxSp, minSp));
    }

    private static void fitLabelNow(TextView view, float maxSp, float minSp) {
        int available = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
        if (available <= 0) return;
        float scaledDensity = view.getResources().getDisplayMetrics().scaledDensity;
        float size = maxSp;
        while (size > minSp) {
            view.getPaint().setTextSize(size * scaledDensity);
            if (view.getPaint().measureText(view.getText().toString()) <= available) break;
            size -= 0.5f;
        }
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size);
    }

    private LinearLayout cell(int code) {
        boolean compact = code >= 'A';
        int margin = ui.dp(compact ? 1.5f : 3f);
        LinearLayout outer = ui.stack();
        LinearLayout.LayoutParams lp = ui.flex();
        lp.setMargins(margin, ui.dp(3), margin, ui.dp(3));
        outer.setLayoutParams(lp);
        outer.setFocusable(true);
        LinearLayout cap = ui.stack();
        cap.setMinimumHeight(ui.dp(compact ? 64 : 56));
        cap.setGravity(Gravity.CENTER);
        cap.setPadding(0, ui.dp(4), 0, ui.dp(4));
        outer.addView(cap, ui.block(0));
        TextView symbol = caption("", compact ? 10 : 11, ui.accent, false);
        TextView key = caption(name(code), 16, ui.ink, true);
        TextView action = caption("", compact ? 10 : 11, ui.accent, false);
        action.setPadding(ui.dp(1), 0, ui.dp(1), 0);
        final float maxSp = compact ? 10f : 11f, minSp = compact ? 7.5f : 8.5f;
        fitLabel(action, maxSp, minSp);
        cap.addView(symbol, ui.block(0));
        cap.addView(key, ui.block(0));
        cap.addView(action, ui.block(0));
        Runnable refresh = () -> {
            String upper = SwipeSettingsUI.value("swipe_symbol_display_" + code);
            if (upper.isEmpty()) upper = SwipeSettingsUI.value("swipe_symbol_" + code);
            String lower = ThemeManager.LabelKeys.forCode(code).text();
            boolean active = lower != null || !upper.isEmpty();
            int radius = compact ? 8 : 13;
            int background = active ? ui.tint : ui.field;
            outer.setBackground(ui.touch(background, radius));
            GradientDrawable edge = ui.round(Color.TRANSPARENT, radius);
            edge.setStroke(Math.max(1, ui.dp(0.7f)), active ? (ui.dark ? 0xff436098 : 0xffccdcff) : ui.line);
            if (outer.isSelected()) edge.setStroke(ui.dp(2), ui.accent);
            outer.setForeground(edge);
            symbol.setText(upper);
            symbol.setVisibility(upper.isEmpty() ? View.GONE : View.VISIBLE);
            key.setTextColor(active ? ui.accent : ui.ink);
            action.setText(lower);
            action.setVisibility(lower == null ? View.GONE : View.VISIBLE);
            outer.setContentDescription(name(code) + (upper.isEmpty() ? "" : "，上滑 " + upper)
                    + (lower == null ? "" : "，下滑 " + lower) + (active ? "" : "，未配置"));
        };
        refresh.run();
        outer.setOnClickListener(v -> {
            outer.setSelected(true);
            refresh.run();
            SwipeSettingsUI.showKeyConfigDialog(ui, code, () -> {
                outer.setSelected(false);
                refresh.run();
            });
        });
        return outer;
    }

    static String name(int code) {
        if (code == '0') return "空格";
        return code >= '1' && code <= '9' ? NAMES[code - '1'] : Character.toString((char) code);
    }

    private static final String[] NAMES = {"@#", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ"};
}
