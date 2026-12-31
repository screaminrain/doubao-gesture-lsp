package swipe;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MoveStepperTest {
    private final MoveStepper stepper = new MoveStepper();

    @Test public void fixedSpeedsThrottleAndKeepPendingTravel() {
        checkInterval("fine", 60, 1);
        checkInterval("none", 60, 1);
        checkInterval("unknown", 60, 1);
        checkInterval(null, 60, 1);
        checkInterval("normal", 40, 1);
        checkInterval("fast", 25, 1);
    }

    @Test public void adaptiveAcceleratesWithAccumulatedDistance() {
        checkInterval("adaptive", 60, 1);
        checkInterval("adaptive", 40, 2);
        checkInterval("adaptive", 25, 3);
    }

    private void checkInterval(String speed, int interval, int cells) {
        stepper.reset(0, 0, speed, 0);
        assertEquals(1, stepper.dragTo(15, 0, 25, 15, 0));
        assertEquals(0, stepper.byDelta(15 * cells, 0, 25, 15, interval - 1));
        assertEquals(1, stepper.byDelta(1, 0, 25, 15, interval));
        assertEquals(3, stepper.direction);
    }

    @Test public void fractionalTravelSurvivesAndOrthogonalDriftIsDropped() {
        stepper.reset(80, 50, "fine", 0);
        assertEquals(0, stepper.dragTo(70, 44, 25, 15, 1));
        assertEquals(1, stepper.dragTo(58, 31, 25, 15, 2));
        assertEquals(2, stepper.direction);
        assertEquals(1, stepper.dragTo(50, 24, 25, 15, 62));
        assertEquals(2, stepper.direction);
        assertEquals(0, stepper.dragTo(50, 0, 25, 15, 122));
        assertEquals(1, stepper.dragTo(50, -1, 25, 15, 123));
        assertEquals(0, stepper.direction);
    }

    @Test public void turningBackOrSwitchingAxisCancelsQueuedKeys() {
        stepper.reset(0, 0, "fine", 0);
        assertEquals(1, stepper.byDelta(15, 0, 25, 15, 0));
        assertEquals(0, stepper.byDelta(30, 0, 25, 15, 10));
        assertEquals(0, stepper.byDelta(-1, 0, 25, 15, 60));
        assertEquals(1, stepper.byDelta(-14, 0, 25, 15, 61));
        assertEquals(2, stepper.direction);
        assertEquals(0, stepper.byDelta(-30, 0, 25, 15, 70));
        assertEquals(1, stepper.byDelta(0, 25, 25, 15, 121));
        assertEquals(1, stepper.direction);
    }

    @Test public void burstAndBacklogAreBoundedAndStationaryTouchesCannotRepeat() {
        stepper.reset(0, 0, "fast", 0);
        assertEquals(2, stepper.dragTo(1500, 0, 25, 15, 200));
        assertEquals(0, stepper.dragTo(1500, 0, 25, 15, 400));
        assertEquals(2, stepper.dragTo(1501, 0, 25, 15, 500));
        assertEquals(0, stepper.dragTo(1502, 0, 25, 15, 600));
    }

    @Test public void defaultRemainsOneStepPerIntervalAfterLongDragGap() {
        stepper.reset(0, 0, "fine", 0);
        assertEquals(1, stepper.dragTo(150, 0, 25, 15, 1_000));
        assertEquals(0, stepper.dragTo(151, 0, 25, 15, 1_059));
        assertEquals(1, stepper.dragTo(152, 0, 25, 15, 1_060));
    }

    @Test public void stopBlocksEveryEntryUntilResetAndDropsRemainders() {
        stepper.reset(0, 0, "normal", 0);
        assertEquals(1, stepper.dragTo(44, 0, 25, 15, 1));
        stepper.stop();
        assertEquals(0, stepper.dragTo(90, 0, 25, 15, 100));
        assertEquals(0, stepper.byDelta(90, 0, 25, 15, 200));
        assertEquals(0, stepper.singleStep(3, 300));
        stepper.reset(10, 50, "normal", 300);
        assertEquals(0, stepper.dragTo(11, 50, 25, 15, 300));
        assertEquals(1, stepper.dragTo(25, 50, 25, 15, 301));
        assertEquals(0, stepper.singleStep(3, 340));
        assertEquals(1, stepper.singleStep(3, 341));
    }
}
