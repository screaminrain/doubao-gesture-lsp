package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import swipe.TextEditPanel;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, shadows = {
        TextEditPanelLayoutTest.ShadowThemeManager.class,
        TextEditPanelLayoutTest.ShadowKeyboardJni.class})
public class TextEditPanelLayoutTest {
    private static boolean darkMode = false;
    private static Object fakeService;

    @Implements(className = "com.bytedance.android.doubaoime.KeyboardJni", isInAndroidSdk = false)
    public static class ShadowKeyboardJni {
        @Implementation
        protected static void __staticInitializer__() {
        }

        @Implementation
        protected static Object getService() {
            return fakeService;
        }
    }

    @Test
    public void drawingHelpersReuseObjectsAndRefreshThemeWithoutChangingRepeatedFrames() throws Exception {
        Context context = org.robolectric.RuntimeEnvironment.getApplication();
        Field selection = TextEditPanel.class.getDeclaredField("selectMode");
        selection.setAccessible(true);
        boolean previousSelection = selection.getBoolean(null);
        boolean previousDark = darkMode;
        try {
            selection.setBoolean(null, false);
            for (String name : new String[]{"IndicatorView", "PadDiscView", "SelectCircleView"}) {
                Class<?> type = Class.forName("swipe.TextEditPanel$" + name);
                java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor(Context.class);
                constructor.setAccessible(true);
                View view = (View) constructor.newInstance(context);
                view.layout(0, 0, 80, 80);
                String[] fields = "IndicatorView".equals(name)
                        ? new String[]{"fill", "stroke", "path"} : new String[]{"fill"};
                Object[] cached = new Object[fields.length];
                for (int i = 0; i < fields.length; i++) {
                    Field field = type.getDeclaredField(fields[i]);
                    field.setAccessible(true);
                    cached[i] = field.get(view);
                    assertNotNull(cached[i]);
                    assertTrue(java.lang.reflect.Modifier.isFinal(field.getModifiers()));
                }
                darkMode = false;
                Bitmap first = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888);
                Bitmap repeated = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888);
                Bitmap night = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888);
                try {
                    view.draw(new Canvas(first));
                    view.draw(new Canvas(repeated));
                    assertTrue(name + " repeats the same geometry", first.sameAs(repeated));
                    darkMode = true;
                    view.draw(new Canvas(night));
                    assertFalse(name + " refreshes theme colors", first.sameAs(night));
                    for (int i = 0; i < fields.length; i++) {
                        Field field = type.getDeclaredField(fields[i]);
                        field.setAccessible(true);
                        assertSame(cached[i], field.get(view));
                    }
                } finally {
                    first.recycle();
                    repeated.recycle();
                    night.recycle();
                }
            }
        } finally {
            selection.setBoolean(null, previousSelection);
            darkMode = previousDark;
        }
    }

    @Test
    public void orientationResolutionPrefersScreenDpAndServiceConfigOverStaleContext() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Method fromCfg = TextEditPanel.class.getDeclaredMethod(
                "orientationFromConfig", android.content.res.Configuration.class);
        fromCfg.setAccessible(true);
        Method fromWm = TextEditPanel.class.getDeclaredMethod(
                "orientationFromWindowManager", View.class, Context.class);
        fromWm.setAccessible(true);
        assertEquals(android.content.res.Configuration.ORIENTATION_PORTRAIT,
                fromWm.invoke(null, activity.getWindow().getDecorView(), activity));

        // 模拟 InputViewRoot.onConfigurationChanged 只改 orientation 字段、不改 screenWidthDp/HeightDp 的场景
        android.content.res.Configuration portraitCfg = new android.content.res.Configuration();
        portraitCfg.orientation = android.content.res.Configuration.ORIENTATION_PORTRAIT;
        portraitCfg.screenWidthDp = 360;
        portraitCfg.screenHeightDp = 780;
        assertEquals(android.content.res.Configuration.ORIENTATION_PORTRAIT,
                fromCfg.invoke(null, portraitCfg));

        android.content.res.Configuration staleFieldCfg = new android.content.res.Configuration(portraitCfg);
        staleFieldCfg.orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        assertEquals("screenWidthDp/screenHeightDp 优先于残留的 orientation 字段",
                android.content.res.Configuration.ORIENTATION_PORTRAIT,
                fromCfg.invoke(null, staleFieldCfg));

        android.content.res.Configuration landscapeCfg = new android.content.res.Configuration();
        landscapeCfg.orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        landscapeCfg.screenWidthDp = 780;
        landscapeCfg.screenHeightDp = 360;
        assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                fromCfg.invoke(null, landscapeCfg));

        Method contextFor = TextEditPanel.class.getDeclaredMethod(
                "contextForOrientation", Context.class, int.class);
        contextFor.setAccessible(true);
        // 给定一个 orientation=横屏 但 screenWidthDp/HeightDp 仍为竖屏的旧 Context，校正后必须两者一致为竖屏
        Context wrapper = new android.content.ContextWrapper(activity) {
            @Override
            public android.content.res.Resources getResources() {
                return new android.content.res.Resources(
                        activity.getResources().getAssets(), activity.getResources().getDisplayMetrics(),
                        staleFieldCfg) {
                    @Override
                    public android.content.res.Configuration getConfiguration() {
                        return staleFieldCfg;
                    }
                };
            }
        };
        Context fixed = (Context) contextFor.invoke(null, wrapper,
                android.content.res.Configuration.ORIENTATION_PORTRAIT);
        assertNotNull(fixed);
        assertEquals(android.content.res.Configuration.ORIENTATION_PORTRAIT,
                fixed.getResources().getConfiguration().orientation);
        assertTrue(fixed.getResources().getConfiguration().screenHeightDp
                > fixed.getResources().getConfiguration().screenWidthDp);
    }

    @Implements(className = "swipe.ThemeManager", isInAndroidSdk = false)
    public static class ShadowThemeManager {
        @Implementation
        protected static void __staticInitializer__() {
        }

        @Implementation
        protected static boolean isDarkMode() {
            return darkMode;
        }
    }

    @Test
    public void portraitPanelMatchesTargetLayoutAndWhiteBackspace() throws Exception {
        darkMode = false;
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration cfg = new android.content.res.Configuration(
                activity.getResources().getConfiguration());
        cfg.densityDpi = 480;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        View panel = buildPortrait(activity, 1080, 650);
        Bitmap bitmap = render(panel, 1080, 650);
        writePreview(bitmap, "text-edit-panel-light.png");
        List<View> cells = new ArrayList<>();
        collectClickableCells(panel, cells);

        assertEquals(0xFFEFF3F6, bitmap.getPixel(4, 4));

        TextView selectAll = findTextCell(panel, "全选");
        TextView copy = findTextCell(panel, "复制");
        TextView paste = findTextCell(panel, "粘贴");
        View space = findByDesc(panel, "空格");
        View backspace = findByDesc(panel, "删除，上滑清空");
        View enter = findByDesc(panel, "回车");
        assertNotNull(selectAll);
        assertNotNull(copy);
        assertNotNull(paste);
        assertNotNull(space);
        assertNotNull(backspace);
        assertNotNull(enter);
        assertTrue(copy.getPaint().measureText("复制") < copy.getWidth() - 16);
        assertTrue(clipboardFits(panel));

        assertSameColumn(selectAll, copy, paste);
        assertSameColumn(backspace, space, enter);
        assertTrue(left(space) > right(copy));
        assertEquals(top(copy), top(space));
        assertEquals(bottom(copy), bottom(space));
        assertEquals(top(paste), top(enter));
        assertEquals(bottom(paste), bottom(enter));
        assertTrue(bottom(enter) < top(findTextCell(panel, "剪贴板")));
        int rightRowHeight = bottom(selectAll) - top(selectAll);
        assertEquals("bottom row matches grid row height",
                rightRowHeight, bottom(findTextCell(panel, "剪贴板")) - top(findTextCell(panel, "剪贴板")), 2);

        TextView home = findTextCell(panel, "开头");
        TextView end = findTextCell(panel, "结尾");
        TextView cut = findTextCell(panel, "剪切");
        TextView clipboard = findTextCell(panel, "剪贴板");
        assertLeftToRight(home, end, cut, clipboard);
        assertEquals(top(home), top(cut));
        assertTrue(bottom(enter) < top(home));
        assertTrue(left(space) > right(end));

        GradientDrawable backspaceBg = (GradientDrawable) backspace.getBackground();
        assertNotNull(backspaceBg);
        assertEquals(0xFFFFFFFF, bitmap.getPixel(
                left(backspace) + 16, top(backspace) + 16));
        assertEquals(0xFFFFFFFF, bitmap.getPixel(
                (left(backspace) + right(backspace)) / 2, top(backspace) + 16));

        for (View cell : cells) {
            assertTrue("cell must stay inside panel bounds", left(cell) >= 0
                    && top(cell) >= 0 && right(cell) <= panel.getWidth()
                    && bottom(cell) <= panel.getHeight());
        }
        assertNoOverlap(home, end, cut, clipboard);
        assertNoOverlap(selectAll, copy, paste, backspace, space, enter);
        View center = findByDesc(panel, "选择模式");
        assertNotNull(center);
        assertNoOverlap(center, home, end);
        assertEquals(right(center) < left(selectAll), true);
        for (TextView cell : new TextView[]{selectAll, copy, paste, home, end, cut, clipboard}) {
            assertTrue("text must fit horizontally in " + cell.getText(),
                    cell.getPaint().measureText(cell.getText(), 0, cell.getText().length())
                            <= cell.getWidth() - 8);
        }

        darkMode = true;
        View darkPanel = buildPortrait(activity, 1080, 650);
        Bitmap darkBitmap = render(darkPanel, 1080, 650);
        writePreview(darkBitmap, "text-edit-panel-dark.png");
        assertEquals(0xFF171A1F, darkBitmap.getPixel(4, 4));
        View darkBackspace = findByDesc(darkPanel, "删除，上滑清空");
        assertEquals(0xFF2A2E36, darkBitmap.getPixel(
                left(darkBackspace) + 16, top(darkBackspace) + 16));
        darkMode = false;
    }

    private static boolean clipboardFits(View panel) {
        TextView tv = findTextCell(panel, "剪贴板");
        return tv != null && tv.getPaint().measureText("剪贴板") <= tv.getWidth() - 8;
    }

    @Test
    public void compactHeightsKeepLabelsAndArrowsClear() throws Exception {
        darkMode = false;
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration cfg = new android.content.res.Configuration(
                activity.getResources().getConfiguration());
        cfg.densityDpi = 480;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        int[] heights = {520, 560, 650};
        for (int height : heights) {
            View panel = buildPortrait(activity, 1080, height);
            TextView copy = findTextCell(panel, "复制");
            TextView home = findTextCell(panel, "开头");
            TextView clipboard = findTextCell(panel, "剪贴板");
            assertNotNull(copy);
            assertTrue("copy fits " + height, copy.getHeight() >= copy.getPaint().getTextSize());
            assertTrue("clipboard fits width " + height, clipboardFits(panel));
            assertNoOverlap(home, findTextCell(panel, "结尾"), findTextCell(panel, "剪切"), clipboard);
            assertEquals(left(findTextCell(panel, "剪切")), left(copy), 2);
            assertEquals(right(findTextCell(panel, "剪贴板")),
                    right(findByDesc(panel, "删除，上滑清空")), 2);
        }
    }

    @Test
    public void landscapePanelKeepsAllActionsReachable() throws Exception {
        darkMode = false;
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration cfg = new android.content.res.Configuration(
                activity.getResources().getConfiguration());
        cfg.densityDpi = 480;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        Method m = TextEditPanel.class.getDeclaredMethod("buildLandscapePanelContent", Context.class);
        m.setAccessible(true);
        View panel = (View) m.invoke(null, activity);
        // 图二比例约为 1115 x 200（去掉顶部工具栏后）
        Bitmap bitmap = render(panel, 1672, 336);
        writePreview(bitmap, "text-edit-panel-landscape.png");

        TextView selectAll = findTextCell(panel, "全选");
        TextView copy = findTextCell(panel, "复制");
        TextView cut = findTextCell(panel, "剪切");
        TextView paste = findTextCell(panel, "粘贴");
        TextView clipboard = findTextCell(panel, "剪贴板");
        TextView space = findTextCell(panel, "空格");
        TextView enter = findTextCell(panel, "回车");
        View backspace = findByDesc(panel, "删除，上滑清空");
        View up = findByDesc(panel, "向上移动");
        View down = findByDesc(panel, "向下移动");
        View left = findByDesc(panel, "向左移动");
        View right = findByDesc(panel, "向右移动");
        View home = findByDesc(panel, "移到开头");
        View end = findByDesc(panel, "移到末尾");
        TextView select = findTextCell(panel, "选择");

        assertNotNull(selectAll);
        assertNotNull(copy);
        assertNotNull(cut);
        assertNotNull(paste);
        assertNotNull(clipboard);
        assertNotNull(space);
        assertNotNull(enter);
        assertNotNull(backspace);
        assertNotNull(up);
        assertNotNull(down);
        assertNotNull(left);
        assertNotNull(right);
        assertNotNull(home);
        assertNotNull(end);
        assertNotNull(select);

        ViewGroup rootColumn = (ViewGroup) ((ViewGroup) panel).getChildAt(0);
        ViewGroup rootGrid = (ViewGroup) rootColumn.getChildAt(0);
        ViewGroup firstRow = (ViewGroup) rootGrid.getChildAt(0);
        ViewGroup thirdRow = (ViewGroup) rootGrid.getChildAt(2);

        // 第 1 行：空白、上、空白、全选、复制、删除
        assertEquals(top(up), top(selectAll));
        assertEquals(top(selectAll), top(copy));
        assertEquals(top(copy), top(backspace));
        assertEquals("up in column 2", left(up), left(select), 2);
        assertTrue(left(up) < left(selectAll) && right(copy) < left(backspace));
        assertEquals(6, firstRow.getChildCount());
        assertFalse(firstRow.getChildAt(0).isClickable());
        assertFalse(firstRow.getChildAt(2).isClickable());
        assertTrue(firstRow.getChildAt(0).getBackground() == null);
        assertTrue(firstRow.getChildAt(2).getBackground() == null);

        // 第 2 行：左、选择、右、剪切、粘贴、回车
        assertEquals(top(left), top(cut));
        assertEquals(top(left), top(select));
        assertEquals(top(cut), top(paste));
        assertEquals(top(paste), top(enter));
        assertTrue(top(cut) > bottom(selectAll) - 2);
        assertTrue(left(select) < left(cut) && left(cut) < left(paste) && right(paste) < left(enter));
        // 「剪切」在第 4 列、「粘贴」在第 5 列、「回车」在第 6 列，与上方三列严格对齐
        assertEquals(left(cut), left(selectAll), 2);
        assertEquals(right(cut), right(selectAll), 2);
        assertEquals(left(paste), left(copy), 2);
        assertEquals(right(paste), right(copy), 2);
        assertEquals(left(enter), left(backspace), 2);
        assertEquals(right(enter), right(backspace), 2);

        // 第 3 行：移到开头、下、移到末尾、空格（跨 2 列）、剪贴板
        assertTrue(top(down) > bottom(select) - 2);
        assertTrue(top(space) > bottom(cut) - 2);
        assertEquals(top(home), top(down));
        assertEquals(top(down), top(end));
        assertEquals(top(end), top(space));
        assertEquals(top(space), top(clipboard));
        assertTrue("clipboard moves below enter", top(clipboard) > bottom(enter) - 2);
        assertEquals(left(home), left(left), 2);
        assertEquals(right(home), right(left), 2);
        assertEquals(left(end), left(right), 2);
        assertEquals(right(end), right(right), 2);
        assertEquals(left(space), left(cut), 2);
        assertEquals(right(space), right(paste), 2);
        // 空格横跨第 4~5 列（与「全选 + 复制」总宽度对齐）
        assertEquals("space spans two columns", right(copy), right(space), 2);
        assertEquals(left(clipboard), left(enter), 2);
        assertEquals(right(clipboard), right(enter), 2);
        // 空格和回车都是文字
        assertEquals("空格", space.getText().toString());
        assertEquals("回车", enter.getText().toString());

        // 三行严格等高
        int row1H = bottom(selectAll) - top(selectAll);
        int row2H = bottom(cut) - top(cut);
        int row3H = bottom(space) - top(space);
        assertEquals(row1H, row2H, 2);
        assertEquals(row2H, row3H, 2);
        assertEquals(5, thirdRow.getChildCount());
    }

    @Test
    public void toolbarIconMatchesNativeIconVisualSize() throws Exception {
        darkMode = false;
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration cfg = new android.content.res.Configuration(
                activity.getResources().getConfiguration());
        cfg.densityDpi = 480;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());
        // 模拟原生 CandidateIdleView 的 24dp 圆形按钮 + 5dp 内边距（实际 drawable 区域 14dp x 14dp）
        Method drawIcon = TextEditPanel.class.getDeclaredMethod("drawCursorIcon",
                Canvas.class, int.class, int.class, android.content.res.Resources.class);
        drawIcon.setAccessible(true);
        int iconPx = 60; // 20dp drawable @ density 3.0
        Bitmap bitmap = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xFFEFEFEF);
        drawIcon.invoke(null, canvas, iconPx, iconPx, activity.getResources());

        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int y = 0; y < iconPx; y++) {
            for (int x = 0; x < iconPx; x++) {
                int pixel = bitmap.getPixel(x, y);
                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;
                if (r < 160 && g < 160 && b < 160) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        int drawnWidth = maxX - minX + 1;
        int drawnHeight = maxY - minY + 1;
        writePreview(bitmap, "toolbar-cursor-icon.png");

        // 直接截出用户最新截图中工具栏图标所在的一整行，把我们的图标替换到第 7 个位置对比大小
        File userShot = new File("C:/Users/ADMINI~1/AppData/Local/Temp/codex-clipboard-e4eb8bb0-16b3-4042-8683-d3f1e6b6785c.png");
        if (userShot.isFile()) {
            Bitmap shot = android.graphics.BitmapFactory.decodeFile(userShot.getAbsolutePath());
            int stripY = 20, stripH = 62;
            Bitmap fresh = Bitmap.createBitmap(shot.getWidth(), stripH, Bitmap.Config.ARGB_8888);
            Canvas freshCanvas = new Canvas(fresh);
            freshCanvas.drawBitmap(shot, 0, -stripY, null);
            android.graphics.Paint bgPaint = new android.graphics.Paint();
            bgPaint.setAntiAlias(true);
            int btnBg = shot.getPixel(403, 34);
            bgPaint.setColor(btnBg);
            freshCanvas.drawCircle(403, 46 - stripY, 24, bgPaint);
            int box = 52;
            freshCanvas.save();
            freshCanvas.translate(403 - box / 2, (46 - stripY) - box / 2);
            drawIcon.invoke(null, freshCanvas, box, box, activity.getResources());
            freshCanvas.restore();
            writePreview(fresh, "toolbar-icon-inline-compare.png");
        }
        assertTrue("icon size must match native toolbar icons: " + drawnWidth + "x" + drawnHeight + "/" + iconPx,
                drawnWidth >= iconPx * 0.64f && drawnWidth <= iconPx * 0.72f
                        && drawnHeight >= iconPx * 0.56f && drawnHeight <= iconPx * 0.64f);
    }

    @Test
    public void spaceAndEnterActionsDispatchExpectedInput() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration cfg = new android.content.res.Configuration(
                activity.getResources().getConfiguration());
        cfg.densityDpi = 480;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());

        final StringBuilder text = new StringBuilder();
        final int[] enterDownCount = new int[1];
        final boolean[] sendKeyResult = new boolean[]{true};
        final InputConnection connection = new BaseInputConnection(
                activity.getWindow().getDecorView(), true) {
            @Override
            public boolean commitText(CharSequence value, int newCursorPosition) {
                text.append(value);
                return true;
            }

            @Override
            public boolean sendKeyEvent(KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                    enterDownCount[0]++;
                }
                return sendKeyResult[0];
            }
        };
        Class<?> serviceClass = Class.forName("com.bytedance.android.doubaoime.ImeService");
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field unsafeField = unsafeClass.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Object unsafe = unsafeField.get(null);
        Object previous = fakeService;
        Object instance = unsafeClass.getMethod("allocateInstance", Class.class)
                .invoke(unsafe, serviceClass);
        Class<?> imsClass = InputMethodService.class;
        Field icField = imsClass.getDeclaredField("mInputConnection");
        icField.setAccessible(true);
        icField.set(instance, connection);
        fakeService = instance;
        try {
            View panel = buildPortrait(activity, 1080, 650);
            View space = findByDesc(panel, "空格");
            View enter = findByDesc(panel, "回车");

            space.dispatchTouchEvent(MotionEvent.obtain(0, 10, MotionEvent.ACTION_DOWN, 10, 10, 0));
            space.dispatchTouchEvent(MotionEvent.obtain(0, 20, MotionEvent.ACTION_UP, 10, 10, 0));
            Robolectric.getForegroundThreadScheduler().advanceBy(0);
            assertEquals(" ", text.toString());

            text.setLength(0);
            enter.performClick();
            assertEquals(1, enterDownCount[0]);
            assertEquals("", text.toString());

            text.setLength(0);
            sendKeyResult[0] = false;
            enter.performClick();
            assertEquals("\n", text.toString());
        } finally {
            fakeService = previous;
        }
    }

    private static final class ToolbarModel {
        final String a;
        final int b;
        final boolean c;
        final Integer d;

        ToolbarModel(int icon, Integer disabled, boolean shown, String name) {
            a = name;
            b = icon;
            c = shown;
            d = disabled;
        }
    }

    private static final class ToolbarConfig {
        final List<ToolbarModel> a;
        final int b;

        ToolbarConfig(List<ToolbarModel> items, int alignment) {
            a = items;
            b = alignment;
        }
    }

    @Test
    public void toolbarInjectionTracksReorderRemovalAndReaddition() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        TextEditPanel.onIdleToolbarRefreshed(activity.getWindow().getDecorView());
        ToolbarModel first = new ToolbarModel(1, null, true, "other");
        ToolbarModel edit = new ToolbarModel(2, 3, true, TextEditPanel.NATIVE_TOOLBAR_BUTTON);
        ToolbarConfig nativeConfig = new ToolbarConfig(java.util.Arrays.asList(first, edit), 7);
        ToolbarConfig injected = (ToolbarConfig) TextEditPanel.injectToolbarConfig(nativeConfig);
        assertEquals(7, injected.b);
        assertSame(edit, injected.a.get(0));
        assertSame(first, nativeConfig.a.get(0));
        assertSame(injected, TextEditPanel.injectToolbarConfig(injected));
        TextEditPanel.onToolbarReordered(java.util.Arrays.asList(first.a, edit.a));
        assertSame(nativeConfig, TextEditPanel.injectToolbarConfig(nativeConfig));
        TextEditPanel.onToolbarButtonVisibilityChanged(edit.a, false);
        ToolbarConfig hidden = (ToolbarConfig) TextEditPanel.injectToolbarConfig(nativeConfig);
        assertSame(first, hidden.a.get(0));
        assertFalse(hidden.a.get(1).c);
        assertSame(hidden, TextEditPanel.injectToolbarConfig(hidden));
        TextEditPanel.onToolbarButtonVisibilityChanged(edit.a, true);
        ToolbarConfig restored = (ToolbarConfig) TextEditPanel.injectToolbarConfig(hidden);
        assertTrue(restored.a.get(1).c);
        assertEquals(edit.d, restored.a.get(1).d);
        assertSame(restored, TextEditPanel.injectToolbarConfig(restored));
    }

    private static final class ObservedView extends View {
        int layouts;
        int attaches;
        int paramsWrites;
        int frontCalls;

        ObservedView(Context context) { super(context); }

        @Override public void addOnLayoutChangeListener(OnLayoutChangeListener listener) {
            super.addOnLayoutChangeListener(listener);
            layouts++;
        }
        @Override public void removeOnLayoutChangeListener(OnLayoutChangeListener listener) {
            super.removeOnLayoutChangeListener(listener);
            layouts--;
        }
        @Override public void addOnAttachStateChangeListener(OnAttachStateChangeListener listener) {
            super.addOnAttachStateChangeListener(listener);
            attaches++;
        }
        @Override public void removeOnAttachStateChangeListener(OnAttachStateChangeListener listener) {
            super.removeOnAttachStateChangeListener(listener);
            attaches--;
        }
        @Override public void setLayoutParams(ViewGroup.LayoutParams params) {
            super.setLayoutParams(params);
            paramsWrites++;
        }
        @Override public void bringToFront() {
            super.bringToFront();
            frontCalls++;
        }
    }

    private static Field panelField(String name) throws Exception {
        Field field = TextEditPanel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test
    public void idleToolbarSwitchesListenersAndSkipsUnchangedLayoutWrites() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        ObservedView first = new ObservedView(activity);
        ObservedView second = new ObservedView(activity);
        TextEditPanel.onIdleToolbarRefreshed(first);
        Object reference = panelField("lastIdleToolbar").get(null);
        TextEditPanel.onIdleToolbarRefreshed(first);
        assertSame(reference, panelField("lastIdleToolbar").get(null));
        TextEditPanel.onIdleToolbarRefreshed(second);
        TextEditPanel.onIdleToolbarRefreshed(first);
        assertEquals(1, first.layouts);
        assertEquals(1, first.attaches);
        assertEquals(0, second.layouts);
        assertEquals(0, second.attaches);

        RelativeLayout parent = new RelativeLayout(activity);
        ObservedView panel = new ObservedView(activity);
        ObservedView indicator = new ObservedView(activity);
        parent.addView(panel);
        parent.addView(indicator);
        measureExact(parent, 900, 600);
        first.layout(0, 0, 900, 80);
        panelField("lastOverlay").set(null, new WeakReference<>(panel));
        panelField("lastIndicator").set(null, new WeakReference<>(indicator));
        panelField("lastToolbarHost").set(null, new WeakReference<>(first));
        try {
            TextEditPanel.onIdleToolbarRefreshed(first);
            assertEquals(520, panel.getLayoutParams().height);
            panel.paramsWrites = indicator.paramsWrites = indicator.frontCalls = 0;
            TextEditPanel.onIdleToolbarRefreshed(first);
            assertEquals(0, panel.paramsWrites);
            assertEquals(0, indicator.paramsWrites);
            assertEquals(0, indicator.frontCalls);
            first.layout(0, 0, 900, 100);
            assertEquals(500, panel.getLayoutParams().height);
            assertEquals(1, panel.paramsWrites);
            assertEquals(1, indicator.paramsWrites);
        } finally {
            TextEditPanel.closeNow();
        }
    }

    @Test
    public void toolbarIconIsReusedAcrossNativeRefreshes() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        ImageView icon = new ImageView(activity);
        TextEditPanel.applyToolbarIcon(icon, TextEditPanel.NATIVE_TOOLBAR_BUTTON);
        Drawable first = icon.getDrawable();
        Object reference = panelField("lastIconButton").get(null);
        assertNotNull(first);
        TextEditPanel.applyToolbarIcon(icon, TextEditPanel.NATIVE_TOOLBAR_BUTTON);
        assertSame(reference, panelField("lastIconButton").get(null));
        assertSame("toolbar refresh must not replace the drawable and flash the icon",
                first, icon.getDrawable());
    }

    @Test
    public void cursorMovementUsesSelectionAndDoesNothingInEmptyEditor() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration cfg = new android.content.res.Configuration(
                activity.getResources().getConfiguration());
        cfg.densityDpi = 480;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());

        final ExtractedText editor = new ExtractedText();
        editor.text = "ab\ncd";
        editor.selectionStart = 1;
        editor.selectionEnd = 1;
        final int[] selectionWrites = new int[1];
        final int[] keyEvents = new int[1];
        InputConnection connection = new BaseInputConnection(
                activity.getWindow().getDecorView(), true) {
            @Override
            public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
                return editor;
            }

            @Override
            public boolean setSelection(int start, int end) {
                editor.selectionStart = start;
                editor.selectionEnd = end;
                selectionWrites[0]++;
                return true;
            }

            @Override
            public boolean sendKeyEvent(KeyEvent event) {
                keyEvents[0]++;
                return false;
            }
        };
        Object previous = installFakeService(connection);
        try {
            View panel = buildPortrait(activity, 1080, 650);
            tap(findByDesc(panel, "向右移动"));
            assertEquals(2, editor.selectionEnd);
            tap(findByDesc(panel, "向下移动"));
            assertEquals(5, editor.selectionEnd);
            tap(findByDesc(panel, "向左移动"));
            assertEquals(4, editor.selectionEnd);
            tap(findByDesc(panel, "向上移动"));
            assertEquals(1, editor.selectionEnd);
            findTextCell(panel, "结尾").performClick();
            assertEquals(2, editor.selectionEnd);
            tap(findByDesc(panel, "向下移动"));
            tap(findByDesc(panel, "向右移动"));
            assertEquals(5, editor.selectionEnd);
            tap(findByDesc(panel, "向左移动"));
            assertEquals(4, editor.selectionEnd);
            findTextCell(panel, "开头").performClick();
            assertEquals(3, editor.selectionEnd);
            assertEquals("cursor movement must not send D-pad keys to the host UI",
                    0, keyEvents[0]);

            editor.text = "";
            editor.selectionStart = 0;
            editor.selectionEnd = 0;
            selectionWrites[0] = 0;
            for (String desc : new String[]{"向左移动", "向右移动", "向上移动", "向下移动"}) {
                tap(findByDesc(panel, desc));
            }
            findTextCell(panel, "开头").performClick();
            findTextCell(panel, "结尾").performClick();
            assertEquals("empty editor must not change selection", 0, selectionWrites[0]);
            assertEquals("empty editor must not leak focus-navigation keys", 0, keyEvents[0]);
        } finally {
            fakeService = previous;
        }
    }

    @Test
    public void directionPadUsesAbsoluteWritesAndKeepsAnchorAcrossWindows() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        ExtractedText editor = new ExtractedText();
        editor.text = "abcdef";
        editor.startOffset = 100;
        editor.selectionStart = editor.selectionEnd = 3;
        int[] writes = new int[3];
        InputConnection connection = new BaseInputConnection(activity.getWindow().getDecorView(), true) {
            @Override public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
                return editor;
            }
            @Override public boolean setSelection(int start, int end) {
                writes[0] = start;
                writes[1] = end;
                writes[2]++;
                return true;
            }
        };
        Object previous = installFakeService(connection);
        try {
            View panel = buildPortrait(activity, 1080, 650);
            tap(findByDesc(panel, "向右移动"));
            assertEquals(104, writes[0]);
            assertEquals(104, writes[1]);
            editor.selectionStart = editor.selectionEnd = 104;
            View select = findByDesc(panel, "选择模式");
            select.performClick();
            tap(findByDesc(panel, "向左移动"));
            assertEquals(104, writes[0]);
            assertEquals(103, writes[1]);
            editor.startOffset = 101;
            editor.text = "bcdefg";
            editor.selectionStart = 2;
            editor.selectionEnd = 3;
            tap(findByDesc(panel, "向左移动"));
            assertEquals(104, writes[0]);
            assertEquals(102, writes[1]);
            select.performClick();
            editor.selectionStart = editor.selectionEnd = -1;
            tap(findByDesc(panel, "向右移动"));
            assertEquals(3, writes[2]);
        } finally {
            fakeService = previous;
        }
    }

    private static Object installFakeService(InputConnection connection) throws Exception {
        Class<?> serviceClass = Class.forName("com.bytedance.android.doubaoime.ImeService");
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field unsafeField = unsafeClass.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Object unsafe = unsafeField.get(null);
        Object previous = fakeService;
        Object instance = unsafeClass.getMethod("allocateInstance", Class.class)
                .invoke(unsafe, serviceClass);
        Field icField = InputMethodService.class.getDeclaredField("mInputConnection");
        icField.setAccessible(true);
        icField.set(instance, connection);
        fakeService = instance;
        return previous;
    }

    private static void tap(View view) {
        view.dispatchTouchEvent(MotionEvent.obtain(0, 10, MotionEvent.ACTION_DOWN, 10, 10, 0));
        view.dispatchTouchEvent(MotionEvent.obtain(0, 20, MotionEvent.ACTION_UP, 10, 10, 0));
        Robolectric.getForegroundThreadScheduler().advanceBy(0);
    }

    private static View buildPortrait(Activity activity, int width, int height) throws Exception {
        Method m = TextEditPanel.class.getDeclaredMethod("buildPanelContent", Context.class);
        m.setAccessible(true);
        View panel = (View) m.invoke(null, activity);
        measureExact(panel, width, height);
        return panel;
    }

    private static void measureExact(View view, int width, int height) {
        int ws = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int hs = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY);
        view.measure(ws, hs);
        view.layout(0, 0, width, height);
    }

    private static Bitmap render(View view, int width, int height) {
        measureExact(view, width, height);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static void writePreview(Bitmap bitmap, String name) throws Exception {
        File dir = new File("build/text-edit-previews");
        dir.mkdirs();
        File out = new File(dir, name);
        FileOutputStream fos = new FileOutputStream(out);
        try {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } finally {
            fos.close();
        }
        System.out.println("PREVIEW=" + out.getAbsolutePath());
    }

    private static TextView findTextCell(View root, String label) {
        if (root instanceof TextView && label.contentEquals(((TextView) root).getText())
                && root.isClickable()) {
            return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextCell(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findByDesc(View root, String desc) {
        CharSequence value = root.getContentDescription();
        if (value != null && desc.contentEquals(value)) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByDesc(group.getChildAt(i), desc);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void collectClickableCells(View root, List<View> out) {
        if (root instanceof TextView && root.isClickable()) out.add(root);
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectClickableCells(group.getChildAt(i), out);
            }
        }
    }

    private static void assertSameColumn(View first, View... others) {
        for (View other : others) {
            assertEquals(left(first), left(other));
            assertEquals(right(first), right(other));
        }
    }

    private static void assertLeftToRight(View... views) {
        for (int i = 1; i < views.length; i++) {
            assertTrue(left(views[i]) > left(views[i - 1]));
        }
    }

    private static void assertNoOverlap(View... views) {
        for (int i = 0; i < views.length; i++) {
            for (int j = i + 1; j < views.length; j++) {
                View a = views[i], b = views[j];
                boolean overlap = left(a) < right(b) && right(a) > left(b)
                        && top(a) < bottom(b) && bottom(a) > top(b);
                assertTrue("views must not overlap", !overlap);
            }
        }
    }

    private static int left(View v) {
        return v.getParent() instanceof View ? left((View) v.getParent()) + v.getLeft() : v.getLeft();
    }

    private static int top(View v) {
        return v.getParent() instanceof View ? top((View) v.getParent()) + v.getTop() : v.getTop();
    }

    private static int right(View v) {
        return left(v) + v.getWidth();
    }

    private static int bottom(View v) {
        return top(v) + v.getHeight();
    }

    private static int width(View v) {
        return v.getWidth();
    }

    private static void dumpTree(View v, String indent) {
        String label = v instanceof TextView ? String.valueOf(((TextView) v).getText())
                : String.valueOf(v.getContentDescription());
        System.out.println("TREE " + indent + v.getClass().getSimpleName()
                + " [" + left(v) + "," + top(v) + "," + right(v) + "," + bottom(v) + "] "
                + "measured=" + v.getMeasuredWidth() + "x" + v.getMeasuredHeight()
                + " vis=" + v.getVisibility() + " label=" + label);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) dumpTree(g.getChildAt(i), indent + "  ");
        }
    }
}
