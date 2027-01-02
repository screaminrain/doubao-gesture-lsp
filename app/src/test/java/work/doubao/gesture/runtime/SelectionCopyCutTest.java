package work.doubao.gesture.runtime;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Selection;
import android.text.SpannableStringBuilder;
import android.view.KeyEvent;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.junit.Test;
import org.junit.After;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import java.time.Duration;

import swipe.FunctionManager;

@RunWith(RobolectricTestRunner.class)
public class SelectionCopyCutTest {
    @After public void cancelPendingCopy() {
        FunctionManager.cancelPendingCopyAll();
    }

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
    public void deleteSelection_preservesAdjacentTextWhenCommitFails() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.commitTextSucceeds = false;
        assertFalse(FunctionManager.deleteSelection(ic));
        assertEquals("0123456789", ic.text());
        assertEquals(0, ic.deleteSurroundingCalls);
    }

    @Test
    public void deleteSelection_refusesTruncatedExtractedSelection() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 0, 10);
        ic.returnNullSelectedText = true;
        ic.extractOverride = extracted("0123", 0, 0, 10);
        assertFalse(FunctionManager.deleteSelection(ic));
        assertEquals("0123456789", ic.text());
        assertEquals(0, ic.commitTextCalls);
    }

    @Test
    public void cutAllRejectsPartialOrStaleSelection() throws Exception {
        Method read = FunctionManager.class.getDeclaredMethod("readFullSelection", InputConnection.class);
        read.setAccessible(true);
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 4, 8);
        assertNull(read.invoke(null, ic));
        ic.returnNullSelectedText = true;
        ic.extractOverride = extracted("4567", 4, 0, 4);
        assertNull(read.invoke(null, ic));
        ic.extractOverride = extracted("0123", 0, 0, 4);
        assertNull(read.invoke(null, ic));
        ic.extractOverride = null;
        Selection.setSelection(ic.editable, 10, 0);
        assertEquals("0123456789", read.invoke(null, ic));
        ic.returnNullSelectedText = false;
        ic.extractOverride = extracted("4567", 4, 0, 4);
        assertEquals("0123456789", read.invoke(null, ic));
    }

    @Test
    public void copyAllReadsBeyondTheWindowAndRestoresAbsoluteSelectionDirection() {
        for (boolean absolute : new boolean[]{false, true}) {
            FakeIc ic = windowedConnection(absolute);
            ClipboardManager clipboard = clipboardWithText("keep");
            assertTrue(FunctionManager.copyAllToClipboard(ic, clipboard));
            assertEquals(ic.text(), clipboardText(clipboard));
            assertSelection(ic, 18, 14);
            assertEquals(1, ic.selectAllCalls);
            assertEquals(1, ic.beginBatchCalls);
            assertEquals(1, ic.endBatchCalls);
            assertEquals(1, ic.largestSurroundingRequest);
            assertEquals(0, ic.commitTextCalls);
        }
    }

    @Test
    public void completeSelectedTextRemainsUsableWhenTheExtractedSelectionIsClamped() {
        FakeIc ic = windowedConnection(false);
        ic.clampWindowSelection = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertTrue(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals(ic.text(), clipboardText(clipboard));
        assertSelection(ic, 18, 14);
    }

    @Test
    public void overlappingInWindowCoordinatesFollowTheStandardRelativeContract() {
        FakeIc ic = new FakeIc("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ");
        ic.extractWindowStart = 10;
        ic.extractWindowLength = 20;
        Selection.setSelection(ic.editable, 28, 24); // Extracted positions are 18 -> 14.
        ClipboardManager clipboard = clipboardWithText("keep");
        assertTrue(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals(ic.text(), clipboardText(clipboard));
        assertSelection(ic, 28, 24);
        assertTrue(FunctionManager.selectBefore(ic));
        assertSelection(ic, 0, 28);
        Selection.setSelection(ic.editable, 28, 24);
        assertTrue(FunctionManager.selectAfter(ic));
        assertSelection(ic, 28, ic.text().length());
    }

    @Test
    public void copyAllLeavesClipboardAndSelectionAloneWhenOriginalRangeIsUnavailable() {
        FakeIc ic = windowedConnection(false);
        ic.extractOverride = extracted("abcdefghij", 10, -1, -1);
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertSelection(ic, 18, 14);
        assertEquals("keep", clipboardText(clipboard));
        assertEquals(0, ic.selectAllCalls);
        assertEquals(0, ic.setSelectionCalls);
        ic.extractOverride = extracted("abcdefghij", 10, 8, 40);
        assertNull(FunctionManager.readAllText(ic));
        assertEquals(0, ic.selectAllCalls);
        assertNull(FunctionManager.readAllText(null));
    }

    @Test
    public void copyAllDoesNotUseAnUnreadableFullSelectionAsWindowText() {
        FakeIc ic = windowedConnection(false);
        ic.returnNullSelectedText = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals("keep", clipboardText(clipboard));
        assertSelection(ic, 18, 14);
        assertEquals(1, ic.beginBatchCalls);
        assertEquals(1, ic.endBatchCalls);
    }

    @Test
    public void copyAllCanReadACompleteExtractedSelectionAfterConfirmingItsEnd() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.returnNullSelectedText = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertTrue(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals(ic.text(), clipboardText(clipboard));
        assertSelection(ic, 8, 4);
        assertEquals(1, ic.largestSurroundingRequest);
    }

    @Test
    public void copyAllRejectsAClippedPrefixEvenWhenItsSelectionIsClampedToTheWindow() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 3, 1);
        ic.extractWindowStart = 0;
        ic.extractWindowLength = 4;
        ic.clampWindowSelection = true;
        ic.returnNullSelectedText = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals("keep", clipboardText(clipboard));
        assertSelection(ic, 3, 1);
        assertEquals(1, ic.largestSurroundingRequest);
    }

    @Test
    public void copyAllRejectsTruncatedSelectedTextAndUnconfirmedDocumentEdges() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.selectedTextLimit = 4;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertSelection(ic, 8, 4);
        assertEquals("keep", clipboardText(clipboard));
        ic.selectedTextLimit = -1;
        ic.returnNullSurroundingText = true;
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertSelection(ic, 8, 4);
        assertEquals("keep", clipboardText(clipboard));
    }

    @Test
    public void copyAllDoesNotReplaceClipboardWhenSelectAllFailsOrThrows() {
        for (boolean throwsOnSelect : new boolean[]{false, true}) {
            FakeIc ic = windowedConnection(false);
            ic.selectAllSucceeds = false;
            ic.selectAllMutatesOnFailure = true;
            ic.throwOnSelectAll = throwsOnSelect;
            ClipboardManager clipboard = clipboardWithText("keep");
            assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
            assertSelection(ic, 18, 14);
            assertEquals("keep", clipboardText(clipboard));
            assertEquals(ic.beginBatchCalls, ic.endBatchCalls);
        }
    }

    @Test
    public void copyAllDoesNotReplaceClipboardWhenRestoringTheOriginalSelectionFails() {
        FakeIc ic = windowedConnection(false);
        ic.failSetSelectionCall = 2; // The first request confirms the document end.
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals("keep", clipboardText(clipboard));
        assertEquals(1, ic.endBatchCalls);
    }

    @Test
    public void copyAllPreservesClipboardForEmptyDocumentsAndMissingClipboardService() {
        FakeIc ic = new FakeIc("");
        Selection.setSelection(ic.editable, 0);
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.copyAllToClipboard(ic, clipboard));
        assertEquals("keep", clipboardText(clipboard));
        assertSelection(ic, 0, 0);
        ic = windowedConnection(false);
        assertFalse(FunctionManager.copyAllToClipboard(ic, null));
        assertEquals(0, ic.selectAllCalls);
    }

    @Test
    public void nativeCopyAndCutWorkWithoutAnyTextReadback() {
        for (boolean cut : new boolean[]{false, true}) {
            for (boolean throwsOnExtract : new boolean[]{false, true}) {
                FakeIc ic = new FakeIc("0123456789");
                Selection.setSelection(ic.editable, 8, 4);
                ic.returnNullExtractedText = true;
                ic.throwOnGetExtractedText = throwsOnExtract;
                ic.returnNullSelectedText = true;
                ic.returnNullSurroundingText = true;
                ic.commitTextSucceeds = false;
                ic.nativeClipboardSupported = true;
                ClipboardManager clipboard = clipboardWithText("keep");
                assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, cut));
                assertEquals("0123456789", clipboardText(clipboard));
                assertEquals(cut ? "" : "0123456789", ic.text());
                assertEquals(1, ic.nativeClipboardCalls);
                assertEquals(0, ic.commitTextCalls);
                assertEquals(0, ic.beginBatchCalls);
            }
        }
    }

    @Test
    public void nativeCopyRestoresReverseAbsoluteSelectionDespiteUnreadableEdges() {
        FakeIc ic = windowedConnection(false);
        ic.nativeClipboardSupported = true;
        ic.selectedTextLimit = 4;
        ic.returnNullSurroundingText = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, false));
        assertEquals(ic.text(), clipboardText(clipboard));
        assertSelection(ic, 18, 14);
        assertEquals(0, ic.commitTextCalls);
    }

    @Test
    public void acceptedNativeCopyWithoutClipboardWriteMustStillCopyFullText() {
        FakeIc ic = windowedConnection(false);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyNoOp = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(ic.text(), clipboardText(clipboard));
        assertSelection(ic, 18, 14);
    }

    @Test
    public void deferredNativeCopyReadsFullSelectionBeforeRestoringOriginalRange() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyDelayMillis = 60;
        ic.returnNullSurroundingText = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        assertEquals("0123456789", clipboardText(clipboard));
        assertSelection(ic, 8, 4);
        assertEquals(0, ic.commitTextCalls);
    }

    @Test
    public void copyShortcutHandlesNativeNoOpAndUnreadableTextInterfaces() {
        for (boolean nativeAccepted : new boolean[]{false, true}) {
            FakeIc ic = new FakeIc("0123456789");
            Selection.setSelection(ic.editable, 8, 4);
            ic.nativeClipboardSupported = nativeAccepted;
            ic.nativeCopyNoOp = true;
            ic.copyShortcutSupported = true;
            ic.returnNullExtractedText = true;
            ic.returnNullSelectedText = true;
            ic.returnNullSurroundingText = true;
            ClipboardManager clipboard = clipboardWithText("keep");
            FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
            assertEquals("0123456789", clipboardText(clipboard));
            assertEquals(1, ic.copyShortcutCalls);
            assertEquals(0, ic.commitTextCalls);
            assertEquals(0, ic.deleteSurroundingCalls);
        }
    }

    @Test
    public void cancelledCopyCannotRunShortcutOrOverwriteClipboardLater() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyNoOp = true;
        ic.copyShortcutSupported = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        FunctionManager.clearPasteUndo(); // The input lifecycle uses this reset.
        clipboard.setPrimaryClip(ClipData.newPlainText("other", "new clipboard"));
        Selection.setSelection(ic.editable, 2);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("new clipboard", clipboardText(clipboard));
        assertSelection(ic, 2, 2);
        assertEquals(0, ic.copyShortcutCalls);
    }

    @Test
    public void changingSelectionCancelsPendingCopyWithoutMovingCursorBack() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyNoOp = true;
        ic.copyShortcutSupported = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        Selection.setSelection(ic.editable, 2);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("keep", clipboardText(clipboard));
        assertSelection(ic, 2, 2);
        assertEquals(0, ic.copyShortcutCalls);
    }

    @Test
    public void changedTextCancelsPendingCopyEvenWhenSelectionLengthMatches() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyNoOp = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        ic.editable.replace(0, 1, "A");
        Selection.setSelection(ic.editable, 0, 10);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("keep", clipboardText(clipboard));
        assertSelection(ic, 0, 10);
    }

    @Test
    public void failedPendingCopyPreservesClipboardForTruncatedText() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyNoOp = true;
        ic.selectedTextLimit = 4;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("keep", clipboardText(clipboard));
        assertEquals("0123456789", ic.text());
        assertSelection(ic, 8, 4);
        assertEquals(0, ic.commitTextCalls);
    }

    @Test
    public void aCutCancelsAnEarlierUnfinishedCopy() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardSupported = true;
        ic.nativeCopyNoOp = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, false);
        assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, true));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("0123456789", clipboardText(clipboard));
        assertEquals("", ic.text());
        assertSelection(ic, 0, 0);
        assertEquals(0, ic.copyShortcutCalls);
    }

    @Test
    public void nativeCutIgnoresAStaleExtractedWindowAndTruncatedSelectedText() {
        FakeIc ic = windowedConnection(false);
        String fullText = ic.text();
        ic.extractOverride = extracted("ABCDEFGHIJ", 10, 8, 4);
        ic.selectedTextLimit = 4;
        ic.nativeClipboardSupported = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, true));
        assertEquals(fullText, clipboardText(clipboard));
        assertEquals("", ic.text());
        assertSelection(ic, 0, 0);
        assertEquals(0, ic.commitTextCalls);
    }

    @Test
    public void nativeClipboardCommandsAvoidDeferredBatchSelectionUpdates() {
        for (boolean cut : new boolean[]{false, true}) {
            FakeIc ic = new FakeIc("0123456789");
            Selection.setSelection(ic.editable, 3, 1);
            ic.deferSelectAllInBatch = true;
            ic.nativeClipboardSupported = true;
            ClipboardManager clipboard = clipboardWithText("keep");
            assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, cut));
            assertEquals("0123456789", clipboardText(clipboard));
            assertEquals(0, ic.beginBatchCalls);
            assertEquals(0, ic.nativeClipboardCallsInBatch);
            if (!cut) assertSelection(ic, 3, 1);
        }
    }

    @Test
    public void rejectedNativeClipboardActionFallsBackToVerifiedFullText() {
        for (boolean cut : new boolean[]{false, true}) {
            FakeIc ic = windowedConnection(false);
            String fullText = ic.text();
            ClipboardManager clipboard = clipboardWithText("keep");
            assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, cut));
            assertEquals(fullText, clipboardText(clipboard));
            assertEquals(cut ? "" : fullText, ic.text());
            assertEquals(1, ic.nativeClipboardCalls);
            assertEquals(cut ? 1 : 0, ic.commitTextCalls);
            if (!cut) assertSelection(ic, 18, 14);
        }
    }

    @Test
    public void rejectedNativeActionDoesNotCopyOrDeleteAPartialWindow() {
        for (boolean cut : new boolean[]{false, true}) {
            FakeIc ic = new FakeIc("0123456789");
            Selection.setSelection(ic.editable, 3, 1);
            ic.extractWindowStart = 0;
            ic.extractWindowLength = 4;
            ic.clampWindowSelection = true;
            ic.returnNullSelectedText = true;
            ClipboardManager clipboard = clipboardWithText("keep");
            assertFalse(FunctionManager.performAllTextClipboardAction(ic, clipboard, cut));
            assertEquals("keep", clipboardText(clipboard));
            assertEquals("0123456789", ic.text());
            assertSelection(ic, 3, 1);
            assertEquals(0, ic.commitTextCalls);
        }
    }

    @Test
    public void failedCutRestoresTheOriginalSelectionWhenReplacementIsRejected() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.commitTextSucceeds = false;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.performAllTextClipboardAction(ic, clipboard, true));
        assertEquals("0123456789", ic.text());
        assertSelection(ic, 8, 4);
        assertEquals(0, ic.deleteSurroundingCalls);
    }

    @Test
    public void failedSelectAllRestoresSelectionWithoutSendingCopyOrCut() {
        for (boolean cut : new boolean[]{false, true}) {
            for (boolean throwsOnSelect : new boolean[]{false, true}) {
                FakeIc ic = new FakeIc("0123456789");
                Selection.setSelection(ic.editable, 8, 4);
                ic.selectAllSucceeds = false;
                ic.selectAllMutatesOnFailure = throwsOnSelect;
                ic.throwOnSelectAll = throwsOnSelect;
                ic.nativeClipboardSupported = true;
                ClipboardManager clipboard = clipboardWithText("keep");
                assertFalse(FunctionManager.performAllTextClipboardAction(ic, clipboard, cut));
                assertEquals("keep", clipboardText(clipboard));
                assertSelection(ic, 8, 4);
                assertEquals(0, ic.nativeClipboardCalls);
                assertEquals(0, ic.commitTextCalls);
            }
        }
    }

    @Test
    public void falseSelectAllReturnCanProceedWhenFullSelectionIsConfirmed() {
        for (boolean cut : new boolean[]{false, true}) {
            FakeIc ic = new FakeIc("0123456789");
            Selection.setSelection(ic.editable, 8, 4);
            ic.selectAllSucceeds = false;
            ic.selectAllMutatesOnFailure = true;
            ic.nativeClipboardSupported = true;
            ClipboardManager clipboard = clipboardWithText("keep");
            assertTrue(FunctionManager.performAllTextClipboardAction(ic, clipboard, cut));
            assertEquals("0123456789", clipboardText(clipboard));
            assertEquals(cut ? "" : "0123456789", ic.text());
            if (!cut) assertSelection(ic, 8, 4);
        }
    }

    @Test
    public void rejectedSelectAllWithUnknownEdgesCannotCutAPartialRange() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.selectAllSucceeds = false;
        ic.returnNullSurroundingText = true;
        ic.nativeClipboardSupported = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        assertFalse(FunctionManager.performAllTextClipboardAction(ic, clipboard, true));
        assertEquals("keep", clipboardText(clipboard));
        assertEquals("0123456789", ic.text());
        assertSelection(ic, 8, 4);
        assertEquals(0, ic.nativeClipboardCalls);
    }

    @Test
    public void nativeCutIsNotRetriedAfterAFalseReturnWithSideEffects() {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8, 4);
        ic.nativeClipboardMutatesOnFailure = true;
        ClipboardManager clipboard = clipboardWithText("keep");
        FunctionManager.performAllTextClipboardAction(ic, clipboard, true);
        assertEquals("0123456789", clipboardText(clipboard));
        assertEquals("", ic.text());
        assertEquals(1, ic.nativeClipboardCalls);
        assertEquals(0, ic.commitTextCalls);
    }

    @Test
    public void throwingNativeCutIsNeverRetried() {
        for (boolean mutates : new boolean[]{false, true}) {
            FakeIc ic = new FakeIc("0123456789");
            Selection.setSelection(ic.editable, 8, 4);
            ic.nativeClipboardMutatesOnFailure = mutates;
            ic.throwOnNativeClipboard = true;
            ClipboardManager clipboard = clipboardWithText("keep");
            assertFalse(FunctionManager.performAllTextClipboardAction(ic, clipboard, true));
            assertEquals(mutates ? "0123456789" : "keep", clipboardText(clipboard));
            assertEquals(mutates ? "" : "0123456789", ic.text());
            if (!mutates) assertSelection(ic, 8, 4);
            assertEquals(1, ic.nativeClipboardCalls);
            assertEquals(0, ic.commitTextCalls);
        }
    }

    @Test
    public void nativeClipboardActionNeedsAConnectionAndClipboardService() {
        FakeIc ic = new FakeIc("0123456789");
        assertFalse(FunctionManager.performAllTextClipboardAction(ic, null, true));
        assertFalse(FunctionManager.performAllTextClipboardAction(null, clipboardWithText("keep"), false));
        assertEquals(0, ic.selectAllCalls);
    }

    @Test
    public void selectBeforeUsesTheAbsoluteOriginalAnchor() {
        for (boolean absolute : new boolean[]{false, true}) {
            FakeIc ic = windowedConnection(absolute);
            assertTrue(FunctionManager.selectBefore(ic));
            assertSelection(ic, 0, 18);
            assertEquals(0, ic.selectAllCalls);
            assertEquals(0, ic.commitTextCalls);
        }
    }

    @Test
    public void selectAfterReachesTheFullDocumentTailBeyondTheExtractedWindow() {
        for (boolean absolute : new boolean[]{false, true}) {
            FakeIc ic = windowedConnection(absolute);
            assertTrue(FunctionManager.selectAfter(ic));
            assertSelection(ic, 18, ic.text().length());
            assertEquals(1, ic.selectAllCalls);
            assertEquals(1, ic.largestSurroundingRequest);
            assertEquals(ic.beginBatchCalls, ic.endBatchCalls);
        }
    }

    @Test
    public void moveToTextEndHandlesAReverseSelectAllRange() {
        FakeIc ic = windowedConnection(false);
        ic.reverseSelectAll = true;
        assertTrue(FunctionManager.moveToTextEnd(ic));
        assertSelection(ic, ic.text().length(), ic.text().length());
        assertEquals(0, ic.commitTextCalls);
        assertEquals(1, ic.largestSurroundingRequest);
    }

    @Test
    public void navigationRestoresTheOriginalRangeWhenTheTailIsUnreadableOrTargetIsRejected() {
        for (boolean collapse : new boolean[]{false, true}) {
            FakeIc ic = windowedConnection(false);
            ic.returnNullSelectedText = true;
            assertFalse(collapse ? FunctionManager.moveToTextEnd(ic) : FunctionManager.selectAfter(ic));
            assertSelection(ic, 18, 14);
            ic.returnNullSelectedText = false;
            ic.setSelectionCalls = 0;
            ic.failSetSelectionCall = 2; // Reject the final range after the end probe.
            assertFalse(collapse ? FunctionManager.moveToTextEnd(ic) : FunctionManager.selectAfter(ic));
            assertSelection(ic, 18, 14);
            assertEquals(ic.beginBatchCalls, ic.endBatchCalls);
        }
    }

    @Test
    public void navigationDoesNotGuessAnUnavailableOriginalRange() {
        FakeIc ic = windowedConnection(false);
        ic.throwOnGetExtractedText = true;
        assertFalse(FunctionManager.selectBefore(ic));
        assertFalse(FunctionManager.selectAfter(ic));
        assertFalse(FunctionManager.moveToTextEnd(ic));
        assertSelection(ic, 18, 14);
        assertEquals(0, ic.selectAllCalls);
        assertEquals(0, ic.setSelectionCalls);
    }

    private static FakeIc windowedConnection(boolean absoluteSelection) {
        FakeIc ic = new FakeIc("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ");
        Selection.setSelection(ic.editable, 18, 14);
        ic.extractWindowStart = 10;
        ic.extractWindowLength = 10;
        ic.absoluteWindowSelection = absoluteSelection;
        return ic;
    }

    private static void assertSelection(FakeIc ic, int start, int end) {
        assertEquals(start, Selection.getSelectionStart(ic.editable));
        assertEquals(end, Selection.getSelectionEnd(ic.editable));
    }

    private static ClipboardManager clipboardWithText(String text) {
        ClipboardManager clipboard = (ClipboardManager) org.robolectric.RuntimeEnvironment
                .getApplication().getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("test", text));
        return clipboard;
    }

    private static String clipboardText(ClipboardManager clipboard) {
        return clipboard.getPrimaryClip().getItemAt(0).getText().toString();
    }

    @Test
    public void weChatUndoRequiresSameFieldConnectionAndPastedText() throws Exception {
        FakeIc ic = new FakeIc("0123456789");
        Selection.setSelection(ic.editable, 8);
        EditorInfo info = new EditorInfo();
        info.packageName = "com.tencent.mm";
        info.fieldId = 7;
        Class<?> type = Class.forName("swipe.FunctionManager$PasteUndo");
        Constructor<?> ctor = type.getDeclaredConstructor(InputConnection.class, int.class, int.class, String.class);
        ctor.setAccessible(true);
        Object pending = ctor.newInstance(ic, 7, 4, "4567");
        Method matches = type.getDeclaredMethod("matches", InputConnection.class, EditorInfo.class);
        matches.setAccessible(true);
        assertEquals(true, matches.invoke(pending, ic, info));
        FakeIc other = new FakeIc(ic.text());
        Selection.setSelection(other.editable, 8);
        assertEquals(false, matches.invoke(pending, other, info));
        info.fieldId++;
        assertEquals(false, matches.invoke(pending, ic, info));
        info.fieldId--;
        info.packageName = "other";
        assertEquals(false, matches.invoke(pending, ic, info));
        info.packageName = "com.tencent.mm";
        Selection.setSelection(ic.editable, 4, 8);
        assertEquals(false, matches.invoke(pending, ic, info));
        ic.editable.replace(4, 8, "abcd");
        Selection.setSelection(ic.editable, 8);
        assertEquals(false, matches.invoke(pending, ic, info));
        Field state = FunctionManager.class.getDeclaredField("pasteUndo");
        state.setAccessible(true);
        state.set(null, pending);
        FunctionManager.clearPasteUndo();
        assertNull(state.get(null));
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
        boolean returnNullExtractedText;
        boolean commitTextSucceeds = true;
        boolean returnNullSurroundingText;
        boolean absoluteWindowSelection;
        boolean clampWindowSelection;
        boolean selectAllSucceeds = true;
        boolean selectAllMutatesOnFailure;
        boolean throwOnSelectAll;
        boolean reverseSelectAll;
        boolean nativeClipboardSupported;
        boolean nativeCopyNoOp;
        long nativeCopyDelayMillis;
        boolean copyShortcutSupported;
        int copyShortcutCalls;
        boolean nativeClipboardMutatesOnFailure;
        boolean throwOnNativeClipboard;
        boolean deferSelectAllInBatch;
        boolean pendingSelectAll;
        int batchDepth;
        int nativeClipboardCalls;
        int nativeClipboardCallsInBatch;
        int extractWindowStart = -1;
        int extractWindowLength;
        int selectedTextLimit = -1;
        int failSetSelectionCall = -1;
        int setSelectionCalls;
        int selectAllCalls;
        int beginBatchCalls;
        int endBatchCalls;
        int largestSurroundingRequest;
        int commitTextCalls;
        int deleteSurroundingCalls;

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
            int end = selectedTextLimit >= 0 ? Math.min(max, min + selectedTextLimit) : max;
            return editable.subSequence(min, end).toString();
        }

        @Override
        public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
            if (throwOnGetExtractedText) {
                throw new RuntimeException("remote failure");
            }
            if (returnNullExtractedText) return null;
            if (extractOverride != null) {
                return extractOverride;
            }
            if (extractWindowStart >= 0) {
                int a = Selection.getSelectionStart(editable);
                int b = Selection.getSelectionEnd(editable);
                int start = extractWindowStart;
                // A fresh extraction follows a collapsed cursor, as a remote editor does.
                if (a == b && (a < start || a > start + extractWindowLength)) {
                    start = Math.max(0, Math.min(a, editable.length() - extractWindowLength));
                }
                int end = Math.min(editable.length(), start + extractWindowLength);
                if (!absoluteWindowSelection) {
                    a -= start;
                    b -= start;
                }
                if (clampWindowSelection) {
                    a = Math.max(0, Math.min(end - start, a));
                    b = Math.max(0, Math.min(end - start, b));
                }
                return extracted(text().substring(start, end), start, a, b);
            }
            return extracted(text(), 0, Selection.getSelectionStart(editable),
                    Selection.getSelectionEnd(editable));
        }

        @Override
        public boolean setSelection(int start, int end) {
            setSelectionCalls++;
            if (setSelectionCalls == failSetSelectionCall) return false;
            if (start < 0 || end < 0 || start > editable.length() || end > editable.length()) {
                return false;
            }
            Selection.setSelection(editable, start, end);
            return true;
        }

        @Override
        public boolean performContextMenuAction(int id) {
            if (id == android.R.id.copy || id == android.R.id.cut) {
                nativeClipboardCalls++;
                if (batchDepth > 0) nativeClipboardCallsInBatch++;
                if (id == android.R.id.copy && nativeCopyNoOp) return nativeClipboardSupported;
                if (id == android.R.id.copy && nativeCopyDelayMillis > 0) {
                    new Handler(Looper.getMainLooper()).postDelayed(() -> writeNativeClipboard(id), nativeCopyDelayMillis);
                    return nativeClipboardSupported;
                }
                if (nativeClipboardSupported || nativeClipboardMutatesOnFailure) {
                    if (!writeNativeClipboard(id)) return false;
                }
                if (throwOnNativeClipboard) throw new RuntimeException("native clipboard unavailable");
                return nativeClipboardSupported;
            }
            if (id != android.R.id.selectAll) return false;
            selectAllCalls++;
            if (selectAllSucceeds || selectAllMutatesOnFailure) {
                if (deferSelectAllInBatch && batchDepth > 0) pendingSelectAll = true;
                else applySelectAll();
            }
            if (throwOnSelectAll) throw new RuntimeException("select all unavailable");
            return selectAllSucceeds;
        }

        private boolean writeNativeClipboard(int id) {
            int a = Selection.getSelectionStart(editable);
            int b = Selection.getSelectionEnd(editable);
            if (a < 0 || b < 0 || a == b) return false;
            int start = Math.min(a, b);
            int end = Math.max(a, b);
            ClipboardManager clipboard = (ClipboardManager) org.robolectric.RuntimeEnvironment
                    .getApplication().getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("native", editable.subSequence(start, end)));
            if (id == android.R.id.cut) {
                editable.delete(start, end);
                Selection.setSelection(editable, start);
            }
            return true;
        }

        @Override public boolean sendKeyEvent(KeyEvent event) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_C && event.isCtrlPressed()) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    copyShortcutCalls++;
                    if (copyShortcutSupported) return writeNativeClipboard(android.R.id.copy);
                }
                return copyShortcutSupported;
            }
            return false;
        }

        private void applySelectAll() {
            Selection.setSelection(editable, reverseSelectAll ? editable.length() : 0,
                    reverseSelectAll ? 0 : editable.length());
        }

        @Override
        public CharSequence getTextBeforeCursor(int length, int flags) {
            largestSurroundingRequest = Math.max(largestSurroundingRequest, length);
            return returnNullSurroundingText ? null : super.getTextBeforeCursor(length, flags);
        }

        @Override
        public CharSequence getTextAfterCursor(int length, int flags) {
            largestSurroundingRequest = Math.max(largestSurroundingRequest, length);
            return returnNullSurroundingText ? null : super.getTextAfterCursor(length, flags);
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
        public android.text.Editable getEditable() {
            return editable;
        }

        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            deleteSurroundingCalls++;
            return super.deleteSurroundingText(beforeLength, afterLength);
        }

        @Override
        public boolean beginBatchEdit() {
            beginBatchCalls++;
            batchDepth++;
            return true;
        }

        @Override
        public boolean endBatchEdit() {
            endBatchCalls++;
            batchDepth--;
            if (batchDepth == 0 && pendingSelectAll) {
                pendingSelectAll = false;
                applySelectAll();
            }
            return true;
        }
    }
}
