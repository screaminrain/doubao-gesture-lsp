package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class AppLauncherQueueTest {
    @Test
    public void fullBacklogDropsOldestPendingLaunch() throws Exception {
        ThreadPoolExecutor executor = AppLauncher.createLaunchExecutor(1);
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<Integer> order = Collections.synchronizedList(new ArrayList<>());
        try {
            executor.execute(() -> {
                order.add(1);
                running.countDown();
                try {
                    release.await();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(running.await(2, TimeUnit.SECONDS));
            executor.execute(() -> order.add(2));
            executor.execute(() -> order.add(3));
            release.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS));
            assertEquals(Arrays.asList(1, 3), order);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
}
