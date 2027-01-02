package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public class UpdateCheckerTest {
    @Test public void onlyCompleteStableTagsAreAccepted() {
        for (String tag : new String[]{"v2.1.66", "2.1.68", "V2.10.101"}) {
            assertTrue(tag, UpdateChecker.isStableTag(tag));
        }
        for (String text : new String[]{null, "", "Gradle 9.3.0 Wrapper", "v2.1.66\nGradle 9.3.0",
                "2.1.68-beta", "9.3", "2.1.68.1", "v2.1.68+rc1", "2.1.3000000000", "v2-1-68"}) {
            assertFalse(text, UpdateChecker.isStableTag(text));
        }
    }

    @Test public void releaseRedirectMustPointToTheExactProjectTag() {
        String prefix = UpdateChecker.PROJECT_URL + "/releases/tag/";
        assertEquals("v2.1.66", UpdateChecker.tagFromReleaseUrl(prefix + "v2.1.66"));
        assertTrue(UpdateChecker.compareVersions(UpdateChecker.tagFromReleaseUrl(prefix + "v2.1.66"),
                UpdateChecker.CURRENT_VERSION) < 0);
        for (String url : new String[]{null, "https://github.com/gradle/gradle/releases/tag/v9.3.0",
                UpdateChecker.RELEASES_PAGE, prefix + "v2.1.66#9.3.0", prefix + "v2.1.66/assets",
                "<a href=\"" + prefix + "v9.3.0\">", prefix + "v2.1.66-rc1"}) {
            assertNull(url, UpdateChecker.tagFromReleaseUrl(url));
        }
    }

    @Test
    public void newerVersionComparesGreater() {
        assertTrue(UpdateChecker.compareVersions("2.1.20", "2.1.19") > 0);
        assertTrue(UpdateChecker.compareVersions("2.2.0", "2.1.99") > 0);
        assertTrue(UpdateChecker.compareVersions("3.0.0", "2.9.9") > 0);
    }

    @Test
    public void olderVersionComparesLess() {
        assertTrue(UpdateChecker.compareVersions("2.1.19", "2.1.20") < 0);
        assertTrue(UpdateChecker.compareVersions("2.0.30", "2.1.0") < 0);
    }

    @Test
    public void vPrefixAndMissingSegmentsAreTolerated() {
        assertEquals(0, UpdateChecker.compareVersions("v2.1.20", "2.1.20"));
        assertEquals(0, UpdateChecker.compareVersions("2.1", "2.1.0"));
        assertTrue(UpdateChecker.compareVersions("v2.1.20", "2.1.19") > 0);
    }

    @Test
    public void releaseTagSuffixIgnoredAfterDigits() {
        assertEquals(0, UpdateChecker.compareVersions("2.1.20-beta", "2.1.20"));
        assertTrue(UpdateChecker.compareVersions("2.1.21-beta", "2.1.20") > 0);
    }

    @Test
    public void readAllRejectsAnExpiredDeadline() {
        InputStream input = new ByteArrayInputStream("data".getBytes(StandardCharsets.UTF_8));
        assertThrows(SocketTimeoutException.class,
                () -> UpdateChecker.readAll(input, System.nanoTime() - 1L));
    }

    @Test
    public void readAllStopsAStreamThatExceedsTheDeadline() {
        InputStream slow = new InputStream() {
            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                try {
                    Thread.sleep(120L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException(interrupted);
                }
                buffer[offset] = 'x';
                return 1;
            }
        };
        long started = System.nanoTime();
        long deadline = started + TimeUnit.MILLISECONDS.toNanos(40L);
        assertThrows(SocketTimeoutException.class,
                () -> UpdateChecker.readAll(slow, deadline));
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        assertTrue("slow stream was not stopped promptly: " + elapsedMs,
                elapsedMs < 1500L);
    }
}
