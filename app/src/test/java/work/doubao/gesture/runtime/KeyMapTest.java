package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import swipe.NativeManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class KeyMapTest {
    @Before
    public void clear() {
        KeyMap.clear();
    }

    @Test
    public void twentySixKeyCapturesLargestCaptionRectAndMapsAscii() {
        KeyMap.record(0, "A", new Rect(5, 5, 35, 35), 1000, 800); // secondary caption
        KeyMap.record(0, "A", new Rect(0, 300, 100, 420), 1000, 800);
        KeyMap.record(0, "B", new Rect(100, 300, 200, 420), 1000, 800);

        assertEquals('A', KeyMap.lookup(0, 45, 360));
        assertEquals('B', KeyMap.lookup(0, 150, 360));
        assertEquals(0, KeyMap.lookup(0, 450, 360));
        assertEquals('A', KeyMap.ownerAt(0, 50, 315));
        assertEquals('B', KeyMap.ownerAt(0, 150, 315));
    }

    @Test
    public void newestRectangleReplacesOldGeometryAfterKeyboardRebuild() {
        KeyMap.record(0, "C", new Rect(0, 0, 100, 100), 1000, 800);
        KeyMap.record(0, "C", new Rect(0, 40, 80, 110), 800, 640);
        assertEquals('C', KeyMap.lookup(0, 40, 75));
        assertEquals(0, KeyMap.lookup(0, 95, 95));
        assertEquals(0, KeyMap.lookup(0, 90, 90));
    }

    @Test
    public void nineKeyGroupCaptionsMapToDigitKeycodes() {
        KeyMap.record(1, "ABC", new Rect(0, 0, 120, 120), 1000, 800);
        KeyMap.record(1, "@#", new Rect(120, 0, 240, 120), 1000, 800);
        KeyMap.record(1, "WXYZ", new Rect(240, 0, 360, 120), 1000, 800);

        assertEquals(50, KeyMap.lookup(1, 60, 60));
        assertEquals(49, KeyMap.lookup(1, 180, 60));
        assertEquals(57, KeyMap.lookup(1, 300, 60));
    }

    @Test
    public void nineKeyDigitBadgeIsSecondaryWhileLetterGroupIsPrimary() {
        // The 9-key upper badge ("2") shares the group keycode (50), but it is
        // not the primary caption and must stay eligible for up-swipe symbol
        // rewriting.  The primary caption is the letter group itself.
        assertTrue(KeyMap.isMainCaption(1, "ABC"));
        assertTrue(KeyMap.isMainCaption(1, "@#"));
        assertFalse(KeyMap.isMainCaption(1, "2"));
        assertFalse(KeyMap.isMainCaption(1, "1"));
        // 26-key rules are unchanged.
        assertTrue(KeyMap.isMainCaption(0, "A"));
        assertTrue(KeyMap.isMainCaption(0, "c"));
        assertFalse(KeyMap.isMainCaption(0, "1"));
    }

    @Test
    public void nineKeyBadgeAboveGroupResolvesToThatGroupOwner() {
        KeyMap.record(1, "ABC", new Rect(100, 100, 220, 180), 1000, 800);
        KeyMap.record(1, "DEF", new Rect(240, 100, 360, 180), 1000, 800);
        assertEquals(50, KeyMap.ownerAt(1, 110, 80));
        assertEquals(50, KeyMap.lookup(1, 160, 140));
    }

    @Test
    public void keyboardTypesAreIsolatedAndNumbersUnsupported() {
        KeyMap.record(0, "Q", new Rect(0, 0, 100, 100), 1000, 800);
        assertEquals('Q', KeyMap.lookup(0, 50, 50));
        assertEquals(0, KeyMap.lookup(2, 50, 50));
        assertTrue(KeyMap.isNumberBoard(8));
        assertFalse(KeyMap.isSupportedBoard(8));
    }

    @Test
    public void nativeManagerCompatibilityDelegatesToBridgeState() {
        NativeManager.setConfigCache("swipe_down_threshold", "44");
        assertEquals("44", Bridge.getConfig("swipe_down_threshold"));
        NativeManager.setConfigCache("swipe_down_threshold", "none");
        assertEquals("none", Bridge.getConfig("swipe_down_threshold"));
    }

    @Test
    public void englishCaptionCaseTracksShiftCapsState() {
        assertFalse(KeyMap.isUpperCase(2));
        KeyMap.record(2, "A", new Rect(0, 0, 100, 100), 1000, 800);
        assertTrue(KeyMap.isUpperCase(2));
        KeyMap.record(2, "a", new Rect(0, 0, 100, 100), 1000, 800);
        assertFalse(KeyMap.isUpperCase(2));
    }

    public static class FakeBoard {
        int calls, board;
        public int getCurrentKbdType() { calls++; return board; }
    }

    @Test public void mismatchProbesCoalesceWithinFrameButSwitchAndInvalidationRefresh() throws Exception {
        FakeBoard board = new FakeBoard();
        java.lang.reflect.Field cached = Bridge.class.getDeclaredField("cachedJni");
        java.lang.reflect.Field method = Bridge.class.getDeclaredField("mGetCurrentKbdType");
        cached.setAccessible(true);
        method.setAccessible(true);
        Object oldJni = cached.get(null), oldMethod = method.get(null);
        long[] frame = {100};
        android.view.View view = new android.view.View(org.robolectric.RuntimeEnvironment.getApplication()) {
            @Override public long getDrawingTime() { return frame[0]; }
        };
        try {
            cached.set(null, board);
            method.set(null, FakeBoard.class.getMethod("getCurrentKbdType"));
            for (int i = 0; i < 50; i++) assertEquals(0, Bridge.checkDrawBoard(view, 0, 4));
            assertEquals(1, board.calls);
            board.board = 1;
            assertEquals(1, Bridge.checkDrawBoard(view, 0, 1));
            assertEquals(1, Bridge.checkDrawBoard(view, 1, 4));
            frame[0]++;
            assertEquals(1, Bridge.checkDrawBoard(view, 1, 4));
            Bridge.invalidateKbdType();
            board.board = 11;
            assertEquals(11, Bridge.checkDrawBoard(view, 1, 4));
            assertEquals(5, board.calls);
        } finally {
            cached.set(null, oldJni);
            method.set(null, oldMethod);
            Bridge.invalidateKbdType();
        }
    }
}
