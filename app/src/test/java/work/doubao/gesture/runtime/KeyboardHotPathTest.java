package work.doubao.gesture.runtime;

import static org.junit.Assert.*;

import android.graphics.Rect;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import de.robv.android.xposed.XC_MethodHook;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "mdpi")
public class KeyboardHotPathTest {
    private static int dispatched;
    public static void recordSwipe(int code) { dispatched++; assertEquals('C', code); }
    private final Map<Field, Object> saved = new HashMap<>();
    private Method handler;
    private View view;
    private static int originalCalls;
    private static int failReplayAction;
    private static boolean failCancel;
    private static final List<MotionEvent> replayedEvents = new ArrayList<>();
    private static Object replayTarget;

    @After public void reset() throws Exception {
        for (Map.Entry<Field, Object> entry : saved.entrySet()) entry.getKey().set(null, entry.getValue());
        clearReplayedEvents();
        replayTarget = null;
        Editor.instance = null;
        Bridge.replaceConfig(Collections.emptyMap());
        Bridge.invalidateKbdType();
        Bridge.resetCurrentKeycode();
        KeyMap.clear();
    }

    @Test public void snapshotIsReusedAndRestoreDropsMissingSymbolsAndCommands() {
        Map<String, String> prefs = new HashMap<>();
        prefs.put("67", "copyall");
        prefs.put("swipe_custom_command_67", "moveselect");
        prefs.put("swipe_symbol_67", "@");
        prefs.put("swipe_symbol_display_67", "AT");
        prefs.put("swipe_symbol_size", "24");
        prefs.put("swipe_symbol_offset_x_67", "-3");
        prefs.put("swipe_symbol_color_light", "#ff0000");
        Bridge.replaceConfig(prefs);
        KeyboardConfig.Key key = Bridge.keyboardConfig().key('C');
        assertEquals("moveselect", key.action);
        assertEquals("@", key.symbol);
        assertEquals("AT", key.display);
        assertEquals(24, key.size);
        assertEquals(-3, key.offsetX);
        assertEquals(Integer.valueOf(0xffff0000), key.light);
        for (int i = 0; i < 1000; i++) assertSame(key, Bridge.keyboardConfig().key('C'));
        prefs.clear();
        assertTrue(Bridge.hasSwipeSymbols());
        Bridge.replaceConfig(Collections.singletonMap("67", "copyall"));
        assertFalse(Bridge.hasSwipeSymbols());
        assertEquals("none", Bridge.getConfig("swipe_symbol_67"));
        assertEquals("copyall", Bridge.keyboardConfig().key('C').action);
        assertEquals("", Bridge.keyboardConfig().key('C').symbol);
    }

    @Test public void malformedAndUnsetDistancesUseDefaults() {
        Bridge.putConfig("swipe_down_threshold", "NaN");
        Bridge.putConfig("move_threshold_lr", "oops");
        Bridge.putConfig("move_threshold_ud", "none");
        KeyboardConfig c = Bridge.keyboardConfig();
        assertEquals(30f, c.swipeDp, 0f);
        assertEquals(15f, c.horizontalDp, 0f);
        assertEquals(25f, c.verticalDp, 0f);
        Bridge.putConfig("swipe_down_threshold", "18.5");
        assertEquals(18.5f, Bridge.keyboardConfig().swipeDp, 0f);
        assertEquals(30f, c.swipeDp, 0f);
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static boolean send(Method handler, View view, int action, int y) throws Exception {
        return send(handler, view, MotionEvent.obtain(0, 1, action, 50f, y, 0));
    }

    private static boolean send(Method handler, View view, MotionEvent event) throws Exception {
        int action = event.getAction();
        XC_MethodHook.MethodHookParam p = new XC_MethodHook.MethodHookParam();
        p.thisObject = view;
        p.args = new Object[]{event};
        try {
            handler.invoke(null, view, event, p);
            if (p.args[0] != event) {
                assertEquals(MotionEvent.ACTION_MOVE, action);
                assertEquals(MotionEvent.ACTION_CANCEL, ((MotionEvent) p.args[0]).getAction());
                assertFalse("the native host must receive the replacement CANCEL", p.returnEarly);
                return true;
            }
            if (p.returnEarly) assertEquals(Boolean.TRUE, p.getResult());
            return p.returnEarly;
        } finally {
            try {
                RuntimeBootstrap.recycleReplacement(p);
                assertSame(event, p.args[0]);
                assertEquals(action, event.getAction());
            } finally {
                event.recycle();
            }
        }
    }

    private void override(Class<?> owner, String name, Object value) throws Exception {
        Field f = field(owner, name);
        if (!saved.containsKey(f)) saved.put(f, f.get(null));
        f.set(null, value);
    }

    // Exercise the real preedit and selection checks without a host IME or native library.
    public static final class Editor extends BaseInputConnection {
        public static Editor instance;
        Editor(View view) { super(view, true); }
        public static Editor getService() { return instance; }
        public Editor getInternalEditorIC() { return this; }
        public Editor getCurrentInputConnection() { return this; }
        public static boolean hasPreedit() { return true; }
        @Override public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
            ExtractedText text = new ExtractedText();
            text.text = "abc";
            text.selectionStart = 1;
            text.selectionEnd = 2;
            return text;
        }
    }

    public static Object invokeOriginal(Member method, Object target, Object[] args) {
        originalCalls++;
        // The real original method can return true after only queuing DOWN.
        return Boolean.TRUE;
    }

    public static final class ReplayView extends View {
        ReplayView() { super(RuntimeEnvironment.getApplication()); }

        public void replayHostPinyinTouch(MotionEvent event, int key) {
            assertEquals(0, key);
            replayTarget = this;
            replayedEvents.add(MotionEvent.obtain(event));
            int action = event.getActionMasked();
            if (action == failReplayAction || (failCancel && action == MotionEvent.ACTION_CANCEL)) {
                // Model failure after the host has already observed the event.
                throw new IllegalStateException("host replay failed");
            }
        }
    }

    private static void clearReplayedEvents() {
        for (MotionEvent event : replayedEvents) event.recycle();
        replayedEvents.clear();
    }

    private void prepareTouch(boolean hold) throws Exception {
        view = new ReplayView();
        handler = RuntimeBootstrap.class.getDeclaredMethod("onKeyboardTouch", View.class,
                MotionEvent.class, XC_MethodHook.MethodHookParam.class);
        handler.setAccessible(true);
        dispatched = originalCalls = 0;
        failReplayAction = -1;
        failCancel = false;
        clearReplayedEvents();
        override(RuntimeBootstrap.class, "mExecuteSwipe", getClass().getMethod("recordSwipe", int.class));
        KeyMap.record(0, "C", new Rect(0, 0, 100, 100), 500, 300);
        Bridge.putConfig("67", "copyall");
        if (hold) {
            Editor.instance = new Editor(view);
            override(RuntimeBootstrap.class, "targetLoader", getClass().getClassLoader());
            override(RuntimeBootstrap.class, "mOnTouchEvent", View.class.getMethod("onTouchEvent", MotionEvent.class));
            override(RuntimeBootstrap.class, "mInvokeOriginalMethod", getClass().getMethod(
                    "invokeOriginal", Member.class, Object.class, Object[].class));
            override(RuntimeBootstrap.class, "mReplayHostPinyinTouch", ReplayView.class.getMethod(
                    "replayHostPinyinTouch", MotionEvent.class, int.class));
            override(Bridge.class, "mImeInputViewField", Editor.class.getField("instance"));
            override(Bridge.class, "mGetInternalEditorIc", Editor.class.getMethod("getInternalEditorIC"));
            override(Bridge.class, "mHasPreedit", Editor.class.getMethod("hasPreedit"));
            override(Bridge.class, "mGetService", Editor.class.getMethod("getService"));
            override(Bridge.class, "mGetInputConnection", Editor.class.getMethod("getCurrentInputConnection"));
        }
        cacheLetterBoard();
    }

    private static void cacheLetterBoard() throws Exception {
        field(Bridge.class, "kbdTypeCache").setInt(null, 0);
        field(Bridge.class, "kbdTypeAt").setLong(null, android.os.SystemClock.uptimeMillis());
    }

    private boolean touch(int time, int action, int y, int... ids) throws Exception {
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i = 0; i < ids.length; i++) {
            props[i] = new MotionEvent.PointerProperties();
            props[i].id = ids[i];
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = ids[i] == 3 ? 50 : 150;
            coords[i].y = y;
            coords[i].pressure = 1;
            coords[i].size = 1;
        }
        return send(handler, view, MotionEvent.obtain(100, time, action, ids.length, props, coords,
                0, 0, 1f, 1f, 12, 0, InputDevice.SOURCE_TOUCHSCREEN, 0));
    }

    private void overlap(boolean suppress, int terminal) throws Exception {
        int secondDown = MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        assertEquals(suppress, touch(120, secondDown, 82, 3, 7));
        assertEquals(0, originalCalls);
        assertEquals(suppress, touch(130, MotionEvent.ACTION_MOVE, 94, 3, 7));
        // The first finger lifts first. The remaining finger must not start another swipe.
        assertEquals(suppress, touch(140, MotionEvent.ACTION_POINTER_UP, 95, 3, 7));
        assertEquals(suppress, touch(150, MotionEvent.ACTION_MOVE, 99, 7));
        assertEquals(0, field(Bridge.class, "kbdTypeCache").getInt(null));
        assertEquals(suppress, touch(160, terminal, 99, 7));
        assertEquals(0, dispatched);
        assertEquals(0, Bridge.getCurrentKeycode());
        assertEquals(-2, field(Bridge.class, "kbdTypeCache").getInt(null));
    }

    @Test public void overlappingTapsPassThroughUntilLastUpOrCancel() throws Exception {
        prepareTouch(false);
        for (int terminal : new int[]{MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL}) {
            cacheLetterBoard();
            assertFalse(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
            assertEquals('C', Bridge.getCurrentKeycode());
            overlap(false, terminal);
        }
        cacheLetterBoard();
        assertFalse(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        assertTrue(touch(110, MotionEvent.ACTION_MOVE, 81, 3));
        assertTrue(touch(120, MotionEvent.ACTION_UP, 81, 3));
        assertEquals(1, dispatched);
    }

    private void checkReplay(int index, int action, int time, int y, int... ids) {
        MotionEvent event = replayedEvents.get(index);
        assertEquals(action, event.getAction());
        assertEquals(100L, event.getDownTime());
        assertEquals(time, event.getEventTime());
        assertEquals(12, event.getDeviceId());
        assertEquals(InputDevice.SOURCE_TOUCHSCREEN, event.getSource());
        assertEquals(ids.length, event.getPointerCount());
        for (int i = 0; i < ids.length; i++) {
            assertEquals(ids[i], event.getPointerId(i));
            assertEquals(ids[i] == 3 ? 50f : 150f, event.getX(i), 0f);
            assertEquals(y, event.getY(i), 0f);
        }
    }

    @Test public void heldMultiTouchReplaysWholeStreamWithOriginalPointersAndTiming() throws Exception {
        for (int terminal : new int[]{MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL}) {
            prepareTouch(true);
            assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
            assertTrue(replayedEvents.isEmpty());
            overlap(true, terminal);
            assertEquals(0, originalCalls);
            assertSame(view, replayTarget);
            assertEquals(6, replayedEvents.size());
            checkReplay(0, MotionEvent.ACTION_DOWN, 100, 50, 3);
            checkReplay(1, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    120, 82, 3, 7);
            checkReplay(2, MotionEvent.ACTION_MOVE, 130, 94, 3, 7);
            checkReplay(3, MotionEvent.ACTION_POINTER_UP, 140, 95, 3, 7);
            checkReplay(4, MotionEvent.ACTION_MOVE, 150, 99, 7);
            checkReplay(5, terminal, 160, 99, 7);
        }
    }

    @Test public void heldMultiTouchKeepsAdditionalPointersOnSameReplayEntry() throws Exception {
        prepareTouch(true);
        assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        assertTrue(touch(110, MotionEvent.ACTION_POINTER_DOWN
                | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 60, 3, 7));
        assertTrue(touch(120, MotionEvent.ACTION_POINTER_DOWN
                | (2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 70, 3, 7, 9));
        assertTrue(touch(130, MotionEvent.ACTION_POINTER_UP
                | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 80, 3, 7, 9));
        assertTrue(touch(140, MotionEvent.ACTION_MOVE, 90, 3, 9));
        assertTrue(touch(150, MotionEvent.ACTION_POINTER_UP, 100, 3, 9));
        assertTrue(touch(160, MotionEvent.ACTION_UP, 110, 9));
        assertEquals(0, originalCalls);
        assertEquals(7, replayedEvents.size());
        checkReplay(2, MotionEvent.ACTION_POINTER_DOWN
                | (2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 120, 70, 3, 7, 9);
        checkReplay(3, MotionEvent.ACTION_POINTER_UP
                | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 130, 80, 3, 7, 9);
        checkReplay(6, MotionEvent.ACTION_UP, 160, 110, 9);
    }

    @Test public void unavailableReplaySuppressesHeldMultiTouchWithoutOriginalFallback() throws Exception {
        prepareTouch(true);
        override(RuntimeBootstrap.class, "mReplayHostPinyinTouch", null);
        assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        overlap(true, MotionEvent.ACTION_CANCEL);
        assertEquals(0, originalCalls);
        assertTrue(replayedEvents.isEmpty());
    }

    @Test public void failedInitialReplayCancelsAndSuppressesAllRemainingPointers() throws Exception {
        prepareTouch(true);
        failReplayAction = MotionEvent.ACTION_DOWN;
        assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        overlap(true, MotionEvent.ACTION_UP);
        assertEquals(0, originalCalls);
        assertEquals(2, replayedEvents.size());
        checkReplay(0, MotionEvent.ACTION_DOWN, 100, 50, 3);
        checkReplay(1, MotionEvent.ACTION_CANCEL, 100, 50, 3);
    }

    @Test public void failedTailReplayCancelsAndNeverLeaksTheRestToOriginal() throws Exception {
        for (boolean cancelAlsoFails : new boolean[]{false, true}) {
            prepareTouch(true);
            failReplayAction = MotionEvent.ACTION_MOVE;
            failCancel = cancelAlsoFails;
            assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
            overlap(true, MotionEvent.ACTION_CANCEL);
            assertEquals(0, originalCalls);
            assertEquals(4, replayedEvents.size());
            checkReplay(2, MotionEvent.ACTION_MOVE, 130, 94, 3, 7);
            checkReplay(3, MotionEvent.ACTION_CANCEL, 130, 94, 3, 7);
        }
    }

    @Test public void failedPointerOrTerminalReplayStopsAtThatEvent() throws Exception {
        for (int failedAction : new int[]{MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL}) {
            prepareTouch(true);
            failReplayAction = failedAction;
            assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
            int terminal = failedAction == MotionEvent.ACTION_UP
                    ? MotionEvent.ACTION_UP : MotionEvent.ACTION_CANCEL;
            overlap(true, terminal);
            assertEquals(0, originalCalls);
            if (failedAction == MotionEvent.ACTION_POINTER_DOWN) {
                assertEquals(3, replayedEvents.size());
                checkReplay(2, MotionEvent.ACTION_CANCEL, 120, 82, 3, 7);
            } else if (failedAction == MotionEvent.ACTION_UP) {
                assertEquals(7, replayedEvents.size());
                checkReplay(6, MotionEvent.ACTION_CANCEL, 160, 99, 7);
            } else {
                assertEquals(6, replayedEvents.size());
                checkReplay(5, MotionEvent.ACTION_CANCEL, 160, 99, 7);
            }
        }
    }

    @Test public void newDownCancelsAnUnfinishedReplayBeforeStartingAnotherGesture() throws Exception {
        prepareTouch(true);
        assertTrue(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        assertTrue(touch(110, MotionEvent.ACTION_POINTER_DOWN
                | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 60, 3, 7));
        assertTrue(touch(120, MotionEvent.ACTION_DOWN, 50, 3));
        assertEquals(3, replayedEvents.size());
        checkReplay(2, MotionEvent.ACTION_CANCEL, 100, 50, 3);
        assertTrue(touch(130, MotionEvent.ACTION_CANCEL, 50, 3));
        assertEquals(0, originalCalls);
    }

    @Test public void secondFingerAbortsConsumedSwipeAndSuppressesTail() throws Exception {
        prepareTouch(false);
        assertFalse(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        assertTrue(touch(110, MotionEvent.ACTION_MOVE, 81, 3));
        overlap(true, MotionEvent.ACTION_UP);
        cacheLetterBoard();
        assertFalse(touch(100, MotionEvent.ACTION_DOWN, 50, 3));
        assertFalse(touch(110, MotionEvent.ACTION_UP, 52, 3));
        assertEquals(0, dispatched);
    }

    @Test public void rapidTapsPassThroughAndOneDownSwipeDispatchesExactlyOnce() throws Exception {
        prepareTouch(false);
        for (int i = 0; i < 500; i++) {
            assertFalse(send(handler, view, MotionEvent.ACTION_DOWN, 50));
            assertFalse(send(handler, view, MotionEvent.ACTION_MOVE, 52));
            assertFalse(send(handler, view, MotionEvent.ACTION_UP, 52));
        }
        assertEquals(0, dispatched);
        assertFalse(send(handler, view, MotionEvent.ACTION_DOWN, 50));
        assertTrue(send(handler, view, MotionEvent.ACTION_MOVE, 81));
        assertTrue(send(handler, view, MotionEvent.ACTION_MOVE, 96));
        assertTrue(send(handler, view, MotionEvent.ACTION_UP, 96));
        assertEquals(1, dispatched);
    }
}
