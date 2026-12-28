package work.doubao.gesture.runtime;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.text.Selection;
import android.text.SpannableStringBuilder;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import swipe.FunctionManager;

@RunWith(RobolectricTestRunner.class)
public class SelectionCopyCutTest {

    private static ExtractedText extracted(String text, int startOffset, int selStart, int selEnd) {
        ExtractedText et = new ExtractedText();
        et.text = text;
        et.startOffset = startOffset;
        et.selectionStart = selStart;
        et.selectionEnd = selEnd;
        return et;
    }

    @Test
    public void normalizedRange_forwardSelection() {
        assertArrayEquals(new int[]{2, 5},
                FunctionManager.normalizedSelectionRange(extracted("0123456789", 0, 2, 5)));
        assertEquals("234", FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, 2, 5)));
    }

    @Test
    public void normalizedRange_reverseSelection() {
        assertArrayEquals(new int[]{4, 8},
                FunctionManager.normalizedSelectionRange(extracted("0123456789", 0, 8, 4)));
        assertEquals("4567", FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, 8, 4)));
    }

    @Test
    public void normalizedRange_reverseSelectionToZero() {
        assertArrayEquals(new int[]{0, 5},
                FunctionManager.normalizedSelectionRange(extracted("0123456789", 0, 5, 0)));
        assertEquals("01234", FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, 5, 0)));
    }

    @Test
    public void normalizedRange_noSelectionMinusOneReturnsNull() {
        assertNull(FunctionManager.normalizedSelectionRange(extracted("0123456789", 0, -1, -1)));
        assertNull(FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, -1, -1)));
        assertNull(FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, -1, 4)));
    }

    @Test
    public void normalizedRange_collapsedCursorHasEmptySelectionText() {
        assertArrayEquals(new int[]{3, 3},
                FunctionManager.normalizedSelectionRange(extracted("0123456789", 0, 3, 3)));
        assertNull(FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, 3, 3)));
    }

    @Test
    public void normalizedRange_startOffsetWindowRelativePositions() {
        ExtractedText et = extracted("abcdefghij", 10, 8, 4);
        assertArrayEquals(new int[]{14, 18}, FunctionManager.normalizedSelectionRange(et));
        assertEquals("efgh", FunctionManager.selectedTextFromExtracted(et));
    }

    @Test
    public void normalizedRange_startOffsetAbsolutePositionsBeyondWindow() {
        ExtractedText et = extracted("abcdefghij", 10, 18, 14);
        assertArrayEquals(new int[]{14, 18}, FunctionManager.normalizedSelectionRange(et));
        assertEquals("efgh", FunctionManager.selectedTextFromExtracted(et));
    }

    @Test
    public void normalizedRange_clampsOutOfBoundsValues() {
        assertArrayEquals(new int[]{2, 10},
                FunctionManager.normalizedSelectionRange(extracted("0123456789", 0, 2, 999)));
        assertEquals("23456789",
                FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, 2, 999)));
        assertNull(FunctionManager.selectedTextFromExtracted(extracted("0123456789", 0, 50, 60)));
        assertNull(FunctionManager.normalizedSelectionRange(null));
        assertNull(FunctionManager.selectedTextFromExtracted(null));
    }

    @Test
    public void readSelectedText_prefersInputConnectionGetSelectedText() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        assertEquals("4567", FunctionManager.readSelectedText(ic));
    }

    @Test
    public void readSelectedText_fallsBackToExtractedTextWhenSelectedTextNull() {
        FakeIc ic = new FakeIc("abcdefghij");
        ic.returnNullSelectedText = true;
        ic.extractOverride = extracted("abcdefghij", 0, 8, 4);
        assertEquals("efgh", FunctionManager.readSelectedText(ic));

        ic.extractOverride = extracted("abcdefghij", 10, 18, 14);
        assertEquals("efgh", FunctionManager.readSelectedText(ic));

        ic.extractOverride = extracted("abcdefghij", 10, 8, 4);
        assertEquals("efgh", FunctionManager.readSelectedText(ic));
    }

    @Test
    public void readSelectedText_handlesNoSelectionEmptyAndExceptions() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 3, 3);
        assertNull(FunctionManager.readSelectedText(ic));
        assertNull(FunctionManager.readSelectedText(null));

        ic.throwOnGetSelectedText = true;
        Selection.setSelection(ic.editable, 8, 4);
        assertEquals("4567", FunctionManager.readSelectedText(ic));

        ic.throwOnGetExtractedText = true;
        assertNull(FunctionManager.readSelectedText(ic));
    }

    @Test
    public void deleteSelection_removesForwardSelectionAndCollapsesCursor() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 2, 5);
        assertTrue(FunctionManager.deleteSelection(ic));
        assertEquals("0156789", ic.text());
        assertEquals(2, Selection.getSelectionStart(ic.editable));
        assertEquals(2, Selection.getSelectionEnd(ic.editable));
    }

    @Test
    public void deleteSelection_removesReverseSelectionAndCollapsesCursor() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        assertTrue(FunctionManager.deleteSelection(ic));
        assertEquals("012389", ic.text());
        assertEquals(4, Selection.getSelectionStart(ic.editable));
        assertEquals(4, Selection.getSelectionEnd(ic.editable));
    }

    @Test
    public void deleteSelection_removesReverseSelectionToZero() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 5, 0);
        assertTrue(FunctionManager.deleteSelection(ic));
        assertEquals("56789", ic.text());
        assertEquals(0, Selection.getSelectionStart(ic.editable));
        assertEquals(0, Selection.getSelectionEnd(ic.editable));
    }

    @Test
    public void deleteSelection_fallsBackWhenCommitTextFails() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.commitTextSucceeds = false;
        assertTrue(FunctionManager.deleteSelection(ic));
        assertEquals("012389", ic.text());
        assertEquals(1, ic.deleteSurroundingCalls);
        assertEquals(4, ic.lastDeleteBeforeLength);
        assertEquals(4, Selection.getSelectionStart(ic.editable));
        assertEquals(4, Selection.getSelectionEnd(ic.editable));
    }

    @Test
    public void deleteSelection_doesNotDeleteWithoutSelection() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 4, 4);
        assertFalse(FunctionManager.deleteSelection(ic));
        assertEquals("0123456789", ic.text());
        assertEquals(0, ic.commitTextCalls);
        assertEquals(0, ic.deleteSurroundingCalls);

        ic.editable.clear();
        ic.editable.append("0123456789");
        Selection.removeSelection(ic.editable);
        assertFalse(FunctionManager.deleteSelection(ic));
        assertEquals("0123456789", ic.text());
        assertEquals(0, ic.commitTextCalls);
        assertFalse(FunctionManager.deleteSelection(null));
    }

    private static final class FakeIc extends BaseInputConnection {
        final SpannableStringBuilder editable;
        ExtractedText extractOverride;
        boolean returnNullSelectedText;
        boolean throwOnGetSelectedText;
        boolean throwOnGetExtractedText;
        boolean commitTextSucceeds = true;
        int commitTextCalls;
        int deleteSurroundingCalls;
        int lastDeleteBeforeLength = -1;

        FakeIc(String text) {
            super(new android.widget.EditText(
                    org.robolectric.RuntimeEnvironment.getApplication()), false);
            editable = new SpannableStringBuilder(text);
        }

        String text() {
            return editable.toString();
        }

        @Override
        public CharSequence getSelectedText(int flags) {
            if (throwOnGetSelectedText) {
                throw new RuntimeException("remote failure");
            }
            if (returnNullSelectedText) {
                return null;
            }
            int a = Selection.getSelectionStart(editable);
            int b = Selection.getSelectionEnd(editable);
            int min = Math.min(a, b);
            int max = Math.max(a, b);
            if (a < 0 || b < 0 || min == max) {
                return null;
            }
            return editable.subSequence(min, max).toString();
        }

        @Override
        public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
            if (throwOnGetExtractedText) {
                throw new RuntimeException("remote failure");
            }
            if (extractOverride != null) {
                return extractOverride;
            }
            return extracted(text(), 0, Selection.getSelectionStart(editable),
                    Selection.getSelectionEnd(editable));
        }

        @Override
        public boolean setSelection(int start, int end) {
            if (start < 0 || end < 0 || start > editable.length() || end > editable.length()) {
                return false;
            }
            Selection.setSelection(editable, start, end);
            return true;
        }

        @Override
        public boolean commitText(CharSequence text, int newCursorPosition) {
            commitTextCalls++;
            if (!commitTextSucceeds) {
                return false;
            }
            int a = Math.max(0, Selection.getSelectionStart(editable));
            int b = Math.max(0, Selection.getSelectionEnd(editable));
            int min = Math.min(a, b);
            int max = Math.max(a, b);
            editable.replace(min, max, text);
            Selection.setSelection(editable, min, min);
            return true;
        }

        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            deleteSurroundingCalls++;
            lastDeleteBeforeLength = beforeLength;
            int selA = Selection.getSelectionStart(editable);
            int selB = Selection.getSelectionEnd(editable);
            if (selA >= 0 && selB >= 0 && selA != selB) {
                int min = Math.min(selA, selB);
                int max = Math.max(selA, selB);
                editable.delete(min, max);
                Selection.setSelection(editable, min, min);
                return true;
            }
            int cursor = Selection.getSelectionStart(editable);
            if (cursor < 0) {
                return false;
            }
            int from = Math.max(0, cursor - beforeLength);
            int to = Math.min(editable.length(), cursor + afterLength);
            editable.delete(from, to);
            Selection.setSelection(editable, from, from);
            return true;
        }

        @Override
        public boolean beginBatchEdit() {
            return true;
        }

        @Override
        public boolean endBatchEdit() {
            return true;
        }
    }
}
