package swipe;

import android.content.Context;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.InputConnection;
import com.bytedance.android.doubaoime.ImeService;
import com.bytedance.android.doubaoime.KeyboardJni;

public class MoveSelectOverlay extends View {
    public boolean selectMode;
    private float thresholdLR;
    private float thresholdUD;
    private final MoveStepper stepper = new MoveStepper();
    private InputConnection gestureEditor, selectionEditor;

    public MoveSelectOverlay(Context context) {
        super(context);
        // Older callers start with MoveSelectStep or stepByDelta without a DOWN event.
        stepper.reset(0, 0, SwipeManager.getConfigValue("move_speed"), SystemClock.uptimeMillis());
    }

    public void LastMoveReset(float x, float y) {
        endSelectMode();
        stepper.reset(x, y, SwipeManager.getConfigValue("move_speed"), SystemClock.uptimeMillis());
    }

    public void dragTo(float x, float y, float thresholdUdPx, float thresholdLrPx) {
        sendSteps(stepper.dragTo(x, y, thresholdUdPx, thresholdLrPx, SystemClock.uptimeMillis()));
    }

    public void stepByDelta(float dx, float dy, float thresholdUdPx, float thresholdLrPx) {
        sendSteps(stepper.byDelta(dx, dy, thresholdUdPx, thresholdLrPx, SystemClock.uptimeMillis()));
    }

    public void MoveSelectStep(int direction) {
        sendSteps(stepper.singleStep(direction, SystemClock.uptimeMillis()));
    }

    InputConnection currentInputConnection() {
        ImeService service = KeyboardJni.getService();
        return service == null ? null : service.getCurrentInputConnection();
    }

    private void sendSteps(int count) {
        if (count == 0) return;
        InputConnection ic = currentInputConnection();
        if (ic == null || (gestureEditor != null && gestureEditor != ic)) {
            endSelectMode();
            return;
        }
        gestureEditor = ic;
        int keyCode = switch (stepper.direction) {
            case 0 -> KeyEvent.KEYCODE_DPAD_UP;
            case 1 -> KeyEvent.KEYCODE_DPAD_DOWN;
            case 2 -> KeyEvent.KEYCODE_DPAD_LEFT;
            default -> KeyEvent.KEYCODE_DPAD_RIGHT;
        };
        // Hold SHIFT across consecutive steps so the selection keeps its original anchor.
        if (selectMode && selectionEditor == null) {
            selectionEditor = ic;
            sendKey(ic, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0);
        }
        int meta = selectMode ? KeyEvent.META_SHIFT_ON : 0;
        for (int i = 0; i < count; i++) {
            sendKey(ic, KeyEvent.ACTION_DOWN, keyCode, meta);
            sendKey(ic, KeyEvent.ACTION_UP, keyCode, meta);
        }
    }

    private static void sendKey(InputConnection ic, int action, int keyCode, int meta) {
        long now = SystemClock.uptimeMillis();
        ic.sendKeyEvent(new KeyEvent(now, now, action, keyCode, 0, meta, -1, keyCode, 6));
    }

    public void endSelectMode() {
        stepper.stop();
        gestureEditor = null;
        InputConnection ic = selectionEditor;
        selectionEditor = null;
        if (ic == null) return;
        try {
            sendKey(ic, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0);
        } catch (Throwable ignored) {
            // The editor may already have disconnected during teardown.
        }
    }

    @Override protected void onDetachedFromWindow() {
        endSelectMode();
        super.onDetachedFromWindow();
    }

    private static float threshold(String key, float fallback) {
        String raw = SwipeManager.getConfigValue(key);
        if (raw == null || "none".equals(raw)) return fallback;
        try {
            float value = Float.parseFloat(raw);
            return Float.isFinite(value) ? Math.max(1f, value) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                thresholdUD = threshold("move_threshold_ud", 25f);
                thresholdLR = threshold("move_threshold_lr", 15f);
                LastMoveReset(event.getX(), event.getY());
                break;
            case MotionEvent.ACTION_MOVE:
                dragTo(event.getX(), event.getY(), thresholdUD, thresholdLR);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                endSelectMode();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                endSelectMode();
                ViewParent parent = getParent();
                if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(this);
                break;
        }
        return true;
    }
}
