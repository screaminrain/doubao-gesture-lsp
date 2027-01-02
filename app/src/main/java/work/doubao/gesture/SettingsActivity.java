package work.doubao.gesture;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import work.doubao.gesture.runtime.RuntimeBootstrap;
import work.doubao.gesture.runtime.SettingsIcon;
import work.doubao.gesture.runtime.SettingsStyle;
import work.doubao.gesture.runtime.UpdateChecker;

/** Module launcher. Gesture preferences live in the IME's settings activity. */
public final class SettingsActivity extends Activity {
    private SettingsStyle ui;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = new SettingsStyle(this);
        LinearLayout page = ui.screen(this, true);
        SwipeBanner banner = new SwipeBanner(this);
        page.addView(banner, ui.block(8));
        LinearLayout copy = ui.stack();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(ui.dp(22), ui.dp(24), ui.dp(14), ui.dp(22));
        copy.setMinimumHeight(ui.dp(168));
        banner.addView(copy, ui.block(0));
        TextView version = newLabel("LSPosed / v" + UpdateChecker.CURRENT_VERSION, 12, Color.WHITE, true);
        version.setLetterSpacing(.04f);
        copy.addView(version);
        TextView title = newLabel("豆包下滑手势", 26, Color.WHITE, true);
        title.setAutoSizeTextTypeUniformWithConfiguration(16, 27, 1, TypedValue.COMPLEX_UNIT_SP);
        copy.addView(title, ui.block(12));
        TextView intro = newLabel("自定义键盘滑动动作", 13, 0xffe7f1ff, false);
        copy.addView(intro, ui.block(7));
        copy.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) -> {
            int reserved = Math.min(ui.dp(158), Math.round((right - left) * 0.39f));
            if (v.getPaddingRight() != reserved) v.setPadding(ui.dp(22), ui.dp(24), reserved, ui.dp(22));
        });
        Button open = ui.button("打开下滑手势设置", false);
        open.setBackground(ui.touch(Color.WHITE, 17));
        open.setTextColor(0xff214dcc);
        open.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        open.setMinHeight(ui.dp(54));
        open.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(12));
        int iconBlue = 0xff325ff2;
        open.setCompoundDrawables(new SettingsIcon(SettingsIcon.Shape.KEYBOARD, iconBlue, ui.dp(23)),
                null, new SettingsIcon(SettingsIcon.Shape.GO, iconBlue, ui.dp(21)), null);
        open.setCompoundDrawablePadding(ui.dp(5));
        open.setOnClickListener(v -> openTargetSettings());
        LinearLayout.LayoutParams lp = ui.block(0);
        lp.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(16));
        banner.addView(open, lp);

        page.addView(compatibilityCard(), ui.block(14));

        LinearLayout guide = ui.card();
        guide.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(19));
        page.addView(guide, ui.block(14));
        guide.addView(ui.text("首次使用", 18, ui.ink, true));
        step(guide, 1, "安装官方豆包输入法", "仅支持 1.5.11.12 和 1.5.13.12。");
        step(guide, 2, "启用模块", "在 LSPosed 中启用「豆包下滑手势」，作用域勾选豆包输入法。");
        step(guide, 3, "重启输入法", "强行停止豆包输入法后重新打开，再点上方按钮配置按键。");
        View spacer = new View(this);
        guide.addView(spacer, new LinearLayout.LayoutParams(-1, ui.dp(18)));
        ui.divider(guide, 0);
        LinearLayout more = ui.row();
        more.addView(SettingsIcon.view(ui, SettingsIcon.Shape.INFO, ui.muted, 17), ui.square(20));
        TextView hint = newLabel("也可从「关于输入法 → 下滑手势」进入。", 12, ui.secondary, false);
        hint.setPadding(ui.dp(8), 0, 0, 0);
        more.addView(hint, ui.flex());
        guide.addView(more, ui.block(14));
        UpdateChecker.addSection(page, this);
    }

    private TextView newLabel(String text, float sp, int color, boolean bold) {
        TextView t = ui.text(text, sp, color, bold);
        t.setSingleLine(true);
        t.setHorizontallyScrolling(false);
        t.setEllipsize(null);
        return t;
    }

    /** C1 compatibility card: two supported official builds plus the installed host status. */
    View compatibilityCard() {
        Long installedCode = null;
        String installedName = null;
        try {
            PackageInfo info = getPackageManager().getPackageInfo(RuntimeBootstrap.TARGET_PACKAGE, 0);
            installedCode = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : (long) info.versionCode;
            installedName = info.versionName;
        } catch (Throwable ignored) {
        }
        return buildCompatibilityCard(installedCode, installedName);
    }

    View buildCompatibilityCard(Long installedCode, String installedName) {
        LinearLayout card = ui.stack();
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                ui.dark ? new int[]{0xff1d3054, 0xff1a2336} : new int[]{0xffe6efff, 0xfff4f8ff});
        bg.setCornerRadius(ui.dp(20));
        bg.setStroke(ui.dp(1), ui.dark ? 0xff2e4778 : 0xffd2e2ff);
        card.setBackground(bg);
        card.setPadding(ui.dp(17), ui.dp(16), ui.dp(17), ui.dp(15));

        LinearLayout row = ui.row();
        LinearLayout badge = ui.stack();
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(ui.round(SettingsStyle.BLUE, 14));
        badge.addView(SettingsIcon.view(ui, SettingsIcon.Shape.KEYBOARD, Color.WHITE, 21), ui.square(22));
        row.addView(badge, ui.square(38));

        LinearLayout mid = ui.stack();
        mid.addView(newLabel("适配豆包输入法", 15, ui.ink, true), ui.block(0));
        mid.addView(newLabel("仅官方原版 · 不支持 1.5.10", 11.5f, ui.secondary, false), ui.block(4));
        LinearLayout.LayoutParams mlp = ui.flex();
        mlp.leftMargin = ui.dp(12);
        row.addView(mid, mlp);
        card.addView(row, ui.block(0));

        LinearLayout versions = ui.row();
        String[] vFull = {"1.5.11.12", "1.5.13.12"};
        String[] vCode = {"100511012", "100513012"};
        for (int i = 0; i < 2; i++) {
            LinearLayout cell = ui.stack();
            GradientDrawable cellBg = ui.round(ui.dark ? 0xff243863 : 0xffffffff, 13);
            cellBg.setStroke(ui.dp(1), ui.dark ? 0xff4266ab : 0xffc3d6ff);
            cell.setBackground(cellBg);
            cell.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
            LinearLayout vRow = ui.row();
            vRow.addView(newLabel(vFull[i], 15, ui.accent, true), ui.flex());
            vRow.addView(newLabel("build 12", 10, ui.secondary, false));
            cell.addView(vRow, ui.block(0));
            cell.addView(newLabel("code " + vCode[i], 10.5f, ui.secondary, false), ui.block(3));
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i == 1) cellLp.leftMargin = ui.dp(9);
            versions.addView(cell, cellLp);
        }
        card.addView(versions, ui.block(11));

        LinearLayout status = ui.row();
        boolean ok = installedCode != null && RuntimeBootstrap.isSupportedVersionCode(installedCode);
        int okFg = ui.dark ? 0xff5fd391 : 0xff188a48;
        int warnFg = ui.dark ? 0xffffb47a : 0xffc46a12;
        int fg = ok ? okFg : warnFg;
        status.addView(SettingsIcon.view(ui, ok ? SettingsIcon.Shape.CHECK : SettingsIcon.Shape.WARN, fg, 16),
                ui.square(18));
        String msg;
        if (installedCode == null) {
            msg = "未检测到豆包输入法 · 请安装支持的官方版本";
        } else if (ok) {
            msg = "本机：" + exactVersion(installedCode, installedName) + "（code " + installedCode + "）· 已适配";
        } else {
            String shown = installedName == null || installedName.isEmpty()
                    ? String.valueOf(installedCode) : installedName;
            msg = "本机：" + shown + " · 不支持，请升级到上述版本";
        }
        TextView statusText = newLabel(msg, 11.5f, fg, true);
        fitSingleLine(statusText, 11.5f, 8.5f);
        LinearLayout.LayoutParams slp = ui.flex();
        slp.leftMargin = ui.dp(7);
        status.addView(statusText, slp);
        card.addView(status, ui.block(12));
        return card;
    }

    private static String exactVersion(long code, String fallbackName) {
        if (code == RuntimeBootstrap.VERSION_CODE_1_5_11_12) return "1.5.11.12";
        if (code == RuntimeBootstrap.VERSION_CODE_1_5_13_12) return "1.5.13.12";
        return fallbackName == null ? String.valueOf(code) : fallbackName;
    }

    static void fitSingleLine(TextView view, float maxSp, float minSp) {
        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) fitSingleLineNow(view, maxSp, minSp);
        });
        view.post(() -> fitSingleLineNow(view, maxSp, minSp));
    }

    private static void fitSingleLineNow(TextView view, float maxSp, float minSp) {
        int available = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
        if (available <= 0) return;
        float density = view.getResources().getDisplayMetrics().scaledDensity;
        float size = maxSp;
        while (size > minSp) {
            view.getPaint().setTextSize(size * density);
            if (view.getPaint().measureText(view.getText().toString()) <= available) break;
            size -= 0.25f;
        }
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    }

    private void step(LinearLayout card, int index, String title, String detail) {
        LinearLayout row = ui.row();
        row.setGravity(Gravity.TOP);
        TextView number = ui.text(Integer.toString(index), 14, ui.accent, true);
        number.setGravity(Gravity.CENTER);
        number.setBackground(ui.round(ui.tint, 15));
        row.addView(number, ui.square(29));
        LinearLayout textCol = ui.stack();
        textCol.setPadding(ui.dp(13), ui.dp(3), 0, 0);
        textCol.addView(ui.text(title, 15, ui.ink, true));
        TextView body = ui.text(detail, 13, ui.secondary, false);
        body.setLineSpacing(ui.dp(3), 1f);
        textCol.addView(body, ui.block(5));
        row.addView(textCol, ui.flex());
        card.addView(row, ui.block(18));
    }

    private void openTargetSettings() {
        try {
            Intent intent = new Intent();
            intent.setClassName(RuntimeBootstrap.TARGET_PACKAGE, RuntimeBootstrap.SETTINGS_ACTIVITY);
            intent.putExtra(RuntimeBootstrap.EXTRA_OPEN, true);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable error) {
            Toast.makeText(this, "无法打开豆包输入法设置，请确认已安装 1.5.11.12 或 1.5.13.12 官方版并启用模块。",
                    Toast.LENGTH_LONG).show();
        }
    }
}
