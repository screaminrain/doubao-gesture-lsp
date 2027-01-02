package work.doubao.gesture;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;

import swipe.SwipeManager;
import swipe.SwipeSettingsUI;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, shadows = SettingsPreviewTest.Preferences.class, qualifiers = "zh-rCN-w392dp-h836dp-xhdpi")
public class SettingsPreviewTest {
    static final Map<String, String> prefs = new HashMap<>();
    @Implements(value = SwipeManager.class, isInAndroidSdk = false)
    public static class Preferences {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String getConfigValue(String key) { return prefs.getOrDefault(key, "none"); }
        @Implementation protected static String getSwipeConfigRaw(String key) { return getConfigValue(key); }
        @Implementation protected static void saveSwipeConfig(String key, String value) {
            if (value.isEmpty() || "none".equals(value)) prefs.remove(key);
            else prefs.put(key, value);
        }
    }

    @Before public void defaults() {
        prefs.clear();
        org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("settings_ui_preferences", 0).edit().clear().commit();
        prefs.put("52", "copyall");
        prefs.put("53", "cutall");
        prefs.put("54", "paste");
        prefs.put("67", "copyall");
        prefs.put("88", "cutall");
        prefs.put("86", "paste");
    }

    @After public void release() { SwipeSettingsUI.clearStaticRefs(); }

    @Test public void launcher() throws Exception {
        Activity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        render(activity, "launcher");
        assertNull(find(activity.findViewById(android.R.id.content), "结束豆包输入法"));
    }

    /** Draw both real view trees in one pass for the design review. */
    @Test public void overview() throws Exception {
        Activity launcher = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(host);
        pair(launcher, host, "overview");
        Activity expanded = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(expanded);
        View root = expanded.findViewById(android.R.id.content);
        click(find(root, "按键配置"));
        click(find(root, "26 键"));
        pair(host, expanded, "review");
    }

    private static void pair(Activity first, Activity second, String name) throws Exception {
        int width = 784, height = 1580, gap = 48;
        Bitmap out = Bitmap.createBitmap(2 * width + gap * 3, height + 2 * gap, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(0xffd9e2f2);
        canvas.translate(gap, gap);
        for (Activity activity : new Activity[]{first, second}) {
            ViewGroup root = activity.findViewById(android.R.id.content);
            View page = root.getChildAt(0);
            layout(page, width, height);
            Paint surface = new Paint(Paint.ANTI_ALIAS_FLAG);
            surface.setColor(0xfff4f6fb);
            surface.setShadowLayer(24, 0, 10, 0x20223b75);
            canvas.drawRoundRect(0, 0, width, height, 60, 60, surface);
            canvas.save();
            Path mask = new Path();
            mask.addRoundRect(0, 0, width, height, 60, 60, Path.Direction.CW);
            canvas.clipPath(mask);
            page.draw(canvas);
            canvas.restore();
            canvas.translate(width + gap, 0);
        }
        save(out, name);
    }

    @Test public void settings() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        render(activity, "collapsed");
        assertNull(find(root, "26 键"));
        assertNull(find(root, "GHI"));
        click(find(root, "按键配置"));
        render(activity, "settings");
        assertTrue(find(root, "GHI").isShown());
        click(find(root, "26 键"));
        render(activity, "letters");
        assertTrue(find(root, "Q").isShown());
        assertFalse(find(root, "GHI").isShown());
        click(find(root, "按键配置"));
        assertFalse(find(root, "Q").isShown());
        assertFalse(find(root, "26 键").isShown());
        click(find(root, "按键配置"));
        assertTrue(find(root, "26 键").isSelected());
        assertTrue(find(root, "Q").isShown());
        click(find(root, "9 键"));
        assertTrue(find(root, "GHI").isShown());
        View dialog = openKey(root, "GHI");
        renderEditor(activity, "editor-nine", null);
        click(find(dialog, "取消"));
        idle();
        assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }

    @Test public void letterDialogKeepsKeyboardInPlaceAndDiscardsBackPress() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(find(root, "按键配置"));
        click(find(root, "26 键"));
        idle();
        ScrollView page = (ScrollView) root.getChildAt(0);
        int scrollY = page.getScrollY();
        View dialog = openKey(root, "C");
        renderEditor(activity, "editor", null);
        assertEquals(scrollY, page.getScrollY());
        ((EditText) dialog.findViewById(find(dialog, "下滑标签").getLabelFor())).setText("草稿");
        ShadowAlertDialog.getLatestAlertDialog().onBackPressed();
        idle();
        assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        assertFalse(prefs.containsKey("label_67"));
        assertTrue(find(root, "26 键").isSelected());
        assertEquals(scrollY, page.getScrollY());
        dialog = openKey(root, "C");
        assertNull(find(dialog, "草稿"));
        ((EditText) dialog.findViewById(find(dialog, "下滑标签").getLabelFor())).setText("复制");
        click(find(dialog, "保存"));
        idle();
        assertEquals("复制", prefs.get("label_67"));
        assertTrue(find(root, "复制").isShown());
        assertTrue(find(root, "26 键").isSelected());
    }

    @Test public void keyboardLayoutPersistsAcrossSettingsScreens() {
        Activity first = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(first);
        View firstRoot = first.findViewById(android.R.id.content);
        click(find(firstRoot, "按键配置"));
        assertTrue(find(firstRoot, "9 键").isSelected());
        assertFalse(find(firstRoot, "26 键").isSelected());
        assertEquals("nine", uiPrefs(first).getString("keyboard_layout", "nine"));

        click(find(firstRoot, "26 键"));
        assertEquals("letters", uiPrefs(first).getString("keyboard_layout", ""));

        Activity second = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(second);
        View secondRoot = second.findViewById(android.R.id.content);
        assertNull(find(secondRoot, "26 键"));
        click(find(secondRoot, "按键配置"));
        assertTrue(find(secondRoot, "26 键").isSelected());
        assertFalse(find(secondRoot, "9 键").isSelected());
        assertTrue(find(secondRoot, "Q").isShown());
        assertFalse(find(secondRoot, "GHI").isShown());

        click(find(secondRoot, "9 键"));
        assertEquals("nine", uiPrefs(second).getString("keyboard_layout", ""));
        Activity third = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(third);
        View thirdRoot = third.findViewById(android.R.id.content);
        click(find(thirdRoot, "按键配置"));
        assertTrue(find(thirdRoot, "9 键").isSelected());
        assertFalse(find(thirdRoot, "26 键").isSelected());
        assertTrue(find(thirdRoot, "GHI").isShown());

        uiPrefs(third).edit().putString("keyboard_layout", "unexpected").commit();
        Activity invalid = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(invalid);
        View invalidRoot = invalid.findViewById(android.R.id.content);
        click(find(invalidRoot, "按键配置"));
        assertTrue(find(invalidRoot, "9 键").isSelected());
        assertFalse(find(invalidRoot, "26 键").isSelected());
    }

    private static android.content.SharedPreferences uiPrefs(Activity activity) {
        return activity.getApplicationContext().getSharedPreferences("settings_ui_preferences", 0);
    }

    private static View openKey(View root, String key) {
        click(find(root, key));
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        View content = dialog.getWindow().getDecorView();
        assertTrue(find(content, key).isShown());
        assertTrue(find(content, "按键设置").isShown());
        assertTrue(find(content, "保存").isShown());
        assertNull(find(root, "按键设置"));
        assertNull(find(root, "保存"));
        return content;
    }

    @Config(qualifiers = "zh-rCN-w344dp-h720dp-440dpi")
    @Test public void footerStaysOnOneLine() throws Exception {
        for (float fontScale : new float[]{1f, 1.3f, 1.6f, 2f}) {
            Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
            Configuration config = new Configuration(activity.getResources().getConfiguration());
            config.fontScale = fontScale;
            activity.getResources().updateConfiguration(config, activity.getResources().getDisplayMetrics());
            SwipeSettingsUI.createSettingsUI(activity);
            ViewGroup root = activity.findViewById(android.R.id.content);
            click(find(root, "按键配置"));
            click(find(root, "26 键"));
            for (int width : new int[]{320, 344}) {
                float d = activity.getResources().getDisplayMetrics().density;
                View page = root.getChildAt(0);
                layout(page, Math.round(d * width), Math.round(d * 720));
                assertFooter(root);
                for (String text : new String[]{"按键配置", "9 键", "26 键"}) {
                    TextView label = find(root, text);
                    assertEquals(1, label.getLineCount());
                    assertEquals(0, label.getLayout().getEllipsisCount(0));
                    assertTrue(label.getLayout().getLineWidth(0) <= label.getWidth() - label.getPaddingLeft()
                            - label.getPaddingRight() + 1);
                }
            }
            if (fontScale == 1f) renderFrom(activity, "footer", "结束豆包输入法");
        }
    }

    private static void assertFooter(View root) {
        TextView exit = find(root, "结束豆包输入法");
        if (exit != null) {
            ViewGroup holder = (ViewGroup) exit.getParent();
            assertEquals(holder.getWidth(), exit.getLeft() + exit.getRight(), 1);
            assertEquals(1, exit.getLineCount());
            int[] first = new int[2], second = new int[2];
            find(root, "检查更新").getLocationInWindow(first);
            exit.getLocationInWindow(second);
            assertTrue(second[1] >= first[1] + find(root, "检查更新").getHeight());
        }
        for (String label : new String[]{"检查更新", "GitHub"}) {
            TextView link = find(root, label);
            assertEquals(1, link.getLineCount());
            assertEquals(0, link.getLayout().getEllipsisCount(0));
            int space = link.getWidth() - link.getCompoundPaddingLeft() - link.getCompoundPaddingRight();
            assertTrue(label + " width " + link.getLayout().getLineWidth(0) + " > " + space,
                    link.getLayout().getLineWidth(0) <= space + 1);
        }
    }

    @Config(qualifiers = "zh-rCN-w320dp-h650dp-xhdpi")
    @Test public void smallScreen() throws Exception {
        Activity launcher = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        render(launcher, "small");
        assertFooter(launcher.findViewById(android.R.id.content));
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(find(root, "按键配置"));
        click(find(root, "26 键"));
        render(activity, "small-letters");
        for (String key : new String[]{"Q", "A", "M"}) {
            TextView letter = find(root, key);
            assertTrue(letter.isShown());
            assertTrue(letter.getWidth() > 0 && letter.getHeight() > 0);
        }
        View dialog = openKey(root, "M");
        renderEditor(activity, "small-editor", null);
        click(find(dialog, "取消"));
        idle();
        find(root, "9 键").performClick();
        render(activity, "small-nine");
        assertTrue(find(root, "GHI").getHeight() > 0);
        assertNull(find(root, "空格"));
        assertNotNull(find(root, "@#"));
    }

    @Test public void singleKeyCancelSaveAndClear() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        click(find(root, "按键配置"));
        prefs.put("swipe_open_app_pkg_52", "com.example");
        Map<String, String> original = new HashMap<>(prefs);
        View dialog = openKey(root, "GHI");
        click(find(dialog, "字号、偏移与配色"));
        EditText size = dialog.findViewById(find(dialog, "字号").getLabelFor());
        size.setText("28");
        click(find(dialog, "浅色"));
        assertSame(dialog, ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView());
        renderEditor(activity, "color", "浅色模式颜色");
        click(find(dialog, "默认"));
        assertNull(find(dialog, "应用"));
        click(find(dialog, "取消"));
        idle();
        assertEquals(original, prefs);

        dialog = openKey(root, "GHI");
        ((EditText) dialog.findViewById(find(dialog, "下滑标签").getLabelFor())).setText("全部");
        ((EditText) dialog.findViewById(find(dialog, "输入内容").getLabelFor())).setText("？");
        assertTrue(find(root, "9 键").isSelected());
        assertEquals(original, prefs);
        click(find(dialog, "保存"));
        idle();
        assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        assertEquals("全部", prefs.get("label_52"));
        assertEquals("copyall", prefs.get("52"));
        assertEquals("？", prefs.get("swipe_symbol_52"));
        assertEquals("com.example", prefs.get("swipe_open_app_pkg_52"));
        assertTrue(find(root, "全部").isShown());
        dialog = openKey(root, "GHI");
        click(find(dialog, "清除"));
        assertEquals("全部", prefs.get("label_52"));
        click(find(dialog, "保留"));
        assertEquals("全部", prefs.get("label_52"));
        click(find(dialog, "清除"));
        click(find(dialog, "确认清除"));
        idle();
        assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        assertFalse(prefs.containsKey("52"));
        assertFalse(prefs.containsKey("swipe_open_app_pkg_52"));
        assertFalse(prefs.containsKey("swipe_symbol_52"));
        assertFalse(prefs.containsKey("label_52"));
        assertEquals("paste", prefs.get("54"));
    }

    @Test public void inlineColorControlsKeepGlobalAndKeyChangesSeparate() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        View root = activity.findViewById(android.R.id.content);
        click(find(root, "标签与符号样式"));
        click(find(root, "浅色"));
        EditText global = (EditText) ((ViewGroup) find(root, "浅色模式颜色").getParent()).getChildAt(2);
        global.setText("#5599EE");
        click(find(root, "应用"));
        assertEquals("#5599EE", prefs.get("swipe_label_color_light"));
        click(find(root, "深色"));
        assertNotNull(find(root, "深色模式颜色"));
        click(find(root, "深色"));
        assertNull(find(root, "深色模式颜色"));
        click(find(root, "按键配置"));
        View dialog = openKey(root, "GHI");
        click(find(dialog, "字号、偏移与配色"));
        click(find(dialog, "浅色"));
        ViewGroup picker = (ViewGroup) find(dialog, "浅色模式颜色").getParent();
        EditText key = (EditText) picker.getChildAt(2);
        key.setText("#7788FF");
        click(find(picker, "应用"));
        assertFalse(prefs.containsKey("swipe_label_color_light_52"));
        click(find(dialog, "保存"));
        idle();
        assertEquals("#7788FF", prefs.get("swipe_label_color_light_52"));
        assertEquals("#5599EE", prefs.get("swipe_label_color_light"));
        assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }

    @Test public void switchesAndInlineSections() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        View root = activity.findViewById(android.R.id.content);
        click(find(root, "按键配置"));
        click(find(root, "显示下滑功能标签"));
        assertEquals("true", prefs.get("show_swipe_label"));
        click(find(root, "按键配置"));
        click(find(root, "附加功能"));
        renderFrom(activity, "extras", "附加功能");
        click(find(root, "工具栏显示「文字编辑」"));
        assertEquals("false", prefs.get(swipe.TextEditPanel.CFG_TOOLBAR_ICON));
        click(find(root, "性能诊断"));
        click(find(root, "开始采样"));
        click(find(root, "刷新"));
        click(find(root, "停止采样"));
        click(find(root, "清空"));
        click(find(root, "附加功能"));
        assertFalse(find(root, "开始采样").isShown());
        click(find(root, "标签与符号样式"));
        render(activity, "style");
        assertTrue(find(root, "标签字号").isShown());
        click(find(root, "标签与符号样式"));
        assertFalse(find(root, "标签字号").isShown());
        click(find(root, "备份与恢复"));
        assertTrue(find(root, "备份配置").isShown());
        assertTrue(find(root, "恢复配置").isShown());
        render(activity, "backup");
        click(find(root, "备份与恢复"));
        assertFalse(find(root, "恢复配置").isShown());
        assertNull(ShadowAlertDialog.getLatestAlertDialog());
    }

    private static void idle() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Config(qualifiers = "+night")
    @Test public void dark() throws Exception {
        Activity launcher = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        render(launcher, "launcher-dark");
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SwipeSettingsUI.createSettingsUI(activity);
        click(find(activity.findViewById(android.R.id.content), "按键配置"));
        click(find(activity.findViewById(android.R.id.content), "显示下滑功能标签"));
        render(activity, "settings-dark");
        View dialog = openKey(activity.findViewById(android.R.id.content), "GHI");
        renderEditor(activity, "editor-dark", null);
        click(find(dialog, "取消"));
    }

    private static void click(View v) {
        while (!v.isClickable()) v = (View) v.getParent();
        assertTrue(v.performClick());
    }

    private static TextView find(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); ++i) {
                TextView result = find(parent.getChildAt(i), label);
                if (result != null) return result;
            }
        }
        return null;
    }

    /** Draw the two Android windows together with the dialog's actual dim amount. */
    private static void renderEditor(Activity activity, String name, String anchor) throws Exception {
        ViewGroup root = activity.findViewById(android.R.id.content);
        View page = root.getChildAt(0);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        View decor = dialog.getWindow().getDecorView();
        float d = activity.getResources().getDisplayMetrics().density;
        int width = Math.round(activity.getResources().getConfiguration().screenWidthDp * d);
        int height = Math.round(activity.getResources().getConfiguration().screenHeightDp * d);
        layout(page, width, height);
        int w = dialog.getWindow().getAttributes().width;
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height - Math.round(64 * d), View.MeasureSpec.AT_MOST));
        int h = decor.getMeasuredHeight();
        layout(decor, w, h);
        if (anchor != null) {
            View label = find(decor, anchor);
            View parent = (View) label.getParent();
            while (!(parent instanceof ScrollView)) parent = (View) parent.getParent();
            ScrollView scroll = (ScrollView) parent;
            android.graphics.Rect rect = new android.graphics.Rect();
            label.getDrawingRect(rect);
            scroll.offsetDescendantRectToMyCoords(label, rect);
            scroll.scrollTo(0, rect.top - Math.round(15 * d));
        }
        android.graphics.Rect bounds = new android.graphics.Rect();
        View save = find(decor, "保存");
        save.getDrawingRect(bounds);
        ((ViewGroup) decor).offsetDescendantRectToMyCoords(save, bounds);
        assertTrue(bounds.bottom <= h && bounds.top > 0 && bounds.right <= w);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.save();
        canvas.translate(0, -page.getScrollY());
        page.draw(canvas);
        canvas.restore();
        canvas.drawARGB(Math.round(dialog.getWindow().getAttributes().dimAmount * 255), 0, 0, 0);
        canvas.translate((width - w) / 2f, (height - h) / 2f);
        decor.draw(canvas);
        save(bitmap, name);
    }

    private static void renderFrom(Activity activity, String name, String anchor) throws Exception {
        ViewGroup root = activity.findViewById(android.R.id.content);
        ScrollView page = (ScrollView) root.getChildAt(0);
        float density = activity.getResources().getDisplayMetrics().density;
        int w = Math.round(activity.getResources().getConfiguration().screenWidthDp * density);
        int h = Math.round(activity.getResources().getConfiguration().screenHeightDp * density);
        layout(page, w, h);
        android.graphics.Rect rect = new android.graphics.Rect();
        View text = find(page, anchor);
        text.getDrawingRect(rect);
        page.offsetDescendantRectToMyCoords(text, rect);
        page.scrollTo(0, Math.max(0, rect.top - Math.round(32 * density)));
        render(page, w, h, name);
        assertTrue(rect.top >= page.getScrollY() && rect.bottom <= page.getScrollY() + page.getHeight());
        page.scrollTo(0, 0);
    }

    private static void render(Activity activity, String name) throws Exception {
        ViewGroup root = activity.findViewById(android.R.id.content);
        View view = root.getChildAt(0);
        float density = activity.getResources().getDisplayMetrics().density;
        int w = Math.round(activity.getResources().getConfiguration().screenWidthDp * density);
        int h = Math.round(activity.getResources().getConfiguration().screenHeightDp * density);
        render(view, w, h, name);
    }

    private static void layout(View view, int w, int h) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(230, java.util.concurrent.TimeUnit.MILLISECONDS);
        for (int i = 0; i < 3; i++) {
            view.forceLayout();
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            view.layout(0, 0, w, h);
        }
    }

    private static void render(View view, int w, int h, String name) throws Exception {
        layout(view, w, h);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        // A parent normally applies the child scroll offset before dispatching draw().
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(-view.getScrollX(), -view.getScrollY());
        view.draw(canvas);
        save(bitmap, name);
    }

    private static void save(Bitmap bitmap, String name) throws Exception {
        File dir = new File("build/settings-previews");
        dir.mkdirs();
        try (FileOutputStream stream = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            bitmap.recycle();
        }
    }
}

