package swipe;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.Consumer;

import work.doubao.gesture.runtime.SettingsStyle;

/** Each expanded color row owns its controls, so separate drafts never share selection state. */
final class InlineColorPicker {
    private final SettingsStyle ui;
    private final LinearLayout body;
    private final CheckBox monet;
    private final EditText input;
    private final float[] hsv = new float[3];
    private int alpha, prefix, tone = 3;
    private SeekBar saturation, hueSlider, valueSlider, alphaSlider;
    private boolean updatingInput, syncingSeekBars;

    InlineColorPicker(SettingsStyle ui, LinearLayout body, View item, boolean night,
                      String current, String fallback, Consumer<String> apply) {
        this.ui = ui;
        this.body = body;
        close(body);
        body.setTag(item);
        item.setBackground(ui.touch(ui.tint, 14));
        body.setVisibility(View.VISIBLE);
        body.setPadding(ui.dp(6), ui.dp(10), ui.dp(6), ui.dp(14));
        String raw = "none".equals(current) ? "" : current;
        boolean isMonet = raw.startsWith("monet:");
        int initial;
        try { initial = parse(raw, fallback); }
        catch (IllegalArgumentException invalid) { initial = Color.parseColor(fallback); }
        Color.colorToHSV(initial, hsv);
        alpha = Color.alpha(initial);
        TextView title = ui.text(night ? "深色模式颜色" : "浅色模式颜色", 14, ui.ink, true);
        body.addView(title, ui.block(0));
        View preview = new View(ui.context);
        swatch(ui, preview, initial);
        LinearLayout.LayoutParams bar = ui.block(10);
        bar.height = ui.dp(40);
        body.addView(preview, bar);
        input = new EditText(ui.context);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setTextSize(14);
        input.setGravity(Gravity.CENTER);
        input.setHint(fallback);
        input.setContentDescription("颜色值");
        input.setHorizontallyScrolling(false);
        ui.styleInput(input);
        input.setText(raw);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updatingInput) return;
                try {
                    String text = s.toString().trim();
                    int parsed = parse(text, fallback);
                    swatch(ui, preview, parsed);
                    if (!text.startsWith("monet:")) {
                        Color.colorToHSV(parsed, hsv);
                        alpha = Color.alpha(parsed);
                        syncSliders();
                        setMonetSilently(false);
                    }
                } catch (IllegalArgumentException ignored) { /* Keep last valid preview while typing. */ }
            }
        });
        body.addView(input, ui.block(8));
        monet = new CheckBox(ui.context);
        monet.setTextColor(ui.ink);
        monet.setButtonTintList(ColorStateList.valueOf(ui.accent));
        monet.setText("使用莫奈取色");
        boolean paletteLoaded = loadPalette(raw);
        setMonetSilently(isMonet && paletteLoaded);
        monet.setOnCheckedChangeListener((v, on) -> updateValue());
        body.addView(monet, ui.block(4));
        LinearLayout palette = ui.row();
        Button group = paletteButton("颜色组·" + SwipeSettingsUI.getMonetPrefixLabel(prefix));
        group.setOnClickListener(v -> {
            prefix = (prefix + 1) % 5;
            group.setText("颜色组·" + SwipeSettingsUI.getMonetPrefixLabel(prefix));
            monet.setChecked(true);
            updateValue();
        });
        Button shade = paletteButton("亮度·" + SwipeSettingsUI.getMonetToneName(tone));
        shade.setOnClickListener(v -> {
            tone = (tone + 1) % 13;
            shade.setText("亮度·" + SwipeSettingsUI.getMonetToneName(tone));
            monet.setChecked(true);
            updateValue();
        });
        palette.addView(group, ui.flex());
        palette.addView(shade, spaced());
        body.addView(palette, ui.block(4));
        hueSlider = slider("色相", 0, 360, Math.round(hsv[0]));
        gradient(hueSlider, Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED);
        saturation = slider("饱和度", 1, 100, Math.round(hsv[1] * 100));
        updateSaturation();
        valueSlider = slider("亮度", 2, 100, Math.round(hsv[2] * 100));
        alphaSlider = slider("透明度", 3, 255, alpha);
        LinearLayout actions = ui.row();
        Button reset = ui.button("默认", false);
        reset.setBackground(ui.touch(Color.TRANSPARENT, 14));
        reset.setOnClickListener(v -> {
            apply.accept("none");
            close(body);
        });
        Button cancel = ui.button("取消", false);
        cancel.setOnClickListener(v -> close(body));
        Button done = ui.button("应用", true);
        done.setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            try {
                parse(value, fallback);
                apply.accept(value.isEmpty() ? "none" : value);
                close(body);
            } catch (IllegalArgumentException error) {
                input.setError("请输入有效的颜色值");
                input.requestFocus();
            }
        });
        actions.addView(reset, ui.flex());
        actions.addView(cancel, ui.flex());
        actions.addView(done, spaced());
        body.addView(actions, ui.block(12));
        SwipeSettingsUI.reveal(body, ui.dp(48), ui.dp(310));
    }

    static void close(LinearLayout body) {
        View item = (View) body.getTag();
        if (item == null) return;
        SwipeSettingsUI.endInput(body);
        SettingsStyle ui = new SettingsStyle(body.getContext());
        item.setBackground(ui.touch(Color.TRANSPARENT, 14));
        body.setTag(null);
        body.removeAllViews();
        body.setVisibility(View.GONE);
    }

    private static int parse(String value, String fallback) {
        return Color.parseColor(SwipeManager.resolveMonetColor(value.isEmpty() ? fallback : value));
    }

    static void swatch(SettingsStyle ui, View view, int color) {
        GradientDrawable drawable = ui.round(color, 13);
        drawable.setStroke(ui.dp(1), ui.dark ? 0x50ffffff : 0x38000000);
        view.setBackground(drawable);
    }

    private Button paletteButton(String label) {
        Button b = ui.button(label, false);
        b.setSingleLine(true);
        b.setHorizontallyScrolling(false);
        b.setEllipsize(null);
        b.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        b.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
        return b;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = ui.flex();
        lp.leftMargin = ui.dp(8);
        return lp;
    }

    private boolean loadPalette(String raw) {
        String[] parts = raw.split(":");
        if (parts.length < 2) return false;
        for (int p = 0; p < 5; p++) {
            for (int t = 0; t < 13; t++) {
                if (SwipeSettingsUI.getMonetColorName(p, t).equals(parts[1])) {
                    prefix = p;
                    tone = t;
                    return true;
                }
            }
        }
        return false;
    }

    private String paletteColor() {
        return "monet:" + SwipeSettingsUI.getMonetColorName(prefix, tone)
                + String.format(Locale.ROOT, ":%02X", alpha);
    }

    private void syncSliders() {
        syncingSeekBars = true;
        try {
            hueSlider.setProgress(Math.round(hsv[0]));
            saturation.setProgress(Math.round(hsv[1] * 100));
            valueSlider.setProgress(Math.round(hsv[2] * 100));
            alphaSlider.setProgress(alpha);
            updateSaturation();
        } finally {
            syncingSeekBars = false;
        }
    }

    private void setMonetSilently(boolean checked) {
        if (monet == null || monet.isChecked() == checked) return;
        updatingInput = true;
        try { monet.setChecked(checked); }
        finally { updatingInput = false; }
    }

    private SeekBar slider(String title, int component, int max, int initial) {
        LinearLayout row = ui.row();
        row.addView(ui.text(title, 13, ui.secondary, true), new LinearLayout.LayoutParams(ui.dp(54), -2));
        SeekBar slider = new SeekBar(ui.context);
        slider.setMinimumHeight(ui.dp(40));
        slider.setContentDescription(title);
        slider.setThumbTintList(ColorStateList.valueOf(ui.accent));
        slider.setProgressTintList(ColorStateList.valueOf(ui.accent));
        slider.setMax(max);
        slider.setProgress(initial);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (syncingSeekBars) return;
                if (component == 3) alpha = value;
                else {
                    hsv[component] = component == 0 ? value : value / 100f;
                    if (component == 0) updateSaturation();
                    setMonetSilently(false);
                }
                updateValue();
            }
        });
        row.addView(slider, ui.flex());
        body.addView(row, ui.block(8));
        return slider;
    }

    private void updateValue() {
        updatingInput = true;
        try {
            String next = monet.isChecked() ? paletteColor()
                    : String.format(Locale.ROOT, "#%08X", Color.HSVToColor(alpha, hsv));
            if (!next.contentEquals(input.getText())) {
                input.setText(next);
                input.setSelection(input.getText().length());
            }
        } finally {
            updatingInput = false;
        }
    }

    private void updateSaturation() {
        gradient(saturation, Color.WHITE, Color.HSVToColor(new float[]{hsv[0], 1f, 1f}));
    }

    private void gradient(SeekBar bar, int... colors) {
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
        gradient.setCornerRadius(ui.dp(10));
        bar.setBackground(gradient);
    }
}
