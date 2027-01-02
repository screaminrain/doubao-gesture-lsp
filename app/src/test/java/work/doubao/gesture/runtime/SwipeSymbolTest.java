package work.doubao.gesture.runtime;

import static org.junit.Assert.*;

import android.graphics.Rect;
import android.text.Selection;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import de.robv.android.xposed.XC_MethodHook;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "mdpi")
public class SwipeSymbolTest {
    private final Map<Field, Object> saved = new HashMap<>();
    private Method handler;
    private View view;
    private Host host;

    public static final class Editor extends BaseInputConnection {
        Editor(View view) { super(view, true); }
        public Editor getCurrentInputConnection() { return this; }

        @Override public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
            ExtractedText text = new ExtractedText();
            text.text = getEditable().toString();
            text.selectionStart = Selection.getSelectionStart(getEditable());
            text.selectionEnd = Selection.getSelectionEnd(getEditable());
            return text;
        }
    }

    /** Model the host's separate candidate buffer and its English-aware symbol API. */
    public static final class Host {
        static Editor editor;
        boolean english;
        String pending;
        int symbolCalls, stopCalls;

        Host(boolean english, String pending) { this.english = english; this.pending = pending; }
        public static Editor getService() { return editor; }
        public void stopInputAndCommitPinyin() {
            stopCalls++;
            // The official host returns immediately in English mode.
            if (!english && !pending.isEmpty()) {
                editor.commitText(pending, 1);
                pending = "";
            }
        }
        public void commitSymbol(String symbol, boolean appendHistory) {
            assertFalse(appendHistory);
            symbolCalls++;
            editor.commitText(pending + symbol, 1);
            pending = "";
        }
    }

    public static void unexpectedDownSwipe(int code) { fail("Unexpected down-swipe action"); }

    private void override(Class<?> type, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        if (!saved.containsKey(field)) saved.put(field, field.get(null));
        field.set(null, value);
    }

    private void prepare(int board, String pending, String symbol) throws Exception {
        KeyMap.clear();
        view = new View(RuntimeEnvironment.getApplication());
        Host.editor = new Editor(view);
        Host.editor.commitText("", 1);
        host = new Host(board == 2, pending);
        handler = RuntimeBootstrap.class.getDeclaredMethod("onKeyboardTouch", View.class,
                MotionEvent.class, XC_MethodHook.MethodHookParam.class);
        handler.setAccessible(true);
        override(RuntimeBootstrap.class, "targetLoader", null);
        override(RuntimeBootstrap.class, "mPaintField", null);
        override(RuntimeBootstrap.class, "mExecuteSwipe",
                getClass().getMethod("unexpectedDownSwipe", int.class));
        override(Bridge.class, "cachedJni", host);
        override(Bridge.class, "mCommitSymbol", Host.class.getMethod("commitSymbol", String.class, boolean.class));
        override(Bridge.class, "mStopAndCommit", Host.class.getMethod("stopInputAndCommitPinyin"));
        override(Bridge.class, "mGetService", Host.class.getMethod("getService"));
        override(Bridge.class, "mGetInputConnection", Editor.class.getMethod("getCurrentInputConnection"));
        override(Bridge.class, "mImeConnectionWrapper", null);
        override(Bridge.class, "kbdTypeCache", board);
        override(Bridge.class, "kbdTypeAt", android.os.SystemClock.uptimeMillis());
        Bridge.replaceConfig(Collections.singletonMap("swipe_symbol_67", symbol));
        KeyMap.record(board, "C", new Rect(0, 0, 100, 100), 500, 300);
    }

    private boolean touch(int action, float y) throws Exception {
        MotionEvent event = MotionEvent.obtain(0, 1, action, 50f, y, 0);
        XC_MethodHook.MethodHookParam param = new XC_MethodHook.MethodHookParam();
        param.thisObject = view;
        param.args = new Object[]{event};
        try {
            handler.invoke(null, view, event, param);
            return param.returnEarly || param.args[0] != event;
        } finally {
            RuntimeBootstrap.recycleReplacement(param);
            event.recycle();
        }
    }

    private void swipe() throws Exception {
        assertFalse(touch(MotionEvent.ACTION_DOWN, 80));
        assertTrue(touch(MotionEvent.ACTION_MOVE, 20));
        assertTrue(touch(MotionEvent.ACTION_UP, 20));
        assertEquals(0, Bridge.getCurrentKeycode());
    }

    @After public void reset() throws Exception {
        if (handler != null) touch(MotionEvent.ACTION_CANCEL, 20);
        for (Map.Entry<Field, Object> entry : saved.entrySet()) entry.getKey().set(null, entry.getValue());
        Host.editor = null;
        Bridge.replaceConfig(Collections.emptyMap());
        Bridge.invalidateKbdType();
        Bridge.resetCurrentKeycode();
        KeyMap.clear();
    }

    @Test public void englishCandidateAndConvertedSymbolCommitTogetherExactlyOnce() throws Exception {
        for (String[] example : new String[][]{{"hello", "？", "hello?"},
                {"OpenAI", "！", "OpenAI!"}, {"x", "7", "x7"},
                {"site", ".com", "site.com"}, {"hello", "🙂", "hello🙂"}}) {
            prepare(2, example[0], example[1]);
            swipe();
            assertEquals(example[2], Host.editor.getEditable().toString());
            assertEquals("", host.pending);
            assertEquals(1, host.symbolCalls);
            assertEquals(0, host.stopCalls);
        }
    }

    @Test public void englishComposingTextInEditorIsNeitherLostNorDuplicated() throws Exception {
        prepare(2, "hello", "？");
        Host.editor.commitText("prefix ", 1);
        Host.editor.setComposingText("hello", 1);
        swipe();
        assertEquals("prefix hello?", Host.editor.getEditable().toString());
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(Host.editor.getEditable()));
        assertEquals(1, host.symbolCalls);
    }

    @Test public void englishSymbolWithoutCandidateStillCommitsOnce() throws Exception {
        prepare(2, "", "？");
        swipe();
        assertEquals("?", Host.editor.getEditable().toString());
        assertEquals(1, host.symbolCalls);
    }

    @Test public void chineseBoardsKeepConfiguredPunctuationAndPinyinCommit() throws Exception {
        for (int board : new int[]{0, 7}) {
            prepare(board, "ni", "？");
            swipe();
            assertEquals("ni？", Host.editor.getEditable().toString());
            assertEquals(1, host.stopCalls);
            assertEquals(0, host.symbolCalls);
        }
    }

    @Test public void forwardAndReverseSelectionsAreReplacedWithoutFlushingCandidate() throws Exception {
        for (boolean reverse : new boolean[]{false, true}) {
            prepare(2, "pending", "？");
            Host.editor.commitText("abcd", 1);
            Host.editor.setSelection(reverse ? 3 : 1, reverse ? 1 : 3);
            swipe();
            assertEquals("a?d", Host.editor.getEditable().toString());
            assertEquals("pending", host.pending);
            assertEquals(0, host.symbolCalls);
            assertEquals(0, host.stopCalls);
        }
    }

    @Test public void cancelledSwipeLeavesEnglishCandidateUntouched() throws Exception {
        prepare(2, "hello", "？");
        assertFalse(touch(MotionEvent.ACTION_DOWN, 80));
        assertTrue(touch(MotionEvent.ACTION_MOVE, 20));
        assertTrue(touch(MotionEvent.ACTION_CANCEL, 20));
        assertEquals("", Host.editor.getEditable().toString());
        assertEquals("hello", host.pending);
        assertEquals(0, host.symbolCalls);
        assertEquals(0, host.stopCalls);
    }

    @Test public void ordinaryTapDoesNotCommitEnglishOrSymbol() throws Exception {
        prepare(2, "hello", "？");
        assertFalse(touch(MotionEvent.ACTION_DOWN, 80));
        assertFalse(touch(MotionEvent.ACTION_UP, 80));
        assertEquals("", Host.editor.getEditable().toString());
        assertEquals("hello", host.pending);
        assertEquals(0, host.symbolCalls);
    }

    @Test public void missingNativeSymbolApiRetainsTextCommitFallback() throws Exception {
        prepare(2, "", "？");
        override(Bridge.class, "mCommitSymbol", null);
        swipe();
        assertEquals("?", Host.editor.getEditable().toString());
        assertEquals(0, host.symbolCalls);
    }

    @Test public void commonChinesePunctuationHasEnglishVariants() {
        assertEquals("?,.!:;()[]<>\"\"''", SwipeSymbols.forEnglish("？，。！：；（）【】《》“”‘’"));
        assertEquals("!\"#$%&'()*+,-./:;<=>?@[\\]^_\u0060{|}~",
                SwipeSymbols.forEnglish("！＂＃＄％＆＇（）＊＋，－．／：；＜＝＞？＠［＼］＾＿｀｛｜｝～"));
        assertEquals("......--", SwipeSymbols.forEnglish("……——"));
    }

    @Test public void keyboardSwitchChangesDisplayAndOutputWithoutChangingConfiguration() {
        Map<String, String> prefs = new HashMap<>();
        prefs.put("swipe_symbol_67", "？");
        prefs.put("swipe_symbol_display_67", "问号？");
        KeyboardConfig.Key key = new KeyboardConfig(prefs).key('C');
        for (int i = 0; i < 20; i++) {
            assertEquals("?", key.symbol(2));
            assertEquals("问号?", key.display(2));
            for (int board : new int[]{0, 1, 7, 11, -1}) {
                assertEquals("？", key.symbol(board));
                assertEquals("问号？", key.display(board));
            }
        }
        assertEquals("？", prefs.get("swipe_symbol_67"));
        assertEquals("问号？", prefs.get("swipe_symbol_display_67"));
    }

    @Test public void actualCaptionRewriteTracksKeyboardSwitchAndMatchesCommittedSymbol() throws Exception {
        prepare(2, "", "？");
        KeyMap.record(0, "C", new Rect(0, 0, 100, 100), 500, 300);
        Method draw = RuntimeBootstrap.class.getDeclaredMethod("replaceSwipeSymbol", View.class,
                int.class, String.class, Rect.class, XC_MethodHook.MethodHookParam.class);
        draw.setAccessible(true);
        for (int board : new int[]{2, 0, 2, 0}) {
            Rect glyph = new Rect(60, 0, 90, 20);
            XC_MethodHook.MethodHookParam param = new XC_MethodHook.MethodHookParam();
            param.args = new Object[9];
            param.args[0] = "original";
            param.args[7] = glyph;
            draw.invoke(null, view, board, "original", glyph, param);
            assertEquals(board == 2 ? "?" : "？", param.args[0]);
            assertEquals(Bridge.keyboardConfig().key('C').symbol(board), param.args[0]);
        }
    }

    @Test public void conversionPreservesCustomTextDigitsAndEmoji() {
        String custom = "自定义文本 ABC xyz １２３ＡＢＣ 123 🙂 +*/ @#";
        assertSame(custom, SwipeSymbols.forEnglish(custom));
        assertEquals("", SwipeSymbols.forEnglish(""));
        assertEquals("none", SwipeSymbols.forEnglish("none"));
    }
}
