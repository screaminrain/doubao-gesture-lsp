package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class HeldGestureReplayTest {
    @Test
    public void isTapGestureHonoursTouchSlopOnBothAxes() {
        assertTrue(RuntimeBootstrap.isTapGesture(0f, 0f, 16f));
        assertTrue(RuntimeBootstrap.isTapGesture(16f, -16f, 16f));
        assertFalse(RuntimeBootstrap.isTapGesture(17f, 0f, 16f));
        assertFalse(RuntimeBootstrap.isTapGesture(0f, -60f, 16f));
    }

    @Test
    public void symbolCommitSkipsStopInputOnlyWhenSelectionExists() {
        assertFalse(RuntimeBootstrap.shouldStopInputBeforeSymbolCommit(true));
        assertTrue(RuntimeBootstrap.shouldStopInputBeforeSymbolCommit(false));
    }

    @Test
    public void nativeUpSwipeReplayUsesFreshTimestampsAndMovedUpCoordinates() {
        long now = System.currentTimeMillis();
        List<MotionEvent> events = RuntimeBootstrap.buildHeldReplayEvents(
                now, 100f, 500f, 106f, 380f, 0, 103f, 440f, true);
        try {
            assertEquals(7, events.size());
            MotionEvent down = events.get(0);
            MotionEvent move = events.get(1);
            MotionEvent up = events.get(2);
            assertEquals(MotionEvent.ACTION_DOWN, down.getActionMasked());
            assertEquals(MotionEvent.ACTION_MOVE, move.getActionMasked());
            assertEquals(MotionEvent.ACTION_MOVE, up.getActionMasked());
            MotionEvent last = events.get(events.size() - 1);
            assertEquals(MotionEvent.ACTION_UP, last.getActionMasked());

            long delta = last.getEventTime() - down.getEventTime();
            assertTrue("delta=" + delta, delta >= 0L && delta <= 240L);
            assertTrue(down.getDownTime() >= now - 1000L);
            assertEquals(down.getDownTime(), last.getDownTime());
            assertEquals(500f, down.getY(), 0.01f);
            assertEquals(380f, last.getY(), 0.01f);
            assertTrue(move.getY() < down.getY());
            for (int i = 1; i < events.size(); i++) {
                assertTrue(events.get(i).getEventTime() >= events.get(i - 1).getEventTime());
            }
        } finally {
            for (MotionEvent event : events) event.recycle();
        }
    }

    @Test
    public void upwardSwipeOnMoveSelectKeyNeverStartsDirectMoveDrag() {
        // Upward 20dp (beyond lateral 15dp move threshold, below 30dp swipe threshold).
        assertFalse(RuntimeBootstrap.shouldStartMoveDrag(2f, -20f, false, 15f, 8f));
        // Diagonal upward drift with large horizontal component must also stay swipe.
        assertFalse(RuntimeBootstrap.shouldStartMoveDrag(25f, -20f, false, 15f, 8f));
        assertFalse(RuntimeBootstrap.shouldStartMoveDrag(25f, -20f, true, 15f, 8f));
        // Once upwardLocked is set, even pure horizontal movement cannot start it.
        assertFalse(RuntimeBootstrap.shouldStartMoveDrag(60f, 1f, true, 15f, 8f));
    }

    @Test
    public void lateralDragStillStartsDirectMoveDrag() {
        assertTrue(RuntimeBootstrap.shouldStartMoveDrag(20f, 2f, false, 15f, 8f));
        assertTrue(RuntimeBootstrap.shouldStartMoveDrag(-20f, 1f, false, 15f, 8f));
        assertFalse(RuntimeBootstrap.shouldStartMoveDrag(10f, 0f, false, 15f, 8f));
        // Downward movement is reserved for the configured down action.
        assertFalse(RuntimeBootstrap.shouldStartMoveDrag(20f, 30f, false, 15f, 8f));
    }

    @Test
    public void holdDownOnlyForComposingPreeditInEditorKeepsNormalSelectionAnimations() {
        // Normal selected text without in-editor pinyin preedit: deliver real-time
        // DOWN/MOVE/UP so host press bubbles and native up-swipe animation work.
        java.util.concurrent.atomic.AtomicInteger reads = new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.BooleanSupplier selected = () -> { reads.incrementAndGet(); return true; };
        for (int i = 0; i < 1000; i++) {
            assertFalse(RuntimeBootstrap.shouldQuerySelection(false, selected));
        }
        assertEquals(0, reads.get());
        assertTrue(RuntimeBootstrap.shouldQuerySelection(true, selected));
        assertEquals(1, reads.get());
        assertFalse(RuntimeBootstrap.shouldQuerySelection(true, () -> false));
    }

    @Test
    public void tapReplayKeepsOriginalKeyCoordinates() {
        long now = System.currentTimeMillis();
        List<MotionEvent> events = RuntimeBootstrap.buildHeldReplayEvents(
                now, 100f, 500f, 100f, 500f, 0, false);
        try {
            assertEquals(2, events.size());
            assertEquals(MotionEvent.ACTION_DOWN, events.get(0).getActionMasked());
            assertEquals(MotionEvent.ACTION_UP, events.get(1).getActionMasked());
            assertEquals(100f, events.get(1).getX(), 0.01f);
            assertEquals(500f, events.get(1).getY(), 0.01f);
            assertTrue(events.get(1).getEventTime() - events.get(0).getEventTime() <= 240L);
        } finally {
            for (MotionEvent event : events) event.recycle();
        }
    }
}
