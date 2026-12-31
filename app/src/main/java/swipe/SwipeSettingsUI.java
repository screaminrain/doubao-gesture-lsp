package swipe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;
import android.widget.TextView;
import com.bytedance.android.input.basic.IAppGlobals;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;
import work.doubao.gesture.runtime.AppLaunchSettings;
import work.doubao.gesture.runtime.PerformanceDiagnostics;
import work.doubao.gesture.runtime.SettingsAugment;

/* Decompiled from the original swipe.dex. */
public class SwipeSettingsUI {
    public static EditText customCommandEditText;
    public static TextView symbolTextView;

    static class ColorBlockClick implements View.OnClickListener {
        private final String defaultColor;
        private final String key;
        private final View preview;

        ColorBlockClick(String str, View view, String str2) {
            this.key = str;
            this.preview = view;
            this.defaultColor = str2;
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            SwipeSettingsUI.showColorPickerDialog(this.preview.getContext(), this.key, this.preview, this.defaultColor);
        }
    }

    static class ColorPickerConfirmClick implements DialogInterface.OnClickListener {
        private final String defaultColor;
        private final EditText editText;
        private final String key;
        private final View rowPreview;

        ColorPickerConfirmClick(String str, View view, EditText editText, String str2) {
            this.key = str;
            this.rowPreview = view;
            this.editText = editText;
            this.defaultColor = str2;
        }

        @Override // android.content.DialogInterface.OnClickListener
        public void onClick(DialogInterface dialogInterface, int i) {
            EditText editText = this.editText;
            if (editText != null) {
                String strTrim = editText.getText().toString().trim();
                String str = this.key;
                try {
                    if (strTrim.isEmpty()) {
                        SwipeManager.saveSwipeConfig(str, strTrim);
                        SwipeSettingsUI.setSwatchBackground(this.rowPreview, Color.parseColor(SwipeManager.resolveMonetColor(this.defaultColor)));
                    } else {
                        int color = Color.parseColor(SwipeManager.resolveMonetColor(strTrim));
                        SwipeManager.saveSwipeConfig(str, strTrim);
                        SwipeSettingsUI.setSwatchBackground(this.rowPreview, color);
                    }
                } catch (Exception e) {
                }
            }
        }
    }

    static class ColorSeekBarListener implements SeekBar.OnSeekBarChangeListener {
        public static int currentA;
        public static float currentH;
        public static float currentS;
        public static float currentV;
        public static CheckBox dialogCheck;
        public static EditText dialogEdit;
        public static boolean monetMode;
        public static int monetPrefix;
        public static int monetTone;
        public static SeekBar saturationSeekBar;
        private final View preview;
        private final String type;

        ColorSeekBarListener(SeekBar seekBar, View view, String str) {
            this.preview = view;
            this.type = str;
            if (str.equals("饱和度 (Saturation)")) {
                saturationSeekBar = seekBar;
            }
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
            CheckBox checkBox;
            String str = this.type;
            if (!str.equals("透明度 (Alpha)") && (checkBox = dialogCheck) != null && checkBox.isChecked()) {
                checkBox.setChecked(false);
            }
            if (str.equals("色相 (Hue)")) {
                currentH = i;
            } else if (str.equals("饱和度 (Saturation)")) {
                currentS = i / 100.0f;
            } else if (str.equals("亮度 (Value)")) {
                currentV = i / 100.0f;
            } else if (str.equals("透明度 (Alpha)")) {
                currentA = i;
            }
            if (monetMode) {
                SwipeSettingsUI.setSwatchBackground(this.preview, SwipeSettingsUI.getMonetPreviewColor());
                EditText editText = dialogEdit;
                if (editText != null) {
                    editText.setText(SwipeSettingsUI.buildMonetToken());
                    return;
                }
                return;
            }
            int iHSVToColor = Color.HSVToColor(currentA, new float[]{currentH, currentS, currentV});
            SwipeSettingsUI.setSwatchBackground(this.preview, iHSVToColor);
            EditText editText2 = dialogEdit;
            if (editText2 != null) {
                editText2.setText(SwipeSettingsUI.formatColorHex(iHSVToColor));
            }
            if (str.equals("色相 (Hue)")) {
                int iHSVToColor2 = Color.HSVToColor(255, new float[]{currentH, 1.0f, 1.0f});
                SeekBar seekBar2 = saturationSeekBar;
                if (seekBar2 != null) {
                    SwipeSettingsUI.updateSaturationBackground(seekBar2, iHSVToColor2);
                }
            }
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override // android.widget.SeekBar.OnSeekBarChangeListener
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }

    static class ColorTextWatcher implements TextWatcher {
        private final String defaultColor;
        private final View preview;

        ColorTextWatcher(View view, String str) {
            this.preview = view;
            this.defaultColor = str;
        }

        @Override // android.text.TextWatcher
        public void afterTextChanged(Editable editable) {
            int color;
            String string = editable.toString();
            if (string.isEmpty()) {
                string = this.defaultColor;
            }
            try {
                color = Color.parseColor(SwipeManager.resolveMonetColor(string));
            } catch (Exception e) {
                color = -16777216;
            }
            SwipeSettingsUI.setSwatchBackground(this.preview, color);
        }

        @Override // android.text.TextWatcher
        public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }

        @Override // android.text.TextWatcher
        public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }
    }

    static class ConfigTextWatcher implements TextWatcher {
        private String configKey;

        ConfigTextWatcher(String str) {
            this.configKey = str;
        }

        @Override // android.text.TextWatcher
        public void afterTextChanged(Editable editable) throws NumberFormatException {
            SwipeManager.saveSwipeConfig(this.configKey, editable.toString());
        }

        @Override // android.text.TextWatcher
        public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }

        @Override // android.text.TextWatcher
        public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
        }
    }

    public static class KeyConfigClearClick implements View.OnClickListener {
        private int keyCode;
        private DialogInterface keyDialog;
        private TextView labelTextView;

        KeyConfigClearClick(int i, TextView textView, DialogInterface dialogInterface) {
            this.keyCode = i;
            this.labelTextView = textView;
            this.keyDialog = dialogInterface;
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            AlertDialog.Builder builder = new AlertDialog.Builder(this.labelTextView.getContext());
            builder.setTitle("清除确认");
            builder.setMessage("确定要清除该按键的全部配置吗？");
            builder.setPositiveButton("确定", new KeySwipeConfigSaveClick(this.keyCode, this.labelTextView, this.keyDialog));
            builder.setNegativeButton("取消", (DialogInterface.OnClickListener) null);
            builder.show();
        }
    }

    public static class KeyConfigClick implements View.OnClickListener {
        private Context context;
        private int keyCode;
        private TextView labelTextView;
        private TextView symbolTextView;

        KeyConfigClick(Context context, int i, TextView textView, TextView textView2) {
            this.context = context;
            this.keyCode = i;
            this.labelTextView = textView;
            this.symbolTextView = textView2;
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            Context context = this.context;
            int i = this.keyCode;
            TextView textView = this.labelTextView;
            SwipeSettingsUI.symbolTextView = this.symbolTextView;
            SwipeSettingsUI.showKeyConfigDialog(context, i, textView);
        }
    }

    public static class KeyConfigSaveClick implements DialogInterface.OnClickListener {
        private EditText displayEditText;
        private EditText editText;
        private int keyCode;
        private TextView labelTextView;
        private EditText offsetXEditText;
        private EditText offsetYEditText;
        private Spinner spinner;
        private EditText swipeSymbolEditText;

        KeyConfigSaveClick(int i, Spinner spinner, EditText editText, EditText editText2, TextView textView, EditText editText3, EditText editText4, EditText editText5) {
            this.keyCode = i;
            this.spinner = spinner;
            this.editText = editText;
            this.swipeSymbolEditText = editText2;
            this.labelTextView = textView;
            this.displayEditText = editText3;
            this.offsetXEditText = editText4;
            this.offsetYEditText = editText5;
        }

        @Override // android.content.DialogInterface.OnClickListener
        public void onClick(DialogInterface dialogInterface, int i) throws NumberFormatException {
            int i2 = this.keyCode;
            SwipeManager.saveSwipeConfig(AppLaunchSettings.pkgKey(i2), AppLaunchSettings.currentPkg());
            SwipeManager.saveSwipeConfig(AppLaunchSettings.modeKey(i2), AppLaunchSettings.currentMode());
            SwipeManager.saveSwipeConfig(AppLaunchSettings.actKey(i2), AppLaunchSettings.currentActivity());
            SwipeManager.saveSwipeConfig(Integer.toString(this.keyCode), FunctionManager.getActionByIndex(FunctionManager.getActionIndex((String) this.spinner.getSelectedItem())));
            String strTrim = this.editText.getText().toString().trim();
            String str = "label_" + this.keyCode;
            if (strTrim.isEmpty()) {
                strTrim = "none";
            }
            SwipeManager.saveSwipeConfig(str, strTrim);
            String strTrim2 = this.swipeSymbolEditText.getText().toString().trim();
            String str2 = "swipe_symbol_" + this.keyCode;
            if (strTrim2.isEmpty()) {
                strTrim2 = "none";
            }
            SwipeManager.saveSwipeConfig(str2, strTrim2);
            String strTrim3 = this.displayEditText.getText().toString().trim();
            String str3 = "swipe_symbol_display_" + this.keyCode;
            if (strTrim3.isEmpty()) {
                strTrim3 = "none";
            }
            SwipeManager.saveSwipeConfig(str3, strTrim3);
            String strTrim4 = this.offsetXEditText.getText().toString().trim();
            String str4 = "swipe_symbol_offset_x_" + this.keyCode;
            if (strTrim4.isEmpty()) {
                strTrim4 = "none";
            }
            SwipeManager.saveSwipeConfig(str4, strTrim4);
            String strTrim5 = this.offsetYEditText.getText().toString().trim();
            String str5 = "swipe_symbol_offset_y_" + this.keyCode;
            if (strTrim5.isEmpty()) {
                strTrim5 = "none";
            }
            SwipeManager.saveSwipeConfig(str5, strTrim5);
            EditText editText = SwipeSettingsUI.customCommandEditText;
            if (editText != null) {
                String strTrim6 = editText.getText().toString().trim();
                String str6 = "swipe_custom_command_" + this.keyCode;
                if (strTrim6.isEmpty()) {
                    strTrim6 = "none";
                }
                SwipeManager.saveSwipeConfig(str6, strTrim6);
            }
            TextView textView = SwipeSettingsUI.symbolTextView;
            String configValue = SwipeManager.getConfigValue("swipe_symbol_" + this.keyCode);
            if (configValue.equals("none")) {
                String configValue2 = SwipeManager.getConfigValue("swipe_symbol_display_" + this.keyCode);
                if (configValue2.equals("none")) {
                    textView.setVisibility(View.GONE);
                } else {
                    textView.setText(configValue2);
                    textView.setVisibility(View.VISIBLE);
                }
            } else {
                textView.setText(configValue);
                textView.setVisibility(View.VISIBLE);
            }
            TextView textView2 = this.labelTextView;
            if (!SwipeManager.getConfigValue("swipe_custom_command_" + this.keyCode).equals("none")) {
                String configValue3 = SwipeManager.getConfigValue(str);
                if (configValue3.equals("none")) {
                    textView2.setText("指令");
                    return;
                } else {
                    textView2.setText(configValue3);
                    return;
                }
            }
            String configValue4 = SwipeManager.getConfigValue(str);
            if (!configValue4.equals("none")) {
                textView2.setText(configValue4);
                return;
            }
            String configValue5 = SwipeManager.getConfigValue(Integer.toString(this.keyCode));
            if (configValue5.equals("none")) {
                textView2.setText("无");
            } else {
                textView2.setText(FunctionManager.getDisplayName(FunctionManager.getActionIndex(configValue5)));
            }
        }
    }

    public static class KeySwipeConfigSaveClick implements DialogInterface.OnClickListener {
        private int keyCode;
        private DialogInterface keyDialog;
        private TextView labelTextView;

        KeySwipeConfigSaveClick(int i, TextView textView, DialogInterface dialogInterface) {
            this.keyCode = i;
            this.labelTextView = textView;
            this.keyDialog = dialogInterface;
        }

        @Override // android.content.DialogInterface.OnClickListener
        public void onClick(DialogInterface dialogInterface, int i) throws NumberFormatException {
            int i2 = this.keyCode;
            SwipeManager.saveSwipeConfig(AppLaunchSettings.pkgKey(i2), "none");
            SwipeManager.saveSwipeConfig(AppLaunchSettings.modeKey(i2), "none");
            SwipeManager.saveSwipeConfig(AppLaunchSettings.actKey(i2), "none");
            SwipeManager.saveSwipeConfig(Integer.toString(this.keyCode), "none");
            SwipeManager.saveSwipeConfig("label_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_display_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_offset_x_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_offset_y_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_custom_command_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_label_color_light_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_label_color_dark_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_label_size_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_color_light_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_color_dark_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_symbol_size_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_label_offset_x_" + this.keyCode, "none");
            SwipeManager.saveSwipeConfig("swipe_label_offset_y_" + this.keyCode, "none");
            SwipeSettingsUI.symbolTextView.setVisibility(View.GONE);
            this.labelTextView.setText("无");
            this.keyDialog.dismiss();
        }
    }

    static class MonetPickClick implements View.OnClickListener {
        private final CheckBox check;
        private final Button label;
        private final View preview;
        private final int type;

        MonetPickClick(int i, Button button, View view, CheckBox checkBox) {
            this.type = i;
            this.label = button;
            this.preview = view;
            this.check = checkBox;
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            String monetToneName;
            String str;
            CheckBox checkBox = this.check;
            if (checkBox != null && !checkBox.isChecked()) {
                checkBox.setChecked(true);
            }
            if (this.type == 0) {
                int i = (ColorSeekBarListener.monetPrefix + 1) % 5;
                ColorSeekBarListener.monetPrefix = i;
                monetToneName = SwipeSettingsUI.getMonetPrefixLabel(i);
                str = "颜色组：";
            } else {
                int i2 = (ColorSeekBarListener.monetTone + 1) % 13;
                ColorSeekBarListener.monetTone = i2;
                monetToneName = SwipeSettingsUI.getMonetToneName(i2);
                str = "亮度：";
            }
            this.label.setText(str + monetToneName + "  >");
            SwipeSettingsUI.setSwatchBackground(this.preview, SwipeSettingsUI.getMonetPreviewColor());
            EditText editText = ColorSeekBarListener.dialogEdit;
            if (editText != null) {
                editText.setText(SwipeSettingsUI.buildMonetToken());
            }
        }
    }

    static class MonetToggleListener implements CompoundButton.OnCheckedChangeListener {
        private final View preview;

        MonetToggleListener(View view) {
            this.preview = view;
        }

        @Override // android.widget.CompoundButton.OnCheckedChangeListener
        public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
            ColorSeekBarListener.monetMode = z;
            if (z) {
                SwipeSettingsUI.setSwatchBackground(this.preview, SwipeSettingsUI.getMonetPreviewColor());
                EditText editText = ColorSeekBarListener.dialogEdit;
                if (editText != null) {
                    editText.setText(SwipeSettingsUI.buildMonetToken());
                    return;
                }
                return;
            }
            int iHSVToColor = Color.HSVToColor(ColorSeekBarListener.currentA, new float[]{ColorSeekBarListener.currentH, ColorSeekBarListener.currentS, ColorSeekBarListener.currentV});
            SwipeSettingsUI.setSwatchBackground(this.preview, iHSVToColor);
            EditText editText2 = ColorSeekBarListener.dialogEdit;
            if (editText2 != null) {
                editText2.setText(SwipeSettingsUI.formatColorHex(iHSVToColor));
            }
        }
    }

    static class SectionToggleClick implements View.OnClickListener {
        final TextView val$arrow;
        final LinearLayout val$content;

        SectionToggleClick(LinearLayout linearLayout, TextView textView) {
            this.val$content = linearLayout;
            this.val$arrow = textView;
        }

        @Override // android.view.View.OnClickListener
        public void onClick(View view) {
            int visibility = this.val$content.getVisibility();
            LinearLayout linearLayout = this.val$content;
            if (visibility == 8) {
                linearLayout.setVisibility(View.VISIBLE);
                this.val$arrow.setRotation(0.0f);
            } else {
                linearLayout.setVisibility(View.GONE);
                this.val$arrow.setRotation(90.0f);
            }
        }
    }

    private static void addColorBlockCell(LinearLayout linearLayout, Context context, String str, String str2) {
        int color;
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(LinearLayout.VERTICAL);
        linearLayout2.setGravity(Gravity.CENTER_HORIZONTAL);
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        int iApplyDimension = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 30.0f, displayMetrics);
        int iApplyDimension2 = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5.0f, displayMetrics);
        View view = new View(context);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(iApplyDimension, iApplyDimension);
        layoutParams.setMargins(iApplyDimension2, iApplyDimension2, iApplyDimension2, iApplyDimension2);
        view.setLayoutParams(layoutParams);
        view.setClickable(true);
        String swipeConfigRaw = SwipeManager.getSwipeConfigRaw(str);
        if (swipeConfigRaw.equals("none")) {
            swipeConfigRaw = str2;
        }
        try {
            color = Color.parseColor(SwipeManager.resolveMonetColor(swipeConfigRaw));
        } catch (Exception e) {
            color = -16777216;
        }
        setSwatchBackground(view, color);
        linearLayout2.addView(view);
        linearLayout.addView(linearLayout2);
        view.setOnClickListener(new ColorBlockClick(str, view, str2));
    }

    private static void addColorSeekBar(LinearLayout linearLayout, Context context, String str, View view, int i) {
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(14.0f);
        textView.setPadding(16, 8, 16, 8);
        linearLayout.addView(textView);
        SeekBar seekBar = new SeekBar(context);
        seekBar.setMax(i);
        if (str.equals("色相 (Hue)")) {
            seekBar.setProgress((int) ColorSeekBarListener.currentH);
        } else if (str.equals("饱和度 (Saturation)")) {
            seekBar.setProgress((int) (ColorSeekBarListener.currentS * 100.0f));
        } else if (str.equals("亮度 (Value)")) {
            seekBar.setProgress((int) (ColorSeekBarListener.currentV * 100.0f));
        } else {
            seekBar.setProgress(ColorSeekBarListener.currentA);
        }
        seekBar.setOnSeekBarChangeListener(new ColorSeekBarListener(seekBar, view, str));
        setupSeekBarBackground(seekBar, str);
        linearLayout.addView(seekBar);
    }

    private static void addDialogColorBlock(LinearLayout linearLayout, Context context, String str, String str2) {
        int color;
        int iApplyDimension = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24.0f, context.getResources().getDisplayMetrics());
        View view = new View(context);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(iApplyDimension, iApplyDimension);
        layoutParams.rightMargin = iApplyDimension / 3;
        view.setLayoutParams(layoutParams);
        view.setClickable(true);
        String configValue = SwipeManager.getConfigValue(str);
        if (configValue.equals("none")) {
            configValue = str2;
        }
        try {
            color = Color.parseColor(configValue);
        } catch (Exception e) {
            color = -16777216;
        }
        setSwatchBackground(view, color);
        view.setOnClickListener(new ColorBlockClick(str, view, str2));
        linearLayout.addView(view);
    }

    public static String buildMonetToken() {
        return "monet:" + getMonetColorName(ColorSeekBarListener.monetPrefix, ColorSeekBarListener.monetTone) + ":" + String.format("%02X", Integer.valueOf(ColorSeekBarListener.currentA));
    }

    public static void clearStaticRefs() {
        customCommandEditText = null;
        symbolTextView = null;
        ColorSeekBarListener.dialogCheck = null;
        ColorSeekBarListener.dialogEdit = null;
        ColorSeekBarListener.saturationSeekBar = null;
        AppLaunchSettings.release();
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static LinearLayout createKeyRow(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private static void addRowSpacer(LinearLayout row, Context context, float weight) {
        View spacer = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, weight);
        spacer.setLayoutParams(lp);
        row.addView(spacer);
    }

    private static void create26KeyRow(LinearLayout container, Context context, String str, float f) {
        LinearLayout row = createKeyRow(context);
        if (f > 0.0f) {
            addRowSpacer(row, context, f);
        }
        int length = str.length();
        for (int i = 0; i < length; i++) {
            row.addView(createKeyButton(context, str.charAt(i)));
        }
        if (f > 0.0f) {
            addRowSpacer(row, context, f);
        }
        container.addView(row);
    }

    private static void create26KeySettings(LinearLayout linearLayout, Context context) {
        LinearLayout linearLayoutCreateCollapsibleSection = createCollapsibleSection(linearLayout, context, "26键下滑");
        LinearLayout keyboardRows = new LinearLayout(context);
        keyboardRows.setOrientation(LinearLayout.VERTICAL);
        keyboardRows.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        create26KeyRow(keyboardRows, context, "QWERTYUIOP", 0.0f);
        create26KeyRow(keyboardRows, context, "ASDFGHJKL", 0.5f);
        create26KeyRow(keyboardRows, context, "ZXCVBNM", 1.5f);
        linearLayoutCreateCollapsibleSection.addView(keyboardRows);
    }

    private static void create9KeySettings(LinearLayout linearLayout, Context context) {
        LinearLayout linearLayoutCreateCollapsibleSection = createCollapsibleSection(linearLayout, context, "9键上滑/下滑");
        createKeyboardGrid(linearLayoutCreateCollapsibleSection, context, 3);
        LinearLayout spaceRow = createKeyRow(context);
        addRowSpacer(spaceRow, context, 0.5f);
        View viewCreateKeyButton = createKeyButton(context, 48);
        ((LinearLayout.LayoutParams) viewCreateKeyButton.getLayoutParams()).weight = 2.0f;
        spaceRow.addView(viewCreateKeyButton);
        addRowSpacer(spaceRow, context, 0.5f);
        linearLayoutCreateCollapsibleSection.addView(spaceRow);
    }

    private static LinearLayout createCollapsibleSection(LinearLayout linearLayout, Context context, String str) {
        MaterialCardView materialCardView = new MaterialCardView(context);
        materialCardView.setRadius(12.0f);
        materialCardView.setCardElevation(2.0f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(16, 8, 16, 8);
        materialCardView.setLayoutParams(layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout2.setGravity(Gravity.CENTER_VERTICAL);
        linearLayout2.setPadding(24, 16, 24, 16);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(16.0f);
        textView.setTextColor(-15043608);
        textView.setTypeface(Typeface.defaultFromStyle(Typeface.BOLD));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2);
        layoutParams2.weight = 1.0f;
        textView.setLayoutParams(layoutParams2);
        linearLayout2.addView(textView);
        TextView textView2 = new TextView(context);
        textView2.setText("▼");
        textView2.setTextSize(16.0f);
        textView2.setTextColor(-15043608);
        textView2.setGravity(Gravity.CENTER);
        textView2.setLayoutParams(new LinearLayout.LayoutParams(44, 44));
        textView2.setRotation(90.0f);
        linearLayout2.addView(textView2);
        materialCardView.addView(linearLayout2);
        linearLayout.addView(materialCardView);
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.setMargins(16, 0, 16, 0);
        linearLayout3.setLayoutParams(layoutParams3);
        linearLayout3.setVisibility(View.GONE);
        linearLayout.addView(linearLayout3);
        linearLayout2.setOnClickListener(new SectionToggleClick(linearLayout3, textView2));
        return linearLayout3;
    }

    private static void createColorPairRow(LinearLayout linearLayout, Context context, String str, String str2, String str3) {
        MaterialCardView materialCardView = new MaterialCardView(context);
        materialCardView.setRadius(12.0f);
        materialCardView.setCardElevation(2.0f);
        materialCardView.setClickable(true);
        materialCardView.setFocusable(true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(16, 3, 16, 3);
        materialCardView.setLayoutParams(layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout2.setGravity(Gravity.CENTER_VERTICAL);
        linearLayout2.setPadding(24, 16, 24, 16);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(16.0f);
        textView.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2);
        layoutParams2.weight = 1.0f;
        textView.setLayoutParams(layoutParams2);
        linearLayout2.addView(textView);
        addColorBlockCell(linearLayout2, context, specKey(str2), specDef(str2));
        addColorBlockCell(linearLayout2, context, specKey(str3), specDef(str3));
        materialCardView.addView(linearLayout2);
        linearLayout.addView(materialCardView);
    }

    private static void createExtraSettings(LinearLayout linearLayout, Context context) {
        LinearLayout linearLayoutCreateCollapsibleSection = createCollapsibleSection(linearLayout, context, "附加功能");
        createInputRow(linearLayoutCreateCollapsibleSection, context, "下滑手势阈值", "swipe_down_threshold", "30");
        createInputRow(linearLayoutCreateCollapsibleSection, context, "滑选(移)阈值(上下)", "move_threshold_ud", "25");
        createInputRow(linearLayoutCreateCollapsibleSection, context, "滑选(移)阈值(左右)", "move_threshold_lr", "15");
        addOption(linearLayoutCreateCollapsibleSection, context, "滑选与光标移动速度",
                SPEED_NAMES[speedIndex()], value -> showSpeedPicker(context, value));
        createSwitchRow(linearLayoutCreateCollapsibleSection, context, "剪贴板自动关闭", "clipboard_auto_close");
        createSwitchRow(linearLayoutCreateCollapsibleSection, context, "剪贴板点击置顶", "clipboard_move_to_top");
        createSwitchRow(linearLayoutCreateCollapsibleSection, context, "常用语自动关闭", "common_phrase_auto_close");
        createSwitchRow(linearLayoutCreateCollapsibleSection, context, "横屏9键数字全宽（重启输入法生效）", "landscape_numeric_fullwidth");
        createSwitchRow(linearLayoutCreateCollapsibleSection, context, "数字键盘顶部符号栏（默认关闭）", "number_symbol_bar_enabled");
        MaterialCardView textEditCard = new MaterialCardView(context);
        textEditCard.setRadius(12.0f);
        textEditCard.setCardElevation(2.0f);
        textEditCard.setClickable(true);
        LinearLayout.LayoutParams textEditLp = new LinearLayout.LayoutParams(-1, -2);
        textEditLp.setMargins(16, 3, 16, 3);
        textEditCard.setLayoutParams(textEditLp);
        LinearLayout textEditRow = new LinearLayout(context);
        textEditRow.setOrientation(LinearLayout.HORIZONTAL);
        textEditRow.setGravity(Gravity.CENTER_VERTICAL);
        textEditRow.setPadding(24, 16, 24, 16);
        TextView textEditLabel = new TextView(context);
        textEditLabel.setText("原生工具栏显示「文字编辑」图标");
        textEditLabel.setTextSize(16.0f);
        textEditLabel.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textEditLabel.setLayoutParams(labelLp);
        SwitchMaterial textEditSwitch = new SwitchMaterial(context);
        textEditSwitch.setChecked(TextEditPanel.isEnabled());
        textEditSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                SwipeManager.saveSwipeConfig(TextEditPanel.CFG_TOOLBAR_ICON, isChecked ? "true" : "false");
            }
        });
        textEditRow.addView(textEditLabel);
        textEditRow.addView(textEditSwitch);
        textEditCard.addView(textEditRow);
        linearLayoutCreateCollapsibleSection.addView(textEditCard);
        addOption(linearLayoutCreateCollapsibleSection, context, "性能诊断", "查看 ▶", value -> showDiagnostics(context));
    }

    private static final String[] SPEED_VALUES = {"fine", "normal", "fast", "adaptive"};
    private static final String[] SPEED_NAMES = {"精细", "标准", "快速", "自适应"};

    private static int speedIndex() {
        String saved = SwipeManager.getConfigValue("move_speed");
        for (int i = 1; i < SPEED_VALUES.length; i++) if (SPEED_VALUES[i].equals(saved)) return i;
        return 0;
    }

    static void showSpeedPicker(Context context, TextView value) {
        int selected = speedIndex();
        new AlertDialog.Builder(context).setTitle("滑选与光标移动速度")
                .setSingleChoiceItems(new String[]{"精细 · 60 毫秒（默认）", "标准 · 40 毫秒",
                        "快速 · 25 毫秒", "自适应 · 25–60 毫秒"}, selected, (dialog, index) -> {
                    if (index != selected) SwipeManager.saveSwipeConfig("move_speed", SPEED_VALUES[index]);
                    value.setText(SPEED_NAMES[index]);
                    dialog.dismiss();
                }).setNegativeButton("取消", null).show();
    }

    static void showDiagnostics(Context context) {
        boolean running = PerformanceDiagnostics.running();
        AlertDialog.Builder builder = new AlertDialog.Builder(context).setTitle("性能诊断")
                .setMessage(PerformanceDiagnostics.report())
                .setPositiveButton(running ? "停止采样" : "开始采样", (dialog, which) -> {
                    if (running) PerformanceDiagnostics.stop();
                    else PerformanceDiagnostics.start();
                }).setNegativeButton("关闭", null);
        if (running) builder.setNeutralButton("刷新", (d, w) -> showDiagnostics(context));
        else builder.setNeutralButton("清空", (d, w) -> PerformanceDiagnostics.clear());
        builder.show();
    }

    private static void addOption(LinearLayout parent, Context context, String title, String current,
                                  java.util.function.Consumer<TextView> open) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(12f);
        card.setCardElevation(2f);
        card.setFocusable(true);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.setMargins(16, 3, 16, 3);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 48));
        row.setPadding(24, 16, 24, 16);
        TextView label = new TextView(context);
        label.setTextSize(16f);
        label.setText(title);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = new TextView(context);
        value.setTextSize(16f);
        value.setText(current);
        row.addView(value);
        card.addView(row);
        card.setOnClickListener(v -> open.accept(value));
        parent.addView(card, layout);
    }

    private static void createInputRow(LinearLayout linearLayout, Context context, String str, String str2, String str3) {
        MaterialCardView materialCardView = new MaterialCardView(context);
        materialCardView.setRadius(12.0f);
        materialCardView.setCardElevation(2.0f);
        materialCardView.setClickable(true);
        materialCardView.setFocusable(true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(16, 3, 16, 3);
        materialCardView.setLayoutParams(layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout2.setGravity(Gravity.CENTER_VERTICAL);
        linearLayout2.setPadding(24, 16, 24, 16);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(16.0f);
        textView.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2);
        layoutParams2.weight = 1.0f;
        textView.setLayoutParams(layoutParams2);
        EditText editText = new EditText(context);
        editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        String configValue = SwipeManager.getConfigValue(str2);
        if (configValue.equals("none")) {
            configValue = "";
        }
        editText.setText(configValue);
        editText.setHint(str3);
        editText.addTextChangedListener(new ConfigTextWatcher(str2));
        linearLayout2.addView(textView);
        linearLayout2.addView(editText);
        materialCardView.addView(linearLayout2);
        linearLayout.addView(materialCardView);
    }

    private static View createKeyButton(Context context, int i) {
        MaterialCardView materialCardView = new MaterialCardView(context);
        materialCardView.setRadius(12.0f);
        materialCardView.setCardElevation(2.0f);
        materialCardView.setClickable(true);
        materialCardView.setFocusable(true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2);
        layoutParams.weight = 1.0f;
        int margin = dp(context, 1.5f);
        layoutParams.setMargins(margin, dp(context, 2), margin, dp(context, 2));
        materialCardView.setLayoutParams(layoutParams);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        linearLayout.setGravity(Gravity.CENTER);
        linearLayout.setPadding(dp(context, 2), dp(context, 8), dp(context, 2), dp(context, 8));
        TextView textView = new TextView(context);
        textView.setSingleLine(true);
        String configValue = SwipeManager.getConfigValue("swipe_symbol_" + i);
        if (configValue.equals("none")) {
            String configValue2 = SwipeManager.getConfigValue("swipe_symbol_display_" + i);
            if (configValue2.equals("none")) {
                textView.setVisibility(View.GONE);
            } else {
                textView.setText(configValue2);
            }
        } else {
            textView.setText(configValue);
        }
        textView.setTextSize(12.0f);
        textView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams symbolLp = new LinearLayout.LayoutParams(-1, -2);
        symbolLp.setMargins(0, dp(context, 2), 0, 0);
        textView.setLayoutParams(symbolLp);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(context);
        textView2.setText((i < 49 || i > 57) ? i == 48 ? "SPACE" : Character.toString((char) i) : get9KeyDisplayName(i));
        textView2.setSingleLine(true);
        textView2.setTextSize(i == 48 ? 13.0f : 16.0f);
        textView2.setGravity(Gravity.CENTER);
        linearLayout.addView(textView2);
        TextView textView3 = new TextView(context);
        if (SwipeManager.getConfigValue("swipe_custom_command_" + i).equals("none")) {
            String configValue3 = SwipeManager.getConfigValue(Integer.toString(i));
            if (configValue3.equals("none")) {
                String configValue4 = SwipeManager.getConfigValue("label_" + i);
                if (configValue4.equals("none")) {
                    textView3.setText("无");
                } else {
                    textView3.setText(configValue4);
                }
            } else {
                textView3.setText(FunctionManager.getDisplayName(FunctionManager.getActionIndex(configValue3)));
            }
        } else {
            String configValue5 = SwipeManager.getConfigValue("label_" + i);
            if (configValue5.equals("none")) {
                textView3.setText("指令");
            } else {
                textView3.setText(configValue5);
            }
        }
        textView3.setMaxLines(2);
        textView3.setTextSize(11.0f);
        textView3.setGravity(Gravity.CENTER);
        textView3.setPadding(0, dp(context, 2), 0, 0);
        linearLayout.addView(textView3);
        materialCardView.setOnClickListener(new KeyConfigClick(context, i, textView3, textView));
        materialCardView.addView(linearLayout);
        return materialCardView;
    }

    private static void createKeyboardGrid(LinearLayout linearLayout, Context context, int i) {
        int i2;
        int i3;
        if (i == 3) {
            i2 = 49;
            i3 = 9;
        } else {
            i2 = 65;
            i3 = 26;
        }
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = createKeyRow(context);
        int i4 = 0;
        for (int i5 = 0; i5 < i3; i5++) {
            row.addView(createKeyButton(context, i2));
            i4++;
            if (i4 >= i) {
                grid.addView(row);
                row = createKeyRow(context);
                i4 = 0;
            }
            i2++;
        }
        if (row.getChildCount() > 0) {
            grid.addView(row);
        }
        linearLayout.addView(grid);
    }

    public static void createSettingsUI(Activity activity) {
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setFillViewport(true);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        linearLayout.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
        create9KeySettings(linearLayout, activity);
        create26KeySettings(linearLayout, activity);
        createSwipeLabelSettings(linearLayout, activity);
        createExtraSettings(linearLayout, activity);
        SettingsAugment.addBackupSection(linearLayout, activity);
        scrollView.addView(linearLayout, new ScrollView.LayoutParams(-1, -2));
        activity.setContentView(scrollView);
    }

    private static void createSwipeLabelSettings(LinearLayout linearLayout, Context context) {
        LinearLayout linearLayoutCreateCollapsibleSection = createCollapsibleSection(linearLayout, context, "下滑标签");
        createSwitchRow(linearLayoutCreateCollapsibleSection, context, "显示下滑功能标签", "show_swipe_label");
        createColorPairRow(linearLayoutCreateCollapsibleSection, context, "标签颜色", "swipe_label_color_light#FF000000", "swipe_label_color_dark#F2FFFFFF");
        createInputRow(linearLayoutCreateCollapsibleSection, context, "标签字号大小", "swipe_label_size", "20");
        createColorPairRow(linearLayoutCreateCollapsibleSection, context, "上滑符号颜色", "swipe_symbol_color_light#FF000000", "swipe_symbol_color_dark#F2FFFFFF");
        createInputRow(linearLayoutCreateCollapsibleSection, context, "上滑符号字号", "swipe_symbol_size", "0");
    }

    private static void createSwitchRow(LinearLayout linearLayout, Context context, String str, String str2) {
        MaterialCardView materialCardView = new MaterialCardView(context);
        materialCardView.setRadius(12.0f);
        materialCardView.setCardElevation(2.0f);
        materialCardView.setClickable(true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(16, 3, 16, 3);
        materialCardView.setLayoutParams(layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout2.setGravity(Gravity.CENTER_VERTICAL);
        linearLayout2.setPadding(24, 16, 24, 16);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(16.0f);
        textView.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2);
        layoutParams2.weight = 1.0f;
        textView.setLayoutParams(layoutParams2);
        SwitchMaterial switchMaterial = new SwitchMaterial(context);
        switchMaterial.setChecked(SwipeManager.getConfigValue(str2).equals("true"));
        switchMaterial.setOnCheckedChangeListener((button, checked) ->
                SwipeManager.saveSwipeConfig(str2, checked ? "true" : "none"));
        linearLayout2.addView(textView);
        linearLayout2.addView(switchMaterial);
        materialCardView.addView(linearLayout2);
        linearLayout.addView(materialCardView);
    }

    public static String formatColorHex(int i) {
        return String.format("#%08X", Integer.valueOf(i));
    }

    private static String get9KeyDisplayName(int i) {
        switch (i) {
            case 49:
                return "@#";
            case 50:
                return "ABC";
            case 51:
                return "DEF";
            case 52:
                return "GHI";
            case 53:
                return "JKL";
            case 54:
                return "MNO";
            case 55:
                return "PQRS";
            case 56:
                return "TUV";
            case 57:
                return "WXYZ";
            default:
                return "Unknown";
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

    public static int getMonetPreviewColor() {
        String monetColorName = getMonetColorName(ColorSeekBarListener.monetPrefix, ColorSeekBarListener.monetTone);
        try {
            Context context = IAppGlobals.a.getContext();
            int identifier = context.getResources().getIdentifier(monetColorName, "color", "android");
            if (identifier == 0) {
                return -16777216;
            }
            return (context.getColor(identifier) & 16777215) | (ColorSeekBarListener.currentA << 24);
        } catch (Exception e) {
            return -16777216;
        }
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

    public static void setSwatchBackground(View view, int i) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        DisplayMetrics displayMetrics = view.getResources().getDisplayMetrics();
        gradientDrawable.setCornerRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4.0f, displayMetrics));
        gradientDrawable.setStroke((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1.0f, displayMetrics), ThemeManager.isDarkMode() ? 872415231 : 855638016);
        gradientDrawable.setColor(i);
        view.setBackground(gradientDrawable);
    }

    private static void setupSeekBarBackground(SeekBar seekBar, String str) {
        if (str.equals("色相 (Hue)")) {
            GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{-65536, -256, -16711936, -16711681, -16776961, -65281, -65536});
            gradientDrawable.setCornerRadius(10.0f);
            seekBar.setBackground(gradientDrawable);
        } else if (str.equals("饱和度 (Saturation)")) {
            updateSaturationBackground(seekBar, Color.HSVToColor(255, new float[]{ColorSeekBarListener.currentH, 1.0f, 1.0f}));
        }
    }

    public static void showColorPickerDialog(Context context, String str, View view, String str2) {
        String rawValue = SwipeManager.getSwipeConfigRaw(str);
        if (rawValue.equals("none")) {
            rawValue = str2;
        }
        ColorSeekBarListener.monetMode = false;
        ColorSeekBarListener.monetPrefix = 0;
        ColorSeekBarListener.monetTone = 3;
        String resolvedColor = rawValue;
        if (rawValue.startsWith("monet:")) {
            ColorSeekBarListener.monetMode = true;
            String[] parts = rawValue.split(":");
            if (parts.length < 2) {
                ColorSeekBarListener.monetMode = false;
            } else {
                String colorName = parts[1];
                boolean found = false;
                for (int prefix = 0; prefix < 5 && !found; prefix++) {
                    for (int tone = 0; tone < 13; tone++) {
                        if (getMonetColorName(prefix, tone).equals(colorName)) {
                            ColorSeekBarListener.monetPrefix = prefix;
                            ColorSeekBarListener.monetTone = tone;
                            found = true;
                            break;
                        }
                    }
                }
                if (!found) {
                    ColorSeekBarListener.monetMode = false;
                }
            }
            resolvedColor = SwipeManager.resolveMonetColor(rawValue);
        }
        int color;
        try {
            color = Color.parseColor(resolvedColor);
        } catch (Exception e) {
            color = -16777216;
        }
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        ColorSeekBarListener.currentH = hsv[0];
        ColorSeekBarListener.currentS = hsv[1];
        ColorSeekBarListener.currentV = hsv[2];
        ColorSeekBarListener.currentA = Color.alpha(color);
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("颜色编辑");
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        linearLayout.setPadding(32, 32, 32, 32);
        View swatch = new View(context);
        LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(-1, 120);
        swatchParams.setMargins(0, 16, 0, 16);
        swatch.setLayoutParams(swatchParams);
        setSwatchBackground(swatch, color);
        linearLayout.addView(swatch);
        CheckBox checkBox = new CheckBox(context);
        checkBox.setText("使用莫奈取色");
        checkBox.setChecked(ColorSeekBarListener.monetMode);
        checkBox.setOnCheckedChangeListener(new MonetToggleListener(swatch));
        linearLayout.addView(checkBox);
        ColorSeekBarListener.dialogCheck = checkBox;
        LinearLayout monetRow = new LinearLayout(context);
        monetRow.setOrientation(LinearLayout.HORIZONTAL);
        Button prefixButton = new Button(context);
        prefixButton.setText("颜色组：" + getMonetPrefixLabel(ColorSeekBarListener.monetPrefix) + "  >");
        prefixButton.setOnClickListener(new MonetPickClick(0, prefixButton, swatch, checkBox));
        monetRow.addView(prefixButton);
        Button toneButton = new Button(context);
        toneButton.setText("亮度：" + getMonetToneName(ColorSeekBarListener.monetTone) + "  >");
        toneButton.setOnClickListener(new MonetPickClick(1, toneButton, swatch, checkBox));
        monetRow.addView(toneButton);
        linearLayout.addView(monetRow);
        addColorSeekBar(linearLayout, context, "色相 (Hue)", swatch, 360);
        addColorSeekBar(linearLayout, context, "饱和度 (Saturation)", swatch, 100);
        addColorSeekBar(linearLayout, context, "亮度 (Value)", swatch, 100);
        addColorSeekBar(linearLayout, context, "透明度 (Alpha)", swatch, 255);
        EditText editText = new EditText(context);
        editText.setInputType(InputType.TYPE_CLASS_TEXT);
        editText.setTextSize(14.0f);
        editText.setGravity(Gravity.CENTER);
        editText.setHint(str2);
        String currentRaw = SwipeManager.getSwipeConfigRaw(str);
        if (!currentRaw.equals("none")) {
            editText.setText(currentRaw);
        }
        editText.addTextChangedListener(new ColorTextWatcher(swatch, str2));
        ColorSeekBarListener.dialogEdit = editText;
        int margin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16.0f, context.getResources().getDisplayMetrics());
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(-1, -2);
        editParams.topMargin = margin;
        linearLayout.addView(editText, editParams);
        builder.setPositiveButton("确定", new ColorPickerConfirmClick(str, view, editText, str2));
        builder.setNegativeButton("取消", (DialogInterface.OnClickListener) null);
        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(linearLayout);
        builder.setView(scrollView);
        builder.show();
    }

    public static void showKeyConfigDialog(Context context, int i, TextView textView) {
        CharSequence charSequence = "键 " + ((i < 49 || i > 57) ? Character.toString((char) i) : get9KeyDisplayName(i)) + " 设置";
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(charSequence);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        linearLayout.setPadding(24, 16, 24, 16);
        Spinner spinner = new Spinner(context);
        String[] strArr = new String[FunctionManager.ACTION_COUNT];
        for (int i2 = 0; i2 < FunctionManager.ACTION_COUNT; i2++) {
            strArr[i2] = FunctionManager.getDisplayName(i2);
        }
        ArrayAdapter arrayAdapter = new ArrayAdapter(context, android.R.layout.simple_spinner_item, strArr);
        arrayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter((SpinnerAdapter) arrayAdapter);
        spinner.setSelection(FunctionManager.getActionIndex(SwipeManager.getConfigValue(Integer.toString(i))), false);
        tbLabel(linearLayout, context, "选择下滑功能（指令优先）");
        styleField(spinner);
        linearLayout.addView(spinner);
        EditText editText = new EditText(context);
        editText.setTextSize(12.0f);
        editText.setSingleLine(false);
        editText.setGravity(Gravity.TOP);
        String configValue = SwipeManager.getConfigValue("swipe_custom_command_" + i);
        if (!configValue.equals("none")) {
            editText.setText(configValue);
        }
        customCommandEditText = editText;
        tbLabel(linearLayout, context, "自定义下滑指令（多条用 ;; 分隔）");
        styleField(editText);
        linearLayout.addView(editText);
        AppLaunchSettings.addSection(context, i, linearLayout, spinner);
        EditText editText2 = new EditText(context);
        editText2.setTextSize(12.0f);
        editText2.setSingleLine(true);
        String configValue2 = SwipeManager.getConfigValue("label_" + i);
        if (!configValue2.equals("none")) {
            editText2.setText(configValue2);
        }
        tbLabel(linearLayout, context, "自定义下滑标签");
        styleField(editText2);
        linearLayout.addView(editText2);
        tbLabel(linearLayout, context, "下滑标签字号");
        EditText editText3 = new EditText(context);
        editText3.setTextSize(12.0f);
        editText3.setSingleLine(true);
        styleField(editText3);
        String configValue3 = SwipeManager.getConfigValue("swipe_label_size_" + i);
        if (!configValue3.equals("none")) {
            editText3.setText(configValue3);
        }
        editText3.addTextChangedListener(new ConfigTextWatcher("swipe_label_size_" + i));
        linearLayout.addView(editText3);
        tbLabel(linearLayout, context, "下滑标签水平偏移(正右负左)");
        EditText editText4 = new EditText(context);
        editText4.setTextSize(12.0f);
        editText4.setSingleLine(true);
        styleField(editText4);
        String configValue4 = SwipeManager.getConfigValue("swipe_label_offset_x_" + i);
        if (!configValue4.equals("none")) {
            editText4.setText(configValue4);
        }
        editText4.addTextChangedListener(new ConfigTextWatcher("swipe_label_offset_x_" + i));
        linearLayout.addView(editText4);
        tbLabel(linearLayout, context, "下滑标签垂直偏移(正下负上)");
        EditText editText5 = new EditText(context);
        editText5.setTextSize(12.0f);
        editText5.setSingleLine(true);
        styleField(editText5);
        String configValue5 = SwipeManager.getConfigValue("swipe_label_offset_y_" + i);
        if (!configValue5.equals("none")) {
            editText5.setText(configValue5);
        }
        editText5.addTextChangedListener(new ConfigTextWatcher("swipe_label_offset_y_" + i));
        linearLayout.addView(editText5);
        tbLabel(linearLayout, context, "下滑标签颜色");
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout2.setGravity(Gravity.CENTER_VERTICAL);
        int i3 = (int) (context.getResources().getDisplayMetrics().density * 10.0f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = i3;
        linearLayout.addView(linearLayout2, layoutParams);
        addDialogColorBlock(linearLayout2, context, "swipe_label_color_light_" + i, "#FF000000");
        addDialogColorBlock(linearLayout2, context, "swipe_label_color_dark_" + i, "#F2FFFFFF");
        EditText editText6 = new EditText(context);
        editText6.setTextSize(12.0f);
        editText6.setSingleLine(true);
        String configValue6 = SwipeManager.getConfigValue("swipe_symbol_" + i);
        if (!configValue6.equals("none")) {
            editText6.setText(configValue6);
        }
        tbLabel(linearLayout, context, "自定义上滑符号");
        styleField(editText6);
        linearLayout.addView(editText6);
        EditText editText7 = new EditText(context);
        editText7.setTextSize(12.0f);
        editText7.setSingleLine(true);
        String configValue7 = SwipeManager.getConfigValue("swipe_symbol_display_" + i);
        if (!configValue7.equals("none")) {
            editText7.setText(configValue7);
        }
        tbLabel(linearLayout, context, "自定义上滑显示");
        styleField(editText7);
        linearLayout.addView(editText7);
        tbLabel(linearLayout, context, "上滑符号字号");
        EditText editText8 = new EditText(context);
        editText8.setTextSize(12.0f);
        editText8.setSingleLine(true);
        styleField(editText8);
        String configValue8 = SwipeManager.getConfigValue("swipe_symbol_size_" + i);
        if (!configValue8.equals("none")) {
            editText8.setText(configValue8);
        }
        editText8.addTextChangedListener(new ConfigTextWatcher("swipe_symbol_size_" + i));
        linearLayout.addView(editText8);
        EditText editText9 = new EditText(context);
        editText9.setTextSize(12.0f);
        editText9.setSingleLine(true);
        String configValue9 = SwipeManager.getConfigValue("swipe_symbol_offset_x_" + i);
        if (!configValue9.equals("none")) {
            editText9.setText(configValue9);
        }
        tbLabel(linearLayout, context, "上滑符号水平偏移（正右负左）");
        styleField(editText9);
        linearLayout.addView(editText9);
        EditText editText10 = new EditText(context);
        editText10.setTextSize(12.0f);
        editText10.setSingleLine(true);
        String configValue10 = SwipeManager.getConfigValue("swipe_symbol_offset_y_" + i);
        if (!configValue10.equals("none")) {
            editText10.setText(configValue10);
        }
        tbLabel(linearLayout, context, "上滑符号垂直偏移（正下负上）");
        styleField(editText10);
        linearLayout.addView(editText10);
        tbLabel(linearLayout, context, "上滑符号颜色");
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout3.setGravity(Gravity.CENTER_VERTICAL);
        int i4 = (int) (context.getResources().getDisplayMetrics().density * 10.0f);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.bottomMargin = i4;
        linearLayout.addView(linearLayout3, layoutParams2);
        addDialogColorBlock(linearLayout3, context, "swipe_symbol_color_light_" + i, "#FF000000");
        addDialogColorBlock(linearLayout3, context, "swipe_symbol_color_dark_" + i, "#F2FFFFFF");
        ScrollView scrollView = new ScrollView(context);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        scrollView.addView(linearLayout);
        builder.setView(scrollView);
        builder.setPositiveButton("确定", new KeyConfigSaveClick(i, spinner, editText2, editText6, textView, editText7, editText9, editText10));
        builder.setNegativeButton("清除", (DialogInterface.OnClickListener) null);
        builder.setNeutralButton("取消", (DialogInterface.OnClickListener) null);
        AlertDialog alertDialogShow = builder.show();
        alertDialogShow.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(new KeyConfigClearClick(i, textView, alertDialogShow));
    }

    private static String specDef(String str) {
        int iIndexOf = str.indexOf(35);
        return iIndexOf >= 0 ? str.substring(iIndexOf) : "#FF000000";
    }

    private static String specKey(String str) {
        int iIndexOf = str.indexOf(35);
        return iIndexOf >= 0 ? str.substring(0, iIndexOf) : str;
    }

    private static void styleBg(View view) {
        int i;
        int i2;
        float f = view.getResources().getDisplayMetrics().density;
        if (ThemeManager.isDarkMode()) {
            i = -14276562;
            i2 = -12960187;
        } else {
            i = -789258;
            i2 = -1775637;
        }
        GradientDrawable gradientDrawable = new GradientDrawable();
        float f2 = 12.0f * f;
        gradientDrawable.setCornerRadius(f2);
        gradientDrawable.setColor(i);
        gradientDrawable.setStroke(1, i2);
        view.setBackground(gradientDrawable);
        int i3 = (int) f2;
        int i4 = (int) (f * 9.0f);
        view.setPadding(i3, i4, i3, i4);
    }

    public static void styleField(View view) {
        styleBg(view);
        float f = view.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = (int) (f * 10.0f);
        view.setLayoutParams(layoutParams);
    }

    public static void tbLabel(LinearLayout linearLayout, Context context, String str) {
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(12.0f);
        textView.setTextColor(-7829368);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.setMargins(0, 8, 0, (int) (context.getResources().getDisplayMetrics().density * 6.0f));
        textView.setLayoutParams(layoutParams);
        linearLayout.addView(textView);
    }

    public static void updateSaturationBackground(SeekBar seekBar, int i) {
        GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{-1, i});
        gradientDrawable.setCornerRadius(10.0f);
        seekBar.setBackground(gradientDrawable);
    }
}
