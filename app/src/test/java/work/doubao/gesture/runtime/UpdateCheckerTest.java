package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public class UpdateCheckerTest {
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
