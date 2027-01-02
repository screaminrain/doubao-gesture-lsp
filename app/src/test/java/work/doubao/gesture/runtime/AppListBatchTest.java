package work.doubao.gesture.runtime;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class AppListBatchTest {
    @Test
    public void packBatchPreservesAllRowFields() {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            rows.add(new Object[]{"App " + i, "pkg." + i,
                    i % 2 == 0 ? new byte[]{(byte) i} : null, "act." + i});
        }
        ArrayList<Bundle> first = AppListReceiver.packBatch(rows, 0, AppListReceiver.BATCH_SIZE);
        assertEquals(AppListReceiver.BATCH_SIZE, first.size());
        Bundle head = first.get(0);
        assertEquals("App 0", head.getString(AppListReceiver.EXTRA_LABEL));
        assertEquals("pkg.0", head.getString(AppListReceiver.EXTRA_PKG));
        assertArrayEquals(new byte[]{0}, head.getByteArray(AppListReceiver.EXTRA_ICON));
        assertEquals("act.0", head.getString(AppListReceiver.EXTRA_ACTIVITY));
        assertNull(first.get(1).getByteArray(AppListReceiver.EXTRA_ICON));

        ArrayList<Bundle> rest = AppListReceiver.packBatch(rows, AppListReceiver.BATCH_SIZE, rows.size());
        assertEquals(50 - AppListReceiver.BATCH_SIZE, rest.size());
        assertEquals("pkg.49", rest.get(rest.size() - 1).getString(AppListReceiver.EXTRA_PKG));
    }

    @Test
    public void batchesCoverEveryRowExactlyOnce() {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < 100; i++) rows.add(new Object[]{"A" + i, "p" + i, null, null});
        int seen = 0;
        for (int start = 0; start < rows.size(); start += AppListReceiver.BATCH_SIZE) {
            int end = Math.min(rows.size(), start + AppListReceiver.BATCH_SIZE);
            ArrayList<Bundle> batch = AppListReceiver.packBatch(rows, start, end);
            assertEquals(end - start, batch.size());
            for (Bundle item : batch) {
                assertEquals("A" + seen, item.getString(AppListReceiver.EXTRA_LABEL));
                assertEquals("p" + seen, item.getString(AppListReceiver.EXTRA_PKG));
                assertFalse(item.containsKey(AppListReceiver.EXTRA_ACTIVITY));
                assertFalse(item.containsKey(AppListReceiver.EXTRA_ICON));
                seen++;
            }
        }
        assertEquals(100, seen);
    }

    @Test
    public void rootSnapshotPathFollowsTheCurrentUsersFilesDirectory() {
        Context context = org.robolectric.RuntimeEnvironment.getApplication();
        String path = AppListReceiver.filePath(context);
        assertEquals(new File(context.getFilesDir(), AppListReceiver.FILE_NAME).getAbsolutePath(),
                path);
    }
}
