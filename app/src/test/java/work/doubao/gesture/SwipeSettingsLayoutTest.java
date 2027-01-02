package work.doubao.gesture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import swipe.SwipeSettingsUI;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SwipeSettingsLayoutTest {
    @Test
    public void twentySixKeyPanelShowsAllThreeRowsAcrossDensities() throws Exception {
        float[] densities = {2.0f, 2.75f, 3.0f, 4.0f, 5.0f};
        float[] fontScales = {1.0f, 1.3f};
        for (float density : densities) {
            for (float fontScale : fontScales) {
                assertLayout(density, fontScale);
            }
        }
    }

    private static void assertLayout(float density, float fontScale) throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Configuration cfg = new Configuration(activity.getResources().getConfiguration());
        cfg.densityDpi = Math.round(density * 160);
        cfg.fontScale = fontScale;
        activity.getResources().updateConfiguration(cfg, activity.getResources().getDisplayMetrics());

        SwipeSettingsUI.createSettingsUI(activity);
        ViewGroup root = activity.findViewById(android.R.id.content);
        assertTrue(((View) find(root, "按键配置").getParent()).performClick());
        TextView tab = find(root, "26 键");
        assertTrue(tab.performClick());
        assertTrue(tab.isSelected());
        measureExact(root, 1080, 2400);
        TextView q = find(root, "Q");
        assertTrue(q.isShown());
        LinearLayout rows = (LinearLayout) q.getParent().getParent().getParent().getParent();
        assertEquals(3, rows.getChildCount());
        String[] expected = {"QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"};
        int previousBottom = 0;
        for (int r = 0; r < 3; r++) {
            LinearLayout row = (LinearLayout) rows.getChildAt(r);
            assertTrue("row " + r + " must be visible, density=" + density,
                    row.getHeight() > density * 20 && row.getHeight() < density * 120);
            assertTrue("row " + r + " must sit directly below previous row, density=" + density,
                    row.getTop() >= previousBottom && row.getTop() - previousBottom < density * 20);
            previousBottom = row.getBottom();

            StringBuilder letters = new StringBuilder();
            int prevLeft = -1;
            int expectedStep = 0;
            for (int c = 0; c < row.getChildCount(); c++) {
                View cell = row.getChildAt(c);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cell.getLayoutParams();
                if (lp.weight > 0f && cell.getClass().equals(View.class)) continue;
                ViewGroup inner = (ViewGroup) ((ViewGroup) cell).getChildAt(0);
                letters.append(((TextView) inner.getChildAt(1)).getText());
                if (prevLeft >= 0) {
                    int step = cell.getLeft() - prevLeft;
                    if (expectedStep == 0) expectedStep = step;
                    assertEquals("adjacent key pitch should be uniform at density=" + density,
                            expectedStep, step, density * 2f);
                }
                prevLeft = cell.getLeft();
            }
            assertEquals(expected[r], letters.toString());
        }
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

    private static void measureExact(View view, int width, int height) {
        int ws = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int hs = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY);
        view.measure(ws, hs);
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }
}
