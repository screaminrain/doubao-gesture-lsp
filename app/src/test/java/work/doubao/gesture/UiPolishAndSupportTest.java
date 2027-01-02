package work.doubao.gesture;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

import swipe.SwipeSettingsUI;
import work.doubao.gesture.runtime.RuntimeBootstrap;
import work.doubao.gesture.runtime.SettingsStyle;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, shadows = SettingsPreviewTest.Preferences.class, qualifiers = "zh-rCN-w360dp-h780dp-xhdpi")
public class UiPolishAndSupportTest {
    @Before public void reset() throws Exception {
        SettingsPreviewTest.prefs.clear();
        SettingsPreviewTest.prefs.put("53", "cutall");
        SettingsPreviewTest.prefs.put("54", "paste");
        SettingsPreviewTest.prefs.put("52", "copyall");
        SettingsPreviewTest.prefs.put("67", "copyall");
        SettingsPreviewTest.prefs.put("88", "cutall");
        SettingsPreviewTest.prefs.put("86", "paste");
        SettingsPreviewTest.prefs.put("67", "copyall");
        SettingsPreviewTest.prefs.put("88", "cutall");
        SettingsPreviewTest.prefs.put("86", "paste");
        RuntimeEnvironment.getApplication()
                .getSharedPreferences("settings_ui_preferences", 0).edit().clear().commit();
        resetBootstrapStarted(false);
    }

    @After public void clean() throws Exception {
        SwipeSettingsUI.clearStaticRefs();
        resetBootstrapStarted(false);
    }

    private static void resetBootstrapStarted(boolean value) throws Exception {
        Field f = RuntimeBootstrap.class.getDeclaredField("started");
        f.setAccessible(true);
        f.setBoolean(null, value);
    }

    @Test public void supportedVersionCodesAreExact() {
        assertTrue(RuntimeBootstrap.isSupportedVersionCode(100511012L));
        assertTrue(RuntimeBootstrap.isSupportedVersionCode(100513012L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(100510008L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(100510000L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(100511000L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(100512000L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(100514000L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(0L));
        assertFalse(RuntimeBootstrap.isSupportedVersionCode(-1L));
    }

    @Test public void runtimeSkipsAllHooksOnUnsupportedHostBuild() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        PackageInfo info = new PackageInfo();
        info.packageName = RuntimeBootstrap.TARGET_PACKAGE;
        info.versionName = "1.5.10";
        info.versionCode = 100510008;
        info.setLongVersionCode(100510008L);
        Shadows.shadowOf(app.getPackageManager()).installPackage(info);

        // A bogus class loader would explode on Class.forName if any hook path were entered.
        ClassLoader rejecting = new ClassLoader(null) {
            @Override public Class<?> loadClass(String name) throws ClassNotFoundException {
                throw new AssertionError("must not touch host classes on unsupported build: " + name);
            }
        };
        RuntimeBootstrap.start(rejecting, app);
        assertFalse(startedField());
        RuntimeBootstrap.start(app.getClassLoader(), app);
        assertFalse(startedField());
    }

    private static boolean startedField() throws Exception {
        Field f = RuntimeBootstrap.class.getDeclaredField("started");
        f.setAccessible(true);
        return f.getBoolean(null);
    }

    @Test public void legacyDexAndLegacyHooksAreRemoved() throws Exception {
        InputStream legacy = getClass().getResourceAsStream("/swipe_1_5_10.dex");
        assertNull("1.5.10 compatibility dex must not ship", legacy);
        try {
            RuntimeBootstrap.class.getDeclaredField("mHandleSwipe");
            fail("mHandleSwipe should be removed");
        } catch (NoSuchFieldException expected) {}
        try {
            RuntimeBootstrap.class.getDeclaredField("mMoveStep");
            fail("mMoveStep should be removed");
        } catch (NoSuchFieldException expected) {}
    }

    @Test public void c1CardShowsExactVersionsAndRealHostStatus() {
        SettingsActivity launcher = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        ViewGroup root = launcher.findViewById(android.R.id.content);
        assertTrue(contains(root, "适配豆包输入法"));
        assertTrue(contains(root, "1.5.11.12"));
        assertTrue(contains(root, "1.5.13.12"));
        assertTrue(contains(root, "code 100511012"));
        assertTrue(contains(root, "code 100513012"));
        assertTrue(contains(root, "仅官方原版 · 不支持 1.5.10"));
        assertTrue(contains(root, "仅支持 1.5.11.12 和 1.5.13.12。"));

        View ok = launcher.buildCompatibilityCard(100513012L, "1.5.13");
        assertTrue(contains(ok, "本机：1.5.13.12（code 100513012）· 已适配"));

        View warn = launcher.buildCompatibilityCard(100510008L, "1.5.10");
        assertTrue(contains(warn, "本机：1.5.10 · 不支持，请升级到上述版本"));

        View oldBuild = launcher.buildCompatibilityCard(100511000L, "1.5.11");
        assertTrue(contains(oldBuild, "本机：1.5.11 · 不支持，请升级到上述版本"));

        View missing = launcher.buildCompatibilityCard(null, null);
        assertTrue(contains(missing, "未检测到豆包输入法 · 请安装支持的官方版本"));
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
    public void c1CardNeverTruncatesEvenAtLargeFont() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Configuration config = new Configuration(activity.getResources().getConfiguration());
        config.fontScale = 1.5f;
        activity.getResources().updateConfiguration(config, activity.getResources().getDisplayMetrics());
        SettingsActivity launcher = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View card = launcher.buildCompatibilityCard(100513012L, "1.5.13");
        activity.setContentView(card);
        measureExact(activity.findViewById(android.R.id.content), 320, 640);
        for (String label : new String[]{"1.5.11.12", "code 100511012", "1.5.13.12", "code 100513012",
                "仅官方原版 · 不支持 1.5.10"}) {
            TextView tv = text(card, label);
            assertNotNull(label, tv);
            assertEquals(label, 1, tv.getLineCount());
            assertNull(tv.getEllipsize());
        }
        TextView status = findStartingWith(card, "本机：");
        assertNotNull(status);
        assertEquals(1, status.getLineCount());
        assertNull(status.getEllipsize());
        assertTrue(status.getWidth() > 0);
        assertTrue(status.getPaint().measureText(status.getText().toString())
                <= status.getWidth() - status.getPaddingLeft() - status.getPaddingRight() + 4);
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    public void keyDialogKeepsFooterInsideWindowAndSoftKeyboard() throws Exception {
        assertHostDialog(1.0f);
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    public void keyDialogSurvivesLargeFontAndImeInsets() throws Exception {
        assertHostDialog(1.5f);
        // Simulate soft keyboard occupying bottom 45% of a 568dp screen.
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Configuration cfg = new Configuration(activity.getResources().getConfiguration());
        cfg.fontScale = 1.5f;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(findExact(root, "按键配置"));
        click(findExact(root, "GHI"));
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        View decor = dialog.getWindow().getDecorView();
        float d = activity.getResources().getDisplayMetrics().density;
        int w = Math.round(320 * d), h = Math.round(568 * d);
        int imePx = Math.round(260 * d);
        layout(decor, w, h - imePx);
        WindowInsets insets = new WindowInsets.Builder()
                .setInsets(android.view.WindowInsets.Type.ime(),
                        android.graphics.Insets.of(0, 0, 0, imePx))
                .build();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        decor.dispatchApplyWindowInsets(insets);
        layout(decor, w, h - imePx);
        idleMain();
        assertDialogButtonsInside(decor, w, h - imePx);
        click(findExact(decor, "取消"));
    }

    private static void assertHostDialog(float fontScale) {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Configuration cfg = new Configuration(activity.getResources().getConfiguration());
        cfg.fontScale = fontScale;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(findExact(root, "按键配置"));
        click(findExact(root, "GHI"));
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        View decor = dialog.getWindow().getDecorView();
        float d = activity.getResources().getDisplayMetrics().density;
        int w = Math.round(320 * d), h = Math.round(568 * d);
        int attrW = dialog.getWindow().getAttributes().width;
        assertTrue(attrW > 0 && attrW <= w);
        layout(decor, w, h);
        idleMain();
        assertDialogButtonsInside(decor, w, h);
        click(findExact(decor, "取消"));
    }

    private static void assertDialogButtonsInside(View decor, int winW, int availH) {
        Rect r = new Rect();
        for (String label : new String[]{"清除", "取消", "保存"}) {
            View b = findExact(decor, label);
            assertNotNull(label, b);
            assertTrue(label + " shown", b.isShown());
            boundsInWindow(b, r);
            assertTrue(label + " bottom " + r.bottom + " > " + availH, r.bottom <= availH + 2);
            assertTrue(label + " top " + r.top + " >= 0", r.top >= -1);
        }
        View save = findExact(decor, "保存");

    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    public void colorPickerTypedHexUpdatesHsvAndSurvivesSliderDrag() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(findExact(root, "按键配置"));
        click(findExact(root, "GHI"));
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        View decor = dialog.getWindow().getDecorView();
        click(findExact(decor, "字号、偏移与配色"));
        click(findExact(decor, "浅色"));

        EditText hex = null;
        SeekBar hue = null, saturation = null;
        int inputIndex = -1;
        LinearLayout body = (LinearLayout) findExact(decor, "浅色模式颜色").getParent();
        for (int i = 0; i < body.getChildCount(); i++) {
            View c = body.getChildAt(i);
            if (c instanceof EditText && inputIndex < 0) { inputIndex = i; hex = (EditText) c; }
            if (c instanceof ViewGroup) {
                ViewGroup row = (ViewGroup) c;
                for (int j = 0; j < row.getChildCount(); j++) {
                    if (row.getChildAt(j) instanceof SeekBar) {
                        SeekBar sb = (SeekBar) row.getChildAt(j);
                        String desc = String.valueOf(sb.getContentDescription());
                        if ("色相".equals(desc)) hue = sb;
                        if ("饱和度".equals(desc)) saturation = sb;
                    }
                }
            }
        }
        assertNotNull(hex);
        assertNotNull(hue);
        assertNotNull(saturation);

        hex.setText("#FF0000");
        assertFalse(hex.getText().toString().startsWith("monet:"));
        int progressBefore = saturation.getProgress();
        assertTrue("typed red should update saturation to 100, was " + progressBefore, progressBefore >= 99);

        // Now simulate dragging saturation slider: color must shift from typed red, not old blue.
        setSliderByUser(saturation, 50);
        String updated = hex.getText().toString();
        int parsed = android.graphics.Color.parseColor(updated);
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(parsed, hsv);
        assertTrue("typed red hue (~0 deg) lost after slider drag: " + updated, hsv[0] < 5f || hsv[0] > 355f);

        // Monet buttons must not wrap to two lines.
        for (String label : new String[]{"颜色组·强调色1", "亮度·100"}) {
            TextView b = text(decor, label);
            assertNotNull(label, b);
            layout(decor, Math.round(320 * 3f), Math.round(900 * 3f));
            assertEquals(label, 1, b.getLineCount());
        }
        click(findExact(decor, "取消"));
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    public void keyCapsLabelsStaySingleLineAtLargeFont() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Configuration cfg = new Configuration(activity.getResources().getConfiguration());
        cfg.fontScale = 1.5f;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(findExact(root, "按键配置"));
        click(findExact(root, "26 键"));
        idleMain();
        measureExact(root, Math.round(320 * 3f), Math.round(900 * 3f));
        idleMain();
        for (String label : new String[]{"全剪切", "全复制", "粘贴"}) {
            TextView tv = findVisible(root, label);
            assertNotNull(label, tv);
            assertTrue(label + " visible", tv.isShown());
            assertEquals(label, 1, tv.getLineCount());
            assertNull(tv.getEllipsize());
            float needed = tv.getPaint().measureText(label);
            assertTrue(label + " textWidth=" + needed + " > viewW=" + (tv.getWidth() - tv.getPaddingLeft() - tv.getPaddingRight()),
                    needed <= tv.getWidth() - tv.getPaddingLeft() - tv.getPaddingRight() + 2);
        }
        // Nine-key panel is a clean 3x3 without the non-functional space key.
        click(findExact(root, "9 键"));
        measureExact(root, Math.round(320 * 3f), Math.round(900 * 3f));
        assertNull(findExact(root, "空格"));
        for (String k : new String[]{"@#", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ"}) {
            assertNotNull(k, findExact(root, k));
        }
    }

    private static void setSliderByUser(SeekBar bar, int value) throws Exception {
        java.lang.reflect.Method m = android.widget.ProgressBar.class.getMethod("setProgress", int.class, boolean.class);
        m.setAccessible(true);
        m.invoke(bar, value, true);
    }

    private static void layout(View v, int w, int h) {
        for (int i = 0; i < 3; i++) {
            v.forceLayout();
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        }
        idleMain();
    }

    private static void measureExact(View v, int w, int h) { layout(v, w, h); }

    private static void boundsInWindow(View v, Rect out) {
        int[] pos = new int[2];
        v.getLocationInWindow(pos);
        out.set(pos[0], pos[1], pos[0] + v.getWidth(), pos[1] + v.getHeight());
    }

    private static void idleMain() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(250, TimeUnit.MILLISECONDS);
    }

    private static void click(View v) {
        assertNotNull(v);
        View cur = v;
        while (cur != null && !cur.isClickable() && cur.getParent() instanceof View) cur = (View) cur.getParent();
        assertNotNull(cur);
        assertTrue(cur.performClick());
        idleMain();
    }

    private static boolean contains(View v, String text) {
        return findExact(v, text) != null || containsExactLabel(v, text);
    }

    private static boolean containsExactLabel(View v, String s) { return findExact(v, s) != null; }

    private static TextView text(View root, String label) { return findExact(root, label); }

    private static TextView findVisible(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findVisible(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findExact(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findExact(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findStartingWith(View view, String prefix) {
        if (view instanceof TextView && ((TextView) view).getText() != null
                && ((TextView) view).getText().toString().startsWith(prefix)) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findStartingWith(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }
}
