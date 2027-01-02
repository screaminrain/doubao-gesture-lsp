package work.doubao.gesture.runtime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Framework-only controls shared with swipe.dex. The IME cannot resolve module resource IDs. */
public final class SettingsStyle {
    public final Context context;
    public final boolean dark;
    public final int page, surface, ink, secondary, muted, accent, tint, line, field, danger;
    public static final int BLUE = 0xff325ff2;

    public SettingsStyle(Context context) {
        this.context = context;
        dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        page = dark ? 0xff10131c : 0xfff4f6fb;
        surface = dark ? 0xff1c2130 : Color.WHITE;
        ink = dark ? 0xfff1f4fe : 0xff141f38;
        secondary = dark ? 0xffb1bdd6 : 0xff53627d;
        muted = dark ? 0xff9aa8c2 : 0xff687790;
        accent = dark ? 0xff93b6ff : 0xff2c58d9;
        tint = dark ? 0xff283c64 : 0xffe8efff;
        line = dark ? 0xff313a4d : 0xffe9edf5;
        field = dark ? 0xff262e40 : 0xfff2f5fa;
        danger = dark ? 0xffffa09c : 0xffc3353c;
    }

    public int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public LinearLayout.LayoutParams block(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topDp);
        return lp;
    }

    public LinearLayout.LayoutParams square(int size) {
        return new LinearLayout.LayoutParams(dp(size), dp(size));
    }

    public LinearLayout.LayoutParams flex() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    public LinearLayout stack() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    public LinearLayout row() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setBaselineAligned(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    public TextView text(String label, float sp, int color, boolean bold) {
        TextView v = new TextView(context);
        v.setText(label);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        v.setLineSpacing(dp(2), 1f);
        return v;
    }

    public GradientDrawable round(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    public RippleDrawable touch(int color, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x25ffffff : 0x1f295fe9),
                round(color, radius), round(Color.WHITE, radius));
    }

    public LinearLayout card() {
        LinearLayout v = stack();
        v.setBackground(round(surface, 22));
        v.setClipToOutline(true);
        return v;
    }

    public void divider(LinearLayout group, int inset) {
        View lineView = new View(context);
        lineView.setBackgroundColor(line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.5f)));
        lp.setMargins(dp(inset), 0, dp(16), 0);
        group.addView(lineView, lp);
    }

    public Button button(String label, boolean primary) {
        Button v = new Button(context);
        v.setAllCaps(false);
        v.setText(label);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        v.setTextColor(primary ? Color.WHITE : accent);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setLetterSpacing(0);
        v.setStateListAnimator(null);
        v.setBackgroundTintList(null);
        v.setBackground(touch(primary ? BLUE : tint, 14));
        v.setMinWidth(0);
        v.setMinimumWidth(0);
        v.setMinHeight(dp(48));
        v.setMinimumHeight(dp(48));
        v.setPadding(dp(10), dp(8), dp(10), dp(8));
        return v;
    }

    public void styleInput(EditText input) {
        input.setTextColor(ink);
        input.setHintTextColor(muted);
        input.setHighlightColor(dark ? 0x706999ff : 0x446998ff);
        input.setBackgroundTintList(null);
        android.graphics.drawable.StateListDrawable state = new android.graphics.drawable.StateListDrawable();
        GradientDrawable active = round(field, 12);
        active.setStroke(dp(1), accent);
        state.addState(new int[]{android.R.attr.state_focused}, active);
        state.addState(new int[0], round(field, 12));
        input.setBackground(state);
        input.setPadding(dp(12), dp(9), dp(12), dp(9));
        input.setMinimumHeight(dp(46));
    }

    public android.widget.Spinner picker(String[] labels, int selected) {
        android.widget.Spinner spinner = new android.widget.Spinner(context, android.widget.Spinner.MODE_DROPDOWN);
        spinner.setBackground(touch(field, 12));
        spinner.setPopupBackgroundDrawable(round(surface, 14));
        spinner.setMinimumHeight(dp(48));
        spinner.setAdapter(new android.widget.ArrayAdapter<String>(context,
                android.R.layout.simple_spinner_item, labels) {
            @Override public View getView(int position, View recycled, android.view.ViewGroup parent) {
                TextView label = text(getItem(position), 15, ink, false);
                label.setPadding(dp(12), dp(10), dp(12), dp(10));
                SettingsIcon arrow = new SettingsIcon(SettingsIcon.Shape.NEXT, muted, dp(16));
                label.setCompoundDrawables(null, null, arrow, null);
                label.setCompoundDrawablePadding(dp(6));
                return label;
            }

            @Override public View getDropDownView(int position, View recycled, android.view.ViewGroup parent) {
                TextView label = text(getItem(position), 15, ink, false);
                label.setPadding(dp(14), dp(10), dp(14), dp(10));
                label.setMinHeight(dp(48));
                if (spinner.getSelectedItemPosition() == position) {
                    label.setTextColor(accent);
                    label.setBackground(round(tint, 10));
                }
                return label;
            }
        });
        spinner.setSelection(selected, false);
        return spinner;
    }

    public AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(context, dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    public AlertDialog show(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        decorate(dialog);
        return dialog;
    }

    public void decorate(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(round(surface, 24));
            int width = context.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(dp(500), width - dp(32)), -2);
            window.setDimAmount(0.38f);
        }
        for (int which : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button b = dialog.getButton(which);
            if (b != null) b.setTextColor(which == AlertDialog.BUTTON_POSITIVE ? accent : secondary);
        }
    }

    /** Return a centered, inset-safe scrolling column even on edge-to-edge Android 15+ windows. */
    public LinearLayout screen(Activity activity, boolean hero) {
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Build.VERSION.SDK_INT >= 30 ? Color.TRANSPARENT : page);
        window.setNavigationBarColor(Build.VERSION.SDK_INT >= 30 ? Color.TRANSPARENT : page);
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
        View decor = window.getDecorView();
        int lightBars = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility((decor.getSystemUiVisibility() & ~lightBars) | (dark ? 0 : lightBars));
        ScrollView scroll = new ScrollView(context);
        if (Build.VERSION.SDK_INT >= 29) scroll.setForceDarkAllowed(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        GradientDrawable wash = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{dark ? 0xff192441 : hero ? 0xffe1ecff : 0xffe6eeff, page, page});
        scroll.setBackground(wash);
        LinearLayout content = stack();
        content.setFocusableInTouchMode(true);
        content.setPadding(dp(20), dp(12), dp(20), dp(20));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        scroll.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int usable = r - l - v.getPaddingLeft() - v.getPaddingRight();
            int pad = Math.max(dp(usable < dp(350) ? 14 : 20), (usable - dp(540)) / 2);
            if (content.getPaddingLeft() != pad) content.setPadding(pad, dp(12), pad, dp(20));
        });
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        activity.setContentView(scroll);
        scroll.requestApplyInsets();
        return content;
    }
}
