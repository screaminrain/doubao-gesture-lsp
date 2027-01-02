package work.doubao.gesture.runtime;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import work.doubao.gesture.SettingsActivity;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsAugmentTest {
    @Test
    public void backupFilterIncludesGestureAndAppearanceButNotUnrelatedSettings() {
        assertTrue(SettingsAugment.isSwipeKey("67"));
        assertTrue(SettingsAugment.isSwipeKey("52"));
        assertTrue(SettingsAugment.isSwipeKey("label_67"));
        assertTrue(SettingsAugment.isSwipeKey("swipe_symbol_67"));
        assertTrue(SettingsAugment.isSwipeKey("swipe_symbol_display_67"));
        assertTrue(SettingsAugment.isSwipeKey("swipe_custom_command_67"));
        assertTrue(SettingsAugment.isSwipeKey("swipe_label_color_light_67"));
        assertTrue(SettingsAugment.isSwipeKey("show_swipe_label"));
        assertTrue(SettingsAugment.isSwipeKey("swipe_down_threshold"));
        assertTrue(SettingsAugment.isSwipeKey("move_speed"));
        assertFalse(SettingsAugment.isSwipeKey("move_speed_fake"));
        assertFalse(SettingsAugment.isSwipeKey("ai_api_key"));
        assertFalse(SettingsAugment.isSwipeKey("toolbar_enabled"));
        assertFalse(SettingsAugment.isSwipeKey("blur_enabled"));
        assertFalse(SettingsAugment.isSwipeKey("100"));
    }

    @Test
    public void backupSectionRendersTwoButtons() {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        LinearLayout parent = new LinearLayout(activity);
        SettingsAugment.addBackupSection(parent, activity);
        assertTrue("content must be moved below the status-bar inset", parent.getPaddingTop() > 0);
        ViewGroup card = null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof ViewGroup && containsButton((ViewGroup) child, "备份配置")) {
                card = (ViewGroup) child;
                break;
            }
        }
        assertNotNull("backup card must still be present below the spacer", card);
        assertTrue(containsButton(card, "恢复配置"));
    }

    @Test public void invalidBackupsNeverClearExistingPreferences() throws Exception {
        android.content.SharedPreferences prefs = org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("test-invalid-backup", 0);
        prefs.edit().putString("67", "copy").putString("move_speed", "normal").commit();
        for (org.json.JSONObject bad : new org.json.JSONObject[]{
                new org.json.JSONObject(),
                new org.json.JSONObject().put("swipe_symbol_fake", "bad"),
                new org.json.JSONObject().put("68", "copy").put("69", 42),
                new org.json.JSONObject().put("68", "copy").put("move_speed", "turbo"),
                new org.json.JSONObject().put("move_speed", 25),
                new org.json.JSONObject().put("move_threshold_lr", "NaN")}) {
            org.junit.Assert.assertThrows(IllegalArgumentException.class,
                    () -> SettingsAugment.restoreValues(prefs, bad, true));
            org.junit.Assert.assertEquals("copy", prefs.getString("67", ""));
            assertEquals("normal", prefs.getString("move_speed", ""));
            assertFalse(prefs.contains("68"));
        }
    }

    @Test public void restorePreservesLegacyThresholdsAndReplacesNewOnes() throws Exception {
        android.content.SharedPreferences prefs = org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("test-versioned-backup", 0);
        prefs.edit().putString("67", "copy").putString("move_threshold_lr", "9")
                .putString("move_speed", "fast").putString("clipboard_auto_close", "true").commit();
        org.json.JSONObject values = new org.json.JSONObject().put("swipe_symbol_52", "@");
        SettingsAugment.restoreValues(prefs, values, false);
        assertFalse(prefs.contains("67"));
        org.junit.Assert.assertEquals("9", prefs.getString("move_threshold_lr", ""));
        assertEquals("fast", prefs.getString("move_speed", ""));
        SettingsAugment.restoreValues(prefs, values.put("move_threshold_ud", "28"), true);
        assertEquals("fast", prefs.getString("move_speed", ""));
        assertFalse(prefs.contains("move_threshold_lr"));
        org.junit.Assert.assertEquals("28", prefs.getString("move_threshold_ud", ""));
        org.junit.Assert.assertEquals("true", prefs.getString("clipboard_auto_close", ""));
    }

    @Test public void speedBackupWritesImplicitDefaultAndRestoresEachMode() throws Exception {
        android.content.SharedPreferences source = org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("speed-source", 0);
        android.content.SharedPreferences target = org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences("speed-target", 0);
        source.edit().putString("67", "copy").commit();
        target.edit().putString("move_speed", "adaptive").commit();
        org.json.JSONObject values = SettingsAugment.exportValues(source);
        assertEquals("fine", values.getString("move_speed"));
        assertFalse(source.contains("move_speed"));
        SettingsAugment.restoreValues(target, values, true);
        assertEquals("fine", target.getString("move_speed", ""));
        for (String speed : new String[]{"normal", "fast", "adaptive", "fine"}) {
            source.edit().putString("move_speed", speed).commit();
            values = SettingsAugment.exportValues(source);
            assertEquals(speed, values.getString("move_speed"));
            SettingsAugment.restoreValues(target, values, true);
            assertEquals(speed, target.getString("move_speed", ""));
        }
    }

    @Test public void filePickerResultSurvivesActivityRecreation() {
        SettingsActivity first = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        LinearLayout parent = new LinearLayout(first);
        SettingsAugment.addBackupSection(parent, first);
        Button export = findButton(parent, "备份配置");
        assertNotNull(export);
        export.performClick();

        SettingsActivity recreated =
                Robolectric.buildActivity(SettingsActivity.class).setup().get();
        assertTrue(SettingsAugment.onActivityResult(
                recreated, 0x4745, android.app.Activity.RESULT_CANCELED, null));
        assertFalse(SettingsAugment.onActivityResult(
                recreated, 0x4745, android.app.Activity.RESULT_CANCELED, null));
    }

    private static boolean containsButton(ViewGroup group, String label) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Button && label.contentEquals(((Button) child).getText())) return true;
            if (child instanceof ViewGroup && containsButton((ViewGroup) child, label)) return true;
        }
        return false;
    }

    private static Button findButton(ViewGroup group, String label) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Button && label.contentEquals(((Button) child).getText())) {
                return (Button) child;
            }
            if (child instanceof ViewGroup) {
                Button found = findButton((ViewGroup) child, label);
                if (found != null) return found;
            }
        }
        return null;
    }
}
