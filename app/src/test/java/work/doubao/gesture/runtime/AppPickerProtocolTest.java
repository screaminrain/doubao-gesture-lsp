package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AppPickerProtocolTest {
    @Test
    public void rootSnapshotPathIsSingleQuoteEscaped() {
        assertEquals("'/data/user/10/work.doubao.gesture/files/applist.json'",
                AppPicker.shellQuote(
                        "/data/user/10/work.doubao.gesture/files/applist.json"));
        assertEquals("'/tmp/a'\\''b/applist.json'",
                AppPicker.shellQuote("/tmp/a'b/applist.json"));
    }
}
