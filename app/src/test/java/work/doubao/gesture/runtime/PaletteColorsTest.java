package work.doubao.gesture.runtime;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PaletteColorsTest {
    private Field bridgeContext;
    private Object originalContext;

    @Before public void saveContext() throws Exception {
        bridgeContext = Bridge.class.getDeclaredField("appContext");
        bridgeContext.setAccessible(true);
        originalContext = bridgeContext.get(null);
        PaletteColors.invalidate();
    }

    @After public void restoreContext() throws Exception {
        bridgeContext.set(null, originalContext);
        PaletteColors.invalidate();
    }

    private static final class PaletteResources extends Resources {
        int identifiers, colors, color = 0xff123456;
        boolean fail;

        PaletteResources(Resources original) {
            super(original.getAssets(), original.getDisplayMetrics(), original.getConfiguration());
        }

        @Override public int getIdentifier(String name, String type, String packageName) {
            identifiers++;
            assertEquals("color", type);
            assertEquals("android", packageName);
            return "system_accent3_700".equals(name) ? 1 : 0;
        }

        @Override public int getColor(int id, Theme theme) {
            colors++;
            assertEquals(1, id);
            if (fail) throw new NotFoundException("palette unavailable");
            return color;
        }
    }

    private static final class PaletteContext extends ContextWrapper {
        final PaletteResources resources;

        PaletteContext() {
            super(RuntimeEnvironment.getApplication());
            resources = new PaletteResources(super.getResources());
        }

        @Override public Resources getResources() { return resources; }
        @Override public Context getApplicationContext() { return this; }
    }

    private static Map<String, String> symbols() {
        Map<String, String> values = new HashMap<>();
        values.put("swipe_symbol_67", "@");
        values.put("swipe_symbol_68", "#");
        return values;
    }

    @Test public void literalColorsKeepIdentityWithoutContextOrResourceLookups() {
        PaletteColors.Value value = PaletteColors.parse("#80123456", null);
        Integer color = value.resolve(null, false);
        assertEquals(Integer.valueOf(0x80123456), color);
        for (int i = 0; i < 1000; i++) assertSame(color, value.resolve(null, i % 2 == 0));
    }

    @Test public void monetAppliesAlphaAndCachesResourceReadsUntilInvalidated() {
        PaletteContext context = new PaletteContext();
        PaletteColors.Value value = PaletteColors.parse("monet:system_accent3_700:80", null);
        Integer color = value.resolve(context, false);
        assertEquals(Integer.valueOf(0x80123456), color);
        for (int i = 0; i < 1000; i++) assertSame(color, value.resolve(context, false));
        assertEquals(1, context.resources.identifiers);
        assertEquals(1, context.resources.colors);
        context.resources.color = 0xffabcdef;
        assertSame(color, value.resolve(context, false));
        PaletteColors.invalidate();
        assertEquals(Integer.valueOf(0x80abcdef), value.resolve(context, false));
        assertEquals(2, context.resources.identifiers);
        assertEquals(2, context.resources.colors);
    }

    @Test public void monetRefreshesOnThemeAndContextChanges() {
        PaletteContext context = new PaletteContext();
        PaletteColors.Value value = PaletteColors.parse("monet:system_accent3_700", null);
        assertEquals(Integer.valueOf(0xff123456), value.resolve(context, false));
        context.resources.color = 0xffaabbcc;
        assertEquals(Integer.valueOf(0xffaabbcc), value.resolve(context, true));
        PaletteContext next = new PaletteContext();
        next.resources.color = 0xffddeeff;
        assertEquals(Integer.valueOf(0xffddeeff), value.resolve(next, true));
        assertEquals(2, context.resources.colors);
        assertEquals(1, next.resources.colors);
    }

    @Test public void unresolvedMonetUsesFallbackAndRecoversWhenContextArrives() {
        PaletteColors.Value fallback = PaletteColors.parse("#ff009900", null);
        PaletteColors.Value value = PaletteColors.parse("monet:system_accent3_700:00", fallback);
        assertEquals(Integer.valueOf(0xff009900), value.resolve(null, false));
        PaletteContext context = new PaletteContext();
        assertEquals(Integer.valueOf(0x00123456), value.resolve(context, false));
        PaletteColors.Value missing = PaletteColors.parse("monet:missing", fallback);
        assertEquals(Integer.valueOf(0xff009900), missing.resolve(context, false));
        context.resources.fail = true;
        PaletteColors.invalidate();
        assertEquals(Integer.valueOf(0xff009900), value.resolve(context, false));
        context.resources.fail = false;
        PaletteColors.invalidate();
        assertEquals(Integer.valueOf(0x00123456), value.resolve(context, false));
    }

    @Test public void malformedColorsUseGlobalFallback() {
        PaletteColors.Value fallback = PaletteColors.parse("#123456", null);
        for (String raw : new String[]{"none", "", "bad-color", "monet:", "monet:x:",
                "monet:x:GG", "monet:x:FFF", "monet:x:FF:extra"}) {
            assertSame(raw, fallback, PaletteColors.parse(raw, fallback));
            assertNull(raw, PaletteColors.parse(raw, null));
        }
    }

    @Test public void keysShareGlobalPaletteAndResolveSeparateThemeValues() {
        PaletteContext context = new PaletteContext();
        Bridge.attachContext(context);
        Map<String, String> values = symbols();
        values.put("swipe_symbol_color_light", "monet:system_accent3_700:80");
        values.put("swipe_symbol_color_dark", "#ffaabbcc");
        KeyboardConfig snapshot = new KeyboardConfig(values);
        KeyboardConfig.Key key = snapshot.key('C');
        Integer color = key.color(false);
        assertEquals(Integer.valueOf(0x80123456), color);
        assertSame(color, snapshot.key('D').color(false));
        for (int i = 0; i < 1000; i++) assertSame(color, key.color(false));
        assertEquals(1, context.resources.colors);
        assertEquals(Integer.valueOf(0xffaabbcc), key.color(true));
        values.clear();
        assertSame(key, snapshot.key('C'));
        assertSame(color, key.color(false));
        context.resources.color = 0xfffedcba;
        PaletteColors.invalidate();
        assertEquals(Integer.valueOf(0x80fedcba), key.color(false));
    }

    @Test public void perKeyColorsOverrideGlobalAndInvalidOverridesFallBack() {
        PaletteContext context = new PaletteContext();
        Bridge.attachContext(context);
        Map<String, String> values = symbols();
        values.put("swipe_symbol_color_light", "#ff112233");
        values.put("swipe_symbol_color_light_67", "monet:system_accent3_700");
        values.put("swipe_symbol_color_light_68", "bad-color");
        KeyboardConfig snapshot = new KeyboardConfig(values);
        assertEquals(Integer.valueOf(0xff123456), snapshot.key('C').color(false));
        assertEquals(Integer.valueOf(0xff112233), snapshot.key('D').color(false));
        assertNull(snapshot.key('C').color(true));
        assertNull(snapshot.key('A').color(false));
        assertNull(snapshot.key(0).color(false));
    }

    @Test @Config(sdk = 30) public void oldAndroidUsesStaticFallbackWithoutLookingUpMonet() {
        PaletteContext context = new PaletteContext();
        PaletteColors.Value fallback = PaletteColors.parse("#ff112233", null);
        PaletteColors.Value value = PaletteColors.parse("monet:system_accent3_700", fallback);
        assertEquals(Integer.valueOf(0xff112233), value.resolve(context, false));
        assertNull(PaletteColors.parse("monet:system_accent3_700", null).resolve(context, false));
        assertEquals(0, context.resources.identifiers);
    }
}
