package swipe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import android.graphics.Color;
import android.graphics.Rect;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import swipe.ThemeManager.ClipboardStore;
import swipe.ThemeManager.ClipboardStore.Result;
import swipe.ThemeManager.LabelCache;
import swipe.ThemeManager.LabelKeys;
import swipe.ThemeManager.LabelStyle;
import work.doubao.gesture.runtime.Bridge;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, shadows = ThemeManagerTest.ConfigShadow.class)
public class ThemeManagerTest {
    private static final Map<String, String> config = new HashMap<>();
    private static int configReads;

    @Implements(value = SwipeManager.class, isInAndroidSdk = false)
    public static class ConfigShadow {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String getConfigValue(String key) {
            configReads++;
            return config.getOrDefault(key, "none");
        }
    }

    @Before public void clearConfig() {
        config.clear();
        configReads = 0;
        Bridge.replaceConfig(config);
        ThemeManager.invalidateSwipeLabels();
        ThemeManager.sKeyRects.clear();
    }

    @Test public void labelTracksLiveChangesAndKeepsOriginalPrecedence() {
        LabelKeys key = LabelKeys.forCode('A');
        assertNull(key.text());
        config.put("65", "copy");
        assertEquals("复制", key.text());
        config.put("swipe_custom_command_65", "custom");
        assertEquals("指令", key.text());
        config.put("label_65", "A键");
        assertEquals("A键", key.text());
        config.clear();
        assertNull(key.text());
    }

    @Test public void labelBoundsKeepIntegerRoundingAndNeverChangeTheHostRect() {
        Rect source = new Rect(10, 20, 110, 121);
        assertEquals(new Rect(10, 86, 110, 121), ThemeManager.labelCache().style('2').bounds(source));
        config.put("swipe_label_offset_x", "5");
        config.put("swipe_label_offset_x_50", "-3");
        config.put("swipe_label_offset_y", "-4");
        config.put("swipe_label_offset_y_50", "1");
        Bridge.replaceConfig(config);
        LabelStyle key = ThemeManager.labelCache().style('2');
        Rect result = key.bounds(source);
        assertEquals(new Rect(12, 83, 112, 118), result);
        result.setEmpty(); // A host draw may change its argument.
        assertSame(result, key.bounds(source));
        assertEquals(new Rect(12, 83, 112, 118), result);
        assertEquals(new Rect(15, 82, 115, 117), ThemeManager.labelCache().style(0).bounds(source));
        assertEquals(new Rect(10, 20, 110, 121), source);
        source.offset(0, 12);
        assertEquals(new Rect(12, 95, 112, 130), key.bounds(source));
    }

    @Test public void repeatedDrawsReuseSuccessfulAndMissingLabelsWithoutPreferenceReads() {
        config.put("label_65", "复制");
        config.put("swipe_label_size_65", "23");
        config.put("swipe_label_color_light_65", "#123456");
        Bridge.replaceConfig(config);
        LabelCache cache = ThemeManager.labelCache();
        Rect source = new Rect(0, 0, 70, 90);
        assertEquals("复制", cache.text('A'));
        assertNull(cache.text('B'));
        LabelStyle style = cache.style('A');
        Rect bounds = style.bounds(source);
        assertEquals(23, style.size);
        assertEquals(0xff123456, style.color(false));
        int reads = configReads;
        for (int i = 0; i < 100; i++) {
            assertSame(cache, ThemeManager.labelCache());
            assertEquals("复制", cache.text('A'));
            assertNull(cache.text('B'));
            assertSame(style, cache.style('A'));
            assertSame(bounds, style.bounds(source));
            assertEquals(0xff123456, style.color(false));
        }
        assertEquals(reads, configReads);
        config.put("label_66", "新标签");
        Bridge.putConfig("label_66", "新标签");
        assertNotSame(cache, ThemeManager.labelCache());
        assertEquals("新标签", ThemeManager.labelCache().text('B'));
        config.clear();
        Bridge.replaceConfig(config);
        assertNull(ThemeManager.labelCache().text('A'));
        assertEquals(20, ThemeManager.labelCache().style('A').size);
    }

    @Test public void colorsRefreshOnThemeSwitchAndWallpaperChange() {
        config.put("swipe_label_color_dark", "#112233");
        config.put("swipe_label_color_light", "#aabbcc");
        Bridge.replaceConfig(config);
        LabelStyle style = ThemeManager.labelCache().style('X');
        assertEquals(0xffaabbcc, style.color(false));
        assertEquals(0xff112233, style.color(true));
        assertEquals(0xffaabbcc, style.color(false));
        // Monet may resolve the same saved preference to another color.
        config.put("swipe_label_color_light", "#334455");
        ThemeManager.invalidateSwipeLabels();
        assertEquals(0xff334455, ThemeManager.labelCache().style('X').color(false));
    }

    @Test public void cachedOwnerNameFollowsBoardSwitchAndUpdatedGeometry() {
        LabelStyle style = ThemeManager.labelCache().style('2');
        Rect group = new Rect(10, 10, 110, 110);
        Rect digit = new Rect(0, 0, 80, 80);
        ThemeManager.sKeyRects.put("1_ABC", group);
        ThemeManager.sKeyRects.put("11_2", digit);
        assertSame(group, style.owner(1, "ABC", group));
        assertSame(digit, style.owner(11, "2", digit));
        Rect resized = new Rect(0, 0, 100, 100);
        ThemeManager.sKeyRects.put("11_2", resized);
        assertSame(resized, style.owner(11, "2", digit));
    }

    @Test public void inferredLabelOwnerUsesOnlyTheActiveBoard() {
        LabelStyle style = ThemeManager.labelCache().style(0);
        Rect source = new Rect(0, 0, 90, 90);
        Rect group = new Rect(source);
        Rect digit = new Rect(source);
        ThemeManager.sKeyRects.put("1_ABC", group);
        ThemeManager.sKeyRects.put("11_2", digit);
        assertSame(group, style.owner(1, "?", source));
        assertSame(digit, style.owner(11, "?", source));
        assertNull(style.owner(0, "?", source));
        source.offset(100, 0);
        assertNull(style.owner(1, "?", source));
    }

    @Test public void labelStyleFallsBackToGlobalThenToThemeDefaults() {
        LabelKeys key = LabelKeys.forCode('A');
        assertEquals(20, key.textSize());
        assertEquals(Color.BLACK, key.color(false));
        assertEquals(-218103809, key.color(true));
        config.put("swipe_label_size", "24");
        config.put("swipe_label_size_65", "-1");
        config.put("swipe_label_color_dark", "#123456");
        config.put("swipe_label_color_dark_65", "bad");
        assertEquals(24, key.textSize());
        assertEquals(0xff123456, key.color(true));
        config.put("swipe_label_size_65", "30");
        config.put("swipe_label_color_dark_65", "#80334455");
        assertEquals(30, key.textSize());
        assertEquals(0x80334455, key.color(true));
        assertEquals(Color.BLACK, key.color(false));
    }

    private static final class Row {
        private final String b;

        Row(String text) { b = text; }
    }

    @Test public void clipboardFieldsSupportInheritedPrivateRowsAndAbsentValues() {
        class BaseHolder { private final Row u = new Row("hello"); }
        class Holder extends BaseHolder {}
        Object row = ThemeManager.clipboardField(new Holder(), "u");
        assertEquals("hello", ThemeManager.clipboardField(row, "b"));
        assertNull(ThemeManager.clipboardField(row, "f"));
        assertNull(ThemeManager.clipboardField(null, "u"));
    }

    @Test public void clipboardFallbackMovesOnlyFirstMatchingVisibleRow() {
        Row first = new Row("other");
        Row target = new Row("hello");
        Row duplicate = new Row("hello");
        List<Row> rows = new ArrayList<>(List.of(first, target, duplicate));
        ThemeManager.moveVisibleRowToTop(rows, "hello");
        assertEquals(List.of(target, first, duplicate), rows);
        ThemeManager.moveVisibleRowToTop(rows, "hello");
        ThemeManager.moveVisibleRowToTop(rows, "missing");
        assertEquals(List.of(target, first, duplicate), rows);
    }

    private static final class Store extends ClipboardStore {
        final List<String> calls = new ArrayList<>();
        String id = "new";
        String ownerId;
        String page = "{\"items\":[{\"id\":\"new\",\"phrase\":\"hello\"}]}";
        boolean deleted = true;

        @Override String insert(String text) { calls.add("insert"); return id; }
        @Override String insertForOwner(String text, Object item) { calls.add("owner"); return ownerId; }
        @Override String firstPage() { calls.add("verify"); return page; }
        @Override boolean delete(String id) { calls.add("delete " + id); return deleted; }
    }

    @Test public void failedWritesAndDeduplicationNeverDeleteTheOriginal() {
        Store store = new Store();
        store.id = null;
        store.ownerId = "";
        assertEquals(Result.FAILED, store.move("old", "hello", null));
        assertEquals(List.of("insert", "owner"), store.calls);
        store.calls.clear();
        store.id = "old";
        assertEquals(Result.MOVED, store.move("old", "hello", null));
        assertEquals(List.of("insert"), store.calls);
    }

    @Test public void doNotDeleteOnStaleOrIncompleteReadback() {
        for (String response : new String[]{null, "bad", "{}",
                "{\"items\":[{\"id\":\"old\",\"phrase\":\"hello\"}]}",
                "{\"items\":[{\"id\":\"new\",\"phrase\":\"hel\"}]}"}) {
            Store store = new Store();
            store.page = response;
            assertEquals(Result.UNCONFIRMED, store.move("old", "hello", null));
            assertEquals(List.of("insert", "verify"), store.calls);
        }
    }

    @Test public void verifyBeforeDeletingAndNeverUndoTheNewWriteOnDeleteFailure() {
        Store store = new Store();
        store.id = "";
        store.ownerId = "new";
        assertEquals(Result.MOVED, store.move("old", "hello", null));
        assertEquals(List.of("insert", "owner", "verify", "delete old"), store.calls);
        store.calls.clear();
        store.id = "new";
        store.deleted = false;
        assertEquals(Result.UNCONFIRMED, store.move("old", "hello", null));
        assertEquals(List.of("insert", "verify", "delete old"), store.calls);
    }
}
