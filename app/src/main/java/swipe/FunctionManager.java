package swipe;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import com.bytedance.android.doubaoime.ImeService;
import com.bytedance.android.doubaoime.KeyboardJni;
import com.bytedance.android.input.keyboard.InputView;
import work.doubao.gesture.runtime.HostAnchors;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;
import work.doubao.gesture.runtime.AppLaunchSettings;
import work.doubao.gesture.runtime.AppLauncher;
import work.doubao.gesture.runtime.RuntimeBootstrap;

/* Decompiled from the original swipe.dex. */
public class FunctionManager {
    public static final String[] ACTION_MAP = {"none", "copy", "copyall", "cut", "cutall", "paste", "pasteall", "movecursor", "moveselect", "selectbefore", "selectafter", "selectall", "parastart", "paraend", "undo", "redo", "clipboard", "commonphrase", "imepicker", "openswipe", "openapp", "textedit"};
    public static final String[] DISPLAY_NAMES = {"无", "复制", "全复制", "剪切", "全剪切", "粘贴", "全粘贴", "滑移", "滑选", "选前", "选后", "全选", "段前", "段后", "撤销", "重做", "剪贴板", "常用语", "输入法", "设置", "打开应用", "文字编辑"};
    public static final int ACTION_COUNT = ACTION_MAP.length;
    private static volatile PasteUndo pasteUndo;

    public static void clearPasteUndo() {
        pasteUndo = null;
    }

    private static final class PasteUndo {
        final WeakReference<InputConnection> connection;
        final int fieldId;
        final int start;
        final int length;
        final byte[] digest;

        PasteUndo(InputConnection ic, int fieldId, int start, String text) {
            this.connection = new WeakReference<>(ic);
            this.fieldId = fieldId;
            this.start = start;
            this.length = text.length();
            this.digest = fingerprint(text);
        }

        // Retain no plaintext clipboard contents while waiting for a possible undo.
        private static byte[] fingerprint(String text) {
            try {
                return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            } catch (NoSuchAlgorithmException unavailable) {
                return null;
            }
        }

        boolean matches(InputConnection ic, EditorInfo info) {
            if (info == null || !"com.tencent.mm".equals(info.packageName)
                    || fieldId != info.fieldId || connection.get() != ic) return false;
            if (digest == null) return false;
            try {
                ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
                int[] local = windowSelection(et);
                if (local == null || local[0] != local[1] || et.startOffset + local[0] != start + length) {
                    return false;
                }
                CharSequence before = ic.getTextBeforeCursor(length, 0);
                return before != null && before.length() == length
                        && MessageDigest.isEqual(digest, fingerprint(before.toString()));
            } catch (RuntimeException unavailable) {
                return false;
            }
        }
    }

    public static void Clipboard() {
        new Handler().postDelayed(new Runnable() { // from class: swipe.FunctionManager.1
            @Override // java.lang.Runnable
            public void run() {
                KeyboardJni.DoFunctionKey(40);
            }
        }, 100L);
    }

    public static void CommonPhrase() {
        new Handler().postDelayed(new Runnable() { // from class: swipe.FunctionManager.2
            @Override // java.lang.Runnable
            public void run() {
                KeyboardJni.DoFunctionKey(29);
            }
        }, 100L);
    }

    public static void Copy() {
        ImeService service = KeyboardJni.getService();
        if (service == null) {
            return;
        }
        if (!isTranslateBoxVisible()) {
            String untranslatedText = KeyboardJni.getKeyboardJni().getUntranslatedText();
            if (untranslatedText == null || untranslatedText.length() == 0) {
                return;
            }
            ClipboardManager clipboardManager = (ClipboardManager) service.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboardManager == null) {
                return;
            }
            clipboardManager.setPrimaryClip(ClipData.newPlainText("translate", untranslatedText));
            return;
        }
        InputConnection inputConnection = service.getCurrentInputConnection();
        if (inputConnection == null) {
            return;
        }
        inputConnection.beginBatchEdit();
        String selectedText = readSelectedText(inputConnection);
        if (selectedText != null && selectedText.length() != 0) {
            ClipboardManager clipboardManager = (ClipboardManager) service.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboardManager != null) {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("translate", selectedText));
            }
        }
        inputConnection.endBatchEdit();
    }

    public static void CopyAll() {
        ClipboardManager clipboardManager;
        ImeService service = KeyboardJni.getService();
        if (service == null) {
            return;
        }
        if (!isTranslateBoxVisible()) {
            String untranslatedText = KeyboardJni.getKeyboardJni().getUntranslatedText();
            if (untranslatedText == null || untranslatedText.length() == 0 || (clipboardManager = (ClipboardManager) service.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE)) == null) {
                return;
            }
            clipboardManager.setPrimaryClip(ClipData.newPlainText("translate", untranslatedText));
            return;
        }
        InputConnection currentInputConnection = service.getCurrentInputConnection();
        if (currentInputConnection == null) {
            return;
        }
        if (preferAppClipboard(service)) {
            currentInputConnection.beginBatchEdit();
            ExtractedText extractedText = currentInputConnection.getExtractedText(new ExtractedTextRequest(), 0);
            int[] range = normalizedSelectionRange(extractedText);
            currentInputConnection.performContextMenuAction(android.R.id.selectAll);
            currentInputConnection.performContextMenuAction(android.R.id.copy);
            if (range != null) {
                KeyboardJni.getKeyboardJni().setAssociationEnabled(false);
                currentInputConnection.setSelection(range[0], range[1]);
                KeyboardJni.getKeyboardJni().setAssociationEnabled(true);
            }
            currentInputConnection.endBatchEdit();
        } else {
            copyAllViaRead(service, currentInputConnection);
        }
    }

    public static void Cut() {
        cut(false);
    }

    public static void CutAll() {
        cut(true);
    }

    private static void cut(boolean all) {
        ImeService service = KeyboardJni.getService();
        if (service == null) return;
        ClipboardManager clipboard = (ClipboardManager) service.getApplicationContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        if (!isTranslateBoxVisible()) {
            String text = KeyboardJni.getKeyboardJni().getUntranslatedText();
            if (copyForCut(clipboard, text)) nativeSetTranslateBoxCursorSurroundText("", "");
            return;
        }
        InputConnection ic = service.getCurrentInputConnection();
        if (ic == null) return;
        boolean batched = ic.beginBatchEdit();
        try {
            // Use the editor's full selection (including WeChat). ExtractedText can be a window.
            if (all && !ic.performContextMenuAction(android.R.id.selectAll)) return;
            String text = all ? readFullSelection(ic) : readSelectedText(ic);
            if (copyForCut(clipboard, text)) deleteSelection(ic, text);
        } finally {
            if (batched) ic.endBatchEdit();
        }
    }

    private static boolean copyForCut(ClipboardManager clipboard, String text) {
        if (text == null || text.isEmpty()) return false;
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("translate", text));
            return true;
        } catch (RuntimeException rejected) {
            return false;
        }
    }

    private static String readFullSelection(InputConnection ic) {
        try {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                CharSequence before = ic.getTextBeforeCursor(1, 0);
                CharSequence after = ic.getTextAfterCursor(1, 0);
                if ((before != null && before.length() > 0) || (after != null && after.length() > 0)) {
                    return null;
                }
                return selected.toString();
            }
            ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
            int[] local = windowSelection(et);
            if (local == null || et.startOffset != 0 || Math.min(local[0], local[1]) != 0
                    || Math.max(local[0], local[1]) != et.text.length()) return null;
            CharSequence after = ic.getTextAfterCursor(1, 0);
            return after != null && after.length() == 0 ? et.text.toString() : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    // Keep the selection direction. Some editors report absolute positions outside the window.
    static int[] windowSelection(ExtractedText et) {
        if (et == null || et.text == null || et.startOffset < 0) return null;
        int length = et.text.length();
        if (et.startOffset > Integer.MAX_VALUE - length) return null;
        int start = et.selectionStart;
        int end = et.selectionEnd;
        if (start < 0 || end < 0) return null;
        if (start > length || end > length) {
            start -= et.startOffset;
            end -= et.startOffset;
        }
        if (start < 0 || end < 0 || start > length || end > length) return null;
        return new int[]{start, end};
    }

    public static int[] normalizedSelectionRange(ExtractedText et) {
        if (et == null || et.text == null) {
            return null;
        }
        int selStart = et.selectionStart;
        int selEnd = et.selectionEnd;
        if (selStart < 0 || selEnd < 0) {
            return null;
        }
        int len = et.text.length();
        int startOffset = Math.max(0, et.startOffset);
        int min;
        int max;
        if (startOffset > 0 && (selStart > len || selEnd > len)
                && selStart - startOffset >= 0 && selEnd - startOffset >= 0
                && selStart - startOffset <= len && selEnd - startOffset <= len) {
            min = Math.min(selStart, selEnd) - startOffset;
            max = Math.max(selStart, selEnd) - startOffset;
        } else {
            min = Math.min(selStart, selEnd);
            max = Math.max(selStart, selEnd);
        }
        min = Math.max(0, Math.min(len, min));
        max = Math.max(0, Math.min(len, max));
        if (max < min) {
            return null;
        }
        return new int[]{startOffset + min, startOffset + max};
    }

    public static String selectedTextFromExtracted(ExtractedText et) {
        try {
            int[] range = normalizedSelectionRange(et);
            if (range == null || range[0] >= range[1] || et == null || et.text == null) {
                return null;
            }
            int startOffset = Math.max(0, et.startOffset);
            int start = range[0] - startOffset;
            int end = range[1] - startOffset;
            int len = et.text.length();
            if (start < 0 || end > len || start >= end) {
                return null;
            }
            CharSequence sub = et.text.subSequence(start, end);
            return sub != null ? sub.toString() : null;
        } catch (Throwable th) {
            return null;
        }
    }

    public static String readSelectedText(InputConnection ic) {
        if (ic == null) {
            return null;
        }
        try {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                return selected.toString();
            }
        } catch (Throwable th) {
        }
        try {
            ExtractedText extractedText = ic.getExtractedText(new ExtractedTextRequest(), 0);
            // A clipped selection might be longer than the extracted text. Never cut just its prefix.
            if (windowSelection(extractedText) == null) return null;
            return selectedTextFromExtracted(extractedText);
        } catch (Throwable th2) {
            return null;
        }
    }

    public static boolean deleteSelection(InputConnection ic) {
        return deleteSelection(ic, readSelectedText(ic));
    }

    private static boolean deleteSelection(InputConnection ic, String copied) {
        if (ic == null || copied == null || copied.isEmpty()) return false;
        try {
            if (!copied.equals(readSelectedText(ic))) return false;
            // commitText replaces the current selection in either direction. Never use
            // deleteSurroundingText here: it excludes the selection and removes adjacent text.
            return ic.commitText("", 1);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static void IMEPicker() {
        ImeService service = KeyboardJni.getService();
        if (service == null) {
            return;
        }
        ((InputMethodManager) service.getApplicationContext().getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
    }

    public static void MoveCursor() {
        InputView inputView = ImeService.P;
        if (inputView != null) {
            int height = inputView.getHeight();
            ViewParent parent = inputView.getParent();
            if (parent != null) {
                ((ViewGroup) parent).addView(new MoveSelectOverlay(inputView.getContext()), new ViewGroup.LayoutParams(-1, height));
            }
        }
    }

    public static void MoveSelect() {
        InputView inputView = ImeService.P;
        if (inputView != null) {
            int height = inputView.getHeight();
            ViewParent parent = inputView.getParent();
            if (parent != null) {
                MoveSelectOverlay moveSelectOverlay = new MoveSelectOverlay(inputView.getContext());
                moveSelectOverlay.selectMode = true;
                ((ViewGroup) parent).addView(moveSelectOverlay, new ViewGroup.LayoutParams(-1, height));
            }
        }
    }

    public static void OpenApp(int i) {
        Context applicationContext;
        ImeService service = KeyboardJni.getService();
        if (service == null || (applicationContext = service.getApplicationContext()) == null) {
            return;
        }
        String configValue = SwipeManager.getConfigValue(AppLaunchSettings.pkgKey(i));
        if (configValue.equals("none")) {
            return;
        }
        AppLauncher.launch(applicationContext, configValue, SwipeManager.getConfigValue(AppLaunchSettings.actKey(i)), SwipeManager.getConfigValue(AppLaunchSettings.modeKey(i)));
    }

    public static void OpenSwipeSettings() {
        RuntimeBootstrap.launchSettings(KeyboardJni.getService());
    }

    public static void ParaEnd() {
        InputConnection currentInputConnection;
        ImeService service = KeyboardJni.getService();
        if (service == null || (currentInputConnection = service.getCurrentInputConnection()) == null) {
            return;
        }
        moveToTextEnd(currentInputConnection);
    }

    public static void ParaStart() {
        InputConnection currentInputConnection;
        ImeService service = KeyboardJni.getService();
        if (service == null || (currentInputConnection = service.getCurrentInputConnection()) == null) {
            return;
        }
        currentInputConnection.beginBatchEdit();
        currentInputConnection.setSelection(0, 0);
        currentInputConnection.endBatchEdit();
    }

    public static void Paste() {
        clearPasteUndo();
        ClipData primaryClip;
        ClipData.Item itemAt;
        CharSequence charSequenceCoerceToText;
        String strSubstring;
        ImeService service = KeyboardJni.getService();
        if (service == null) {
            return;
        }
        if (!isTranslateBoxVisible()) {
            ClipboardManager clipboardManager = (ClipboardManager) service.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboardManager == null || (primaryClip = clipboardManager.getPrimaryClip()) == null || primaryClip.getItemCount() == 0 || (itemAt = primaryClip.getItemAt(0)) == null || (charSequenceCoerceToText = itemAt.coerceToText(service.getApplicationContext())) == null) {
                return;
            }
            String string = charSequenceCoerceToText.toString();
            KeyboardJni keyboardJni = KeyboardJni.getKeyboardJni();
            String textBeforeCursorNative = keyboardJni.getTextBeforeCursorNative();
            String str = "";
            if (textBeforeCursorNative == null) {
                textBeforeCursorNative = "";
            }
            String untranslatedText = keyboardJni.getUntranslatedText();
            if (untranslatedText == null) {
                untranslatedText = "";
            }
            if (untranslatedText.length() > textBeforeCursorNative.length() && (strSubstring = untranslatedText.substring(textBeforeCursorNative.length())) != null) {
                str = strSubstring;
            }
            nativeSetTranslateBoxCursorSurroundText(textBeforeCursorNative + string, str);
            return;
        }
        InputConnection currentInputConnection = service.getCurrentInputConnection();
        if (currentInputConnection == null) {
            return;
        }
        boolean batched = currentInputConnection.beginBatchEdit();
        try {
            PasteUndo pending = preparePasteUndo(service, currentInputConnection);
            if (currentInputConnection.performContextMenuAction(android.R.id.paste)) pasteUndo = pending;
        } finally {
            if (batched) currentInputConnection.endBatchEdit();
        }
    }

    private static PasteUndo preparePasteUndo(ImeService service, InputConnection ic) {
        try {
            EditorInfo info = service.getCurrentInputEditorInfo();
            if (info == null || !"com.tencent.mm".equals(info.packageName)) return null;
            ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
            int[] local = windowSelection(et);
            if (local == null || local[0] != local[1]) return null;
            Context context = service.getApplicationContext();
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = cm != null ? cm.getPrimaryClip() : null;
            if (clip == null || clip.getItemCount() == 0) return null;
            CharSequence text = clip.getItemAt(0).coerceToText(context);
            if (text == null || text.length() == 0) return null;
            return new PasteUndo(ic, info.fieldId, et.startOffset + local[0], text.toString());
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    public static void PasteAll() {
        clearPasteUndo();
        ClipData primaryClip;
        ClipData.Item itemAt;
        CharSequence charSequenceCoerceToText;
        ImeService service = KeyboardJni.getService();
        if (service == null) {
            return;
        }
        if (isTranslateBoxVisible()) {
            InputConnection currentInputConnection = service.getCurrentInputConnection();
            if (currentInputConnection == null) {
                return;
            }
            currentInputConnection.beginBatchEdit();
            currentInputConnection.performContextMenuAction(android.R.id.selectAll);
            currentInputConnection.performContextMenuAction(android.R.id.paste);
            currentInputConnection.endBatchEdit();
            return;
        }
        ClipboardManager clipboardManager = (ClipboardManager) service.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager == null || (primaryClip = clipboardManager.getPrimaryClip()) == null || primaryClip.getItemCount() == 0 || (itemAt = primaryClip.getItemAt(0)) == null || (charSequenceCoerceToText = itemAt.coerceToText(service.getApplicationContext())) == null) {
            return;
        }
        nativeSetTranslateBoxCursorSurroundText(charSequenceCoerceToText.toString(), "");
    }

    public static void Redo() {
        InputConnection currentInputConnection;
        ImeService service = KeyboardJni.getService();
        if (service == null || (currentInputConnection = service.getCurrentInputConnection()) == null) {
            return;
        }
        EditorInfo currentInputEditorInfo = service.getCurrentInputEditorInfo();
        if (currentInputEditorInfo == null || currentInputEditorInfo.packageName == null || !currentInputEditorInfo.packageName.equals("org.mozilla.firefox")) {
            currentInputConnection.beginBatchEdit();
            currentInputConnection.performContextMenuAction(android.R.id.redo);
            currentInputConnection.endBatchEdit();
        } else {
            long jUptimeMillis = SystemClock.uptimeMillis();
            currentInputConnection.sendKeyEvent(new KeyEvent(jUptimeMillis, jUptimeMillis, 0, 53, 0, 4096));
            currentInputConnection.sendKeyEvent(new KeyEvent(jUptimeMillis, jUptimeMillis, 1, 53, 0, 4096));
        }
    }

    public static void SelectAfter() {
        InputConnection currentInputConnection;
        ImeService service = KeyboardJni.getService();
        if (service == null || (currentInputConnection = service.getCurrentInputConnection()) == null) {
            return;
        }
        selectAfter(currentInputConnection);
    }

    public static void SelectAll() {
        ClipboardManager clipboardManager;
        ImeService service = KeyboardJni.getService();
        if (service == null) {
            return;
        }
        if (isTranslateBoxVisible()) {
            InputConnection currentInputConnection = service.getCurrentInputConnection();
            if (currentInputConnection != null) {
                currentInputConnection.beginBatchEdit();
                currentInputConnection.performContextMenuAction(android.R.id.selectAll);
                currentInputConnection.endBatchEdit();
                return;
            }
            return;
        }
        String untranslatedText = KeyboardJni.getKeyboardJni().getUntranslatedText();
        if (untranslatedText == null || untranslatedText.length() == 0 || (clipboardManager = (ClipboardManager) service.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE)) == null) {
            return;
        }
        clipboardManager.setPrimaryClip(ClipData.newPlainText("translate", untranslatedText));
    }

    public static void SelectBefore() {
        InputConnection currentInputConnection;
        ImeService service = KeyboardJni.getService();
        if (service == null || (currentInputConnection = service.getCurrentInputConnection()) == null) {
            return;
        }
        selectBefore(currentInputConnection);
    }

    public static void Undo() {
        PasteUndo pending = pasteUndo;
        clearPasteUndo();
        ImeService service = KeyboardJni.getService();
        if (service == null) return;
        InputConnection currentInputConnection = service.getCurrentInputConnection();
        if (currentInputConnection == null) return;
        if (pending != null && pending.matches(currentInputConnection, service.getCurrentInputEditorInfo())) {
            boolean batched = currentInputConnection.beginBatchEdit();
            try {
                currentInputConnection.deleteSurroundingText(pending.length, 0);
            } finally {
                if (batched) currentInputConnection.endBatchEdit();
            }
            return;
        }
        long jUptimeMillis = SystemClock.uptimeMillis();
        currentInputConnection.sendKeyEvent(new KeyEvent(jUptimeMillis, jUptimeMillis, 0, 54, 0, 4096));
        currentInputConnection.sendKeyEvent(new KeyEvent(jUptimeMillis, jUptimeMillis, 1, 54, 0, 4096));
    }

    private static void copyAllViaRead(ImeService imeService, InputConnection inputConnection) {
        ClipboardManager clipboardManager = (ClipboardManager) imeService.getApplicationContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        copyAllToClipboard(inputConnection, clipboardManager);
    }

    private static void executeAction(int i) throws NumberFormatException {
        switch (i) {
            case 1:
                Copy();
                break;
            case 2:
                CopyAll();
                break;
            case 3:
                Cut();
                break;
            case 4:
                CutAll();
                break;
            case 5:
                Paste();
                break;
            case 6:
                PasteAll();
                break;
            case 7:
                MoveCursor();
                break;
            case 8:
                MoveSelect();
                break;
            case 9:
                SelectBefore();
                break;
            case 10:
                SelectAfter();
                break;
            case 11:
                SelectAll();
                break;
            case 12:
                ParaStart();
                break;
            case 13:
                ParaEnd();
                break;
            case 14:
                Undo();
                break;
            case 15:
                Redo();
                break;
            case 16:
                Clipboard();
                break;
            case 17:
                CommonPhrase();
                break;
            case 18:
                IMEPicker();
                break;
            case 19:
                OpenSwipeSettings();
                break;
            case 21:
                ImeService imeService = KeyboardJni.getService();
                TextEditPanel.toggle(imeService != null ? imeService : null);
                break;
        }
    }

    public static void executeCustomCommand(String str) {
        executeCustomCommand(str, -1);
    }

    public static void executeCustomCommand(String str, int i) {
        if (str == null || str.length() == 0) {
            return;
        }
        for (String str2 : str.split(";;")) {
            String strTrim = str2.trim();
            if (strTrim.length() > 0) {
                executeSingleCustomCommand(strTrim, i);
            }
        }
    }

    private static void executeSingleCustomCommand(String str, int i) {
        ImeService service;
        Context applicationContext;
        String strSubstring;
        InputConnection currentInputConnection2;
        String string;
        if (str == null || str.isEmpty() || str.startsWith("ai:")
                || (service = KeyboardJni.getService()) == null || (applicationContext = service.getApplicationContext()) == null) {
            return;
        }
        boolean z = false;
        if (str.contains("%s")) {
            InputConnection currentInputConnection3 = service.getCurrentInputConnection();
            if (currentInputConnection3 == null) {
                return;
            }
            CharSequence selectedText = currentInputConnection3.getSelectedText(0);
            if (selectedText == null || selectedText.toString() == null || selectedText.toString().length() <= 0) {
                ExtractedText extractedText2 = currentInputConnection3.getExtractedText(new ExtractedTextRequest(), 0);
                string = (extractedText2 == null || extractedText2.text == null || extractedText2.text.toString().length() <= 0) ? null : extractedText2.text.toString();
            } else {
                string = selectedText.toString();
            }
            if (string == null) {
                return;
            }
            if (!str.startsWith("sh:") && !str.startsWith("text:")) {
                try {
                    string = Uri.encode(string);
                } catch (Throwable th) {
                    return;
                }
            }
            if (string == null) {
                return;
            } else {
                str = str.replace("%s", string);
            }
        }
        if (str.startsWith("app:")) {
            String strSubstring2 = str.substring(4);
            if (strSubstring2 == null) {
                return;
            }
            AppLauncher.launch(applicationContext, strSubstring2, SwipeManager.getConfigValue(AppLaunchSettings.actKey(i)), SwipeManager.getConfigValue(AppLaunchSettings.modeKey(i)));
            return;
        }
        if (str.startsWith("key:")) {
            String strSubstring3 = str.substring(4);
            if (strSubstring3 == null) {
                return;
            }
            try {
                int i2 = Integer.parseInt(strSubstring3);
                InputConnection currentInputConnection4 = service.getCurrentInputConnection();
                if (currentInputConnection4 == null) {
                    return;
                }
                if (i2 != 19 && i2 != 21) {
                    if (i2 == 20 || i2 == 22) {
                        ExtractedText extractedText3 = currentInputConnection4.getExtractedText(new ExtractedTextRequest(), 0);
                        if (extractedText3 == null) {
                            return;
                        }
                        int i3 = extractedText3.selectionEnd;
                        CharSequence charSequence = extractedText3.text;
                        if (charSequence == null || i3 >= charSequence.length()) {
                            return;
                        }
                    }
                    currentInputConnection4.sendKeyEvent(new KeyEvent(0, i2));
                    currentInputConnection4.sendKeyEvent(new KeyEvent(1, i2));
                    return;
                }
                ExtractedText extractedText4 = currentInputConnection4.getExtractedText(new ExtractedTextRequest(), 0);
                if (extractedText4 == null) {
                    return;
                }
                if (extractedText4.selectionStart <= 0) {
                    return;
                }
                currentInputConnection4.sendKeyEvent(new KeyEvent(0, i2));
                currentInputConnection4.sendKeyEvent(new KeyEvent(1, i2));
                return;
            } catch (Throwable th2) {
                return;
            }
        }
        if (str.startsWith("text:")) {
            String strSubstring4 = str.substring(5);
            if (strSubstring4.length() == 0 || (currentInputConnection2 = service.getCurrentInputConnection()) == null) {
                return;
            }
            try {
                currentInputConnection2.commitText(strSubstring4, 1);
                return;
            } catch (Throwable th3) {
                return;
            }
        }
        if (str.equals("hide") || str.startsWith("hide:")) {
            try {
                service.requestHideSelf(0);
                return;
            } catch (Throwable th4) {
                return;
            }
        }
        if (str.startsWith("sh:su:")) {
            strSubstring = str.substring(6);
            z = true;
        } else {
            if (!str.startsWith("sh:")) {
                AppLauncher.launchUri(applicationContext, str, SwipeManager.getConfigValue(AppLaunchSettings.modeKey(i)));
                return;
            }
            strSubstring = str.substring(3);
        }
        if (strSubstring != null) {
            try {
                Runtime.getRuntime().exec(new String[]{z ? "su" : "sh", "-c", strSubstring});
            } catch (Throwable th5) {
                if (z && Shizuku.pingBinder() && Shizuku.checkSelfPermission() == 0) {
                    try {
                        IShizukuService.Stub.asInterface(Shizuku.getBinder()).newProcess(new String[]{"sh", "-c", strSubstring}, (String[]) null, (String) null);
                    } catch (Throwable th6) {
                    }
                } else if (z) {
                    Shizuku.requestPermission(10001);
                }
            }
        }
    }

    public static String getActionByIndex(int i) {
        String[] strArr = ACTION_MAP;
        return (i < 0 || i >= strArr.length) ? "none" : strArr[i];
    }

    public static int getActionIndex(String str) {
        if (str.equals("none") || str.equals("无")) {
            return 0;
        }
        String[] strArr = DISPLAY_NAMES;
        for (int i = 0; i < strArr.length; i++) {
            if (strArr[i].equals(str)) {
                return i;
            }
        }
        String[] strArr2 = ACTION_MAP;
        for (int i2 = 0; i2 < strArr2.length; i2++) {
            if (strArr2[i2].equals(str)) {
                return i2;
            }
        }
        return 0;
    }

    public static String getDisplayName(int i) {
        String[] strArr = DISPLAY_NAMES;
        return i >= strArr.length ? "无" : strArr[i];
    }

    public static void handleAction(String str) {
        int actionIndex;
        if (str.equals("none") || (actionIndex = getActionIndex(str)) < 0) {
            return;
        }
        executeAction(actionIndex);
    }

    public static boolean isCopyAction(String str) {
        if (str == null) {
            return false;
        }
        int actionIndex = getActionIndex(str);
        return actionIndex == 1 || actionIndex == 2;
    }

    public static boolean isTranslateBoxVisible() {
        Object inputViewRoot;
        InputView inputView = ImeService.P;
        if (inputView == null
                || (inputViewRoot = HostAnchors.mainInputViewRoot(inputView)) == null) return false;
        return !HostAnchors.ivrTranslateVisible(inputViewRoot);
    }

    private static void nativeSetTranslateBoxCursorSurroundText(String str, String str2) {
        NativeManager.setTranslateBoxCursorSurroundText(str, str2);
    }

    private static String pkgName(ImeService imeService) {
        try {
            EditorInfo currentInputEditorInfo = imeService.getCurrentInputEditorInfo();
            return currentInputEditorInfo == null ? "?" : currentInputEditorInfo.packageName;
        } catch (Throwable th) {
            return "?" + th;
        }
    }

    private static boolean preferAppClipboard(ImeService imeService) {
        return "com.tencent.mm".equals(pkgName(imeService));
    }

    // Unlike normalizedSelectionRange, this must never clamp an unreadable selection.
    // Restoring a guessed range after selectAll would move the user's cursor.
    // Follow the ExtractedText contract for in-window positions. Only positions
    // outside that window can use the existing nonstandard absolute fallback.
    private static int[] absoluteSelection(InputConnection inputConnection) {
        if (inputConnection == null) return null;
        try {
            ExtractedText et = inputConnection.getExtractedText(new ExtractedTextRequest(), 0);
            int[] local = windowSelection(et);
            return local == null ? null
                    : new int[]{et.startOffset + local[0], et.startOffset + local[1]};
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    // Call only after selectAll, with a saved original selection. Confirm the
    // candidate end after collapsing there so even a clipped prefix is rejected.
    // The caller must restore the original selection or apply its final range.
    private static String readConfirmedFullSelection(InputConnection inputConnection) {
        try {
            CharSequence before = inputConnection.getTextBeforeCursor(1, 0);
            CharSequence after = inputConnection.getTextAfterCursor(1, 0);
            if (before == null || after == null || before.length() != 0 || after.length() != 0) {
                return null;
            }
            CharSequence selected = null;
            try {
                selected = inputConnection.getSelectedText(0);
            } catch (RuntimeException ignored) {
            }
            ExtractedText et = null;
            try {
                et = inputConnection.getExtractedText(new ExtractedTextRequest(), 0);
            } catch (RuntimeException ignored) {
            }
            String text;
            if (selected != null) {
                text = selected.toString();
            } else {
                int[] local = windowSelection(et);
                if (local == null || et.startOffset != 0 || Math.min(local[0], local[1]) != 0
                        || Math.max(local[0], local[1]) != et.text.length()) return null;
                text = et.text.toString();
            }
            int end = text.length();
            if (!inputConnection.setSelection(end, end)) return null;
            int[] atEnd = absoluteSelection(inputConnection);
            if (atEnd == null || atEnd[0] != end || atEnd[1] != end) return null;
            CharSequence remaining = inputConnection.getTextAfterCursor(1, 0);
            return remaining != null && remaining.length() == 0 ? text : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private static boolean restoreSelection(InputConnection inputConnection, int[] original) {
        try {
            return inputConnection.setSelection(original[0], original[1]);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean endBatchEdit(InputConnection inputConnection, boolean batched) {
        try {
            if (batched) inputConnection.endBatchEdit();
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Reads the editor's full selection and restores the original absolute selection direction. */
    public static String readAllText(InputConnection inputConnection) {
        int[] original = absoluteSelection(inputConnection);
        if (original == null) return null;
        String text = null;
        boolean batched = false;
        boolean attempted = false;
        boolean restored = false;
        try {
            batched = inputConnection.beginBatchEdit();
            attempted = true;
            if (inputConnection.performContextMenuAction(android.R.id.selectAll)) {
                text = readConfirmedFullSelection(inputConnection);
            }
        } catch (RuntimeException unavailable) {
            text = null;
        } finally {
            restored = !attempted || restoreSelection(inputConnection, original);
            if (!endBatchEdit(inputConnection, batched)) restored = false;
        }
        return restored ? text : null;
    }

    public static boolean copyAllToClipboard(InputConnection inputConnection, ClipboardManager clipboard) {
        if (clipboard == null) return false;
        String text = readAllText(inputConnection);
        if (text == null || text.isEmpty()) return false;
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("translate", text));
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static boolean selectBefore(InputConnection inputConnection) {
        int[] original = absoluteSelection(inputConnection);
        if (original == null || original[0] <= 0) return false;
        try {
            if (inputConnection.setSelection(0, original[0])) return true;
        } catch (RuntimeException unavailable) {
        }
        restoreSelection(inputConnection, original);
        return false;
    }

    public static boolean selectAfter(InputConnection inputConnection) {
        return selectToTextEnd(inputConnection, false);
    }

    public static boolean moveToTextEnd(InputConnection inputConnection) {
        return selectToTextEnd(inputConnection, true);
    }

    private static boolean selectToTextEnd(InputConnection inputConnection, boolean collapse) {
        int[] original = absoluteSelection(inputConnection);
        if (original == null) return false;
        boolean batched = false;
        boolean attempted = false;
        boolean changed = false;
        try {
            batched = inputConnection.beginBatchEdit();
            attempted = true;
            if (inputConnection.performContextMenuAction(android.R.id.selectAll)) {
                String text = readConfirmedFullSelection(inputConnection);
                if (text != null && original[0] <= text.length() && original[1] <= text.length()) {
                    int end = text.length();
                    changed = inputConnection.setSelection(collapse ? end : original[0], end);
                }
            }
        } catch (RuntimeException unavailable) {
            changed = false;
        } finally {
            if (attempted && !changed) restoreSelection(inputConnection, original);
            if (!endBatchEdit(inputConnection, batched)) {
                if (changed) restoreSelection(inputConnection, original);
                changed = false;
            }
        }
        return changed;
    }
}
