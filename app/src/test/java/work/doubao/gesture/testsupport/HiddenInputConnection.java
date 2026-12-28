package work.doubao.gesture.testsupport;

import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.InputConnection;
import android.view.View;

/**
 * Package-private implementation, mirroring RemoteInputConnection: its public
 * methods are not reflectively accessible from another package via declaring class.
 */
class HiddenInputConnection extends BaseInputConnection implements InputConnection {
    private String lastCommittedText;
    private int lastNewCursorPosition = -1;
    private boolean commitResult = true;
    private RuntimeException commitFailure;

    HiddenInputConnection(View targetView) {
        super(targetView, false);
    }

    @Override
    public boolean commitText(CharSequence text, int newCursorPosition) {
        if (commitFailure != null) throw commitFailure;
        lastCommittedText = text == null ? null : text.toString();
        lastNewCursorPosition = newCursorPosition;
        return commitResult;
    }

    public String lastCommittedText() {
        return lastCommittedText;
    }

    public int lastNewCursorPosition() {
        return lastNewCursorPosition;
    }

    public void setCommitResult(boolean commitResult) {
        this.commitResult = commitResult;
    }

    public void setCommitFailure(RuntimeException commitFailure) {
        this.commitFailure = commitFailure;
    }
}
