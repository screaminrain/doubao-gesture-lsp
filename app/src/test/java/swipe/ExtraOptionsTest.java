package swipe;

import static org.junit.Assert.*;
import android.app.Activity;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import work.doubao.gesture.runtime.SettingsStyle;
import work.doubao.gesture.runtime.PerformanceDiagnostics;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, shadows = ExtraOptionsTest.Preferences.class)
public class ExtraOptionsTest {
    private static String saved;
    @Implements(value = SwipeManager.class, isInAndroidSdk = false)
    public static class Preferences {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String getConfigValue(String key) { return saved; }
        @Implementation protected static void saveSwipeConfig(String key, String value) {
            assertEquals("move_speed", key);
            saved = value;
        }
    }

    @After public void clear() { PerformanceDiagnostics.clear(); }

    @Test public void monetPickerMapsEverySystemPaletteAndTone() {
        String[] labels = {"强调色1", "强调色2", "强调色3", "中性色1", "中性色2"};
        String[] prefixes = {"system_accent1", "system_accent2", "system_accent3",
                "system_neutral1", "system_neutral2"};
        String[] tones = {"0", "10", "50", "100", "200", "300", "400",
                "500", "600", "700", "800", "900", "1000"};
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int prefix = 0; prefix < prefixes.length; prefix++) {
            assertEquals(labels[prefix], SwipeSettingsUI.getMonetPrefixLabel(prefix));
            assertEquals(prefixes[prefix], SwipeSettingsUI.getMonetPrefixName(prefix));
            for (int tone = 0; tone < tones.length; tone++) {
                assertEquals(tones[tone], SwipeSettingsUI.getMonetToneName(tone));
                String name = SwipeSettingsUI.getMonetColorName(prefix, tone);
                assertEquals(prefixes[prefix] + "_" + tones[tone], name);
                assertTrue(names.add(name));
            }
        }
        assertEquals(65, names.size());
    }

    @Test public void monetPickerKeepsDefaultToneAndSafeIndices() {
        assertEquals("system_accent1_100", SwipeSettingsUI.getMonetColorName(0, 3));
        for (int index : new int[]{-1, 13, Integer.MAX_VALUE}) {
            assertEquals("强调色1", SwipeSettingsUI.getMonetPrefixLabel(index));
            assertEquals("system_accent1", SwipeSettingsUI.getMonetPrefixName(index));
            assertEquals("100", SwipeSettingsUI.getMonetToneName(index));
        }
    }

    @Test public void speedPickerDoesNotWriteOnOpenAndPersistsOnlyChosenSpeed() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SettingsStyle ui = new SettingsStyle(activity);
        LinearLayout group = ui.stack();
        saved = "none";
        SwipeSettingsUI.speedPicker(ui, group);
        LinearLayout header = (LinearLayout) group.getChildAt(0);
        LinearLayout options = (LinearLayout) group.getChildAt(1);
        assertEquals(LinearLayout.GONE, options.getVisibility());
        assertTrue(header.performClick());
        assertEquals(LinearLayout.VISIBLE, options.getVisibility());
        assertTrue(options.getChildAt(0).isSelected());
        assertEquals("none", saved);
        assertTrue(options.getChildAt(3).performClick());
        assertEquals("adaptive", saved);
        assertEquals("自适应", ((TextView) header.getChildAt(1)).getText().toString());
        assertEquals(LinearLayout.GONE, options.getVisibility());
        assertTrue(header.performClick());
        assertTrue(options.getChildAt(3).isSelected());
        assertFalse(options.getChildAt(0).isSelected());
    }
}
