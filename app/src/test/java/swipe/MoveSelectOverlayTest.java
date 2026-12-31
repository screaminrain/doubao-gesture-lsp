package swipe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.InputConnection;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, shadows = MoveSelectOverlayTest.ConfigShadow.class)
public class MoveSelectOverlayTest {
    private static String speed;
    private final List<KeyEvent> events = new ArrayList<>();
    private MoveSelectOverlay overlay;
    private InputConnection editor;

    @Implements(value = SwipeManager.class, isInAndroidSdk = false)
    public static class ConfigShadow {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String getConfigValue(String key) {
            return "move_speed".equals(key) ? speed : "none";
        }
    }

    @Before public void prepare() {
        speed = "none";
        android.view.View target = new android.view.View(RuntimeEnvironment.getApplication());
        editor = new BaseInputConnection(target, true) {
                @Override public boolean sendKeyEvent(KeyEvent event) {
                    events.add(event);
                    return true;
                }
        };
        overlay = new MoveSelectOverlay(RuntimeEnvironment.getApplication()) {
            @Override InputConnection currentInputConnection() { return editor; }
        };
    }

    @Test public void directDragReadsSpeedAtResetAndSendsBothStepsWithShift() {
        speed = "fast";
        overlay.selectMode = true;
        overlay.LastMoveReset(100, 0);
        speed = "fine";
        overlay.dragTo(85, 0, 25, 15);
        ShadowSystemClock.advanceBy(Duration.ofMillis(50));
        overlay.dragTo(55, 0, 25, 15);
        overlay.endSelectMode();
        overlay.endSelectMode();
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        overlay.dragTo(0, 0, 25, 15);
        assertEquals(8, events.size());
        check(0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, false);
        for (int i = 1; i < 7; i += 2) {
            check(i, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, true);
            check(i + 1, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT, true);
        }
        check(7, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, false);
    }

    @Test public void overlayTouchHonorsDefaultsAndStopsOnMultiTouchUpOrCancel() {
        for (int action : new int[]{MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL}) {
            events.clear();
            touch(MotionEvent.ACTION_DOWN, 0, 0);
            touch(MotionEvent.ACTION_MOVE, 0, 24);
            assertTrue(events.isEmpty());
            touch(MotionEvent.ACTION_MOVE, 0, 25);
            touch(action, 0, 25);
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
            touch(MotionEvent.ACTION_MOVE, 100, 25);
            assertEquals(2, events.size());
            check(0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, false);
            check(1, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, false);
        }
    }

    @Test public void editorSwitchReleasesShiftOnOriginalConnectionAndStopsMovement() {
        overlay.selectMode = true;
        overlay.LastMoveReset(0, 0);
        overlay.dragTo(15, 0, 25, 15);
        assertEquals(3, events.size());
        List<KeyEvent> otherEvents = new ArrayList<>();
        editor = new BaseInputConnection(overlay, true) {
            @Override public boolean sendKeyEvent(KeyEvent event) { otherEvents.add(event); return true; }
        };
        ShadowSystemClock.advanceBy(Duration.ofMillis(60));
        overlay.dragTo(30, 0, 25, 15);
        assertEquals(4, events.size());
        check(3, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, false);
        assertTrue(otherEvents.isEmpty());
        ShadowSystemClock.advanceBy(Duration.ofMillis(60));
        overlay.dragTo(60, 0, 25, 15);
        assertTrue(otherEvents.isEmpty());
        overlay.endSelectMode();
        assertEquals(4, events.size());
    }

    @Test public void cursorDragCannotContinueInAnotherEditor() {
        overlay.LastMoveReset(0, 0);
        overlay.dragTo(15, 0, 25, 15);
        assertEquals(2, events.size());
        List<KeyEvent> otherEvents = new ArrayList<>();
        editor = new BaseInputConnection(overlay, true) {
            @Override public boolean sendKeyEvent(KeyEvent event) { otherEvents.add(event); return true; }
        };
        ShadowSystemClock.advanceBy(Duration.ofMillis(60));
        overlay.dragTo(30, 0, 25, 15);
        assertTrue(otherEvents.isEmpty());
        overlay.LastMoveReset(50, 0);
        overlay.dragTo(65, 0, 25, 15);
        assertEquals(2, otherEvents.size());
    }

    @Test public void freshDownAndDetachReleaseShiftExactlyOnce() {
        overlay.selectMode = true;
        overlay.LastMoveReset(0, 0);
        overlay.dragTo(15, 0, 25, 15);
        overlay.LastMoveReset(50, 0);
        assertEquals(4, events.size());
        check(3, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, false);
        overlay.dragTo(65, 0, 25, 15);
        overlay.onDetachedFromWindow();
        overlay.endSelectMode();
        assertEquals(8, events.size());
        check(7, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, false);
    }

    private void touch(int action, int x, int y) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, x, y, 0);
        try { assertTrue(overlay.onTouchEvent(event)); }
        finally { event.recycle(); }
    }

    private void check(int index, int action, int code, boolean shift) {
        KeyEvent event = events.get(index);
        assertEquals(action, event.getAction());
        assertEquals(code, event.getKeyCode());
        assertEquals(shift, event.isShiftPressed());
    }
}
