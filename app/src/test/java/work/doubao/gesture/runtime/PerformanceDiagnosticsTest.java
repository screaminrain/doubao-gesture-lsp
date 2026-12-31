package work.doubao.gesture.runtime;

import static org.junit.Assert.*;

import android.os.Looper;
import java.time.Duration;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PerformanceDiagnosticsTest {
    @After public void reset() { PerformanceDiagnostics.clear(); }

    @Test public void samplesUseRecentWindowAndWholeSessionMaximum() {
        PerformanceDiagnostics.Samples samples = new PerformanceDiagnostics.Samples();
        for (int i = 1; i <= 100; i++) samples.add(i * 1_000_000L);
        assertTrue(samples.describe().contains("P95 95.000，P99 99.000"));
        for (int i = 0; i < 512; i++) samples.add(500_000L);
        assertTrue(samples.describe().contains("最大 100.000"));
        assertTrue(samples.describe().contains("P95 0.500，P99 0.500"));
    }

    @Test public void optInAutoStopsKeepsReportAndCanClear() {
        assertFalse(PerformanceDiagnostics.running());
        PerformanceDiagnostics.start();
        PerformanceDiagnostics.Session session = PerformanceDiagnostics.active;
        session.draw();
        session.label(560_000L);
        session.selection(1_200_000L);
        session.boardRead();
        session.touch(1_000L, true);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(60));
        assertFalse(PerformanceDiagnostics.running());
        String report = PerformanceDiagnostics.report();
        assertTrue(report.contains("额外手指按下 1 次，键盘类型读取 1 次"));
        assertTrue(report.contains("绘制回调 1 次，标签回调 1 次，共 0.56 ms"));
        assertTrue(report.contains("选区查询 1 次，共 1.20 ms"));
        PerformanceDiagnostics.clear();
        assertFalse(PerformanceDiagnostics.report().contains("选区查询"));
    }

    @Test public void idleGapIsExcludedAndStoppedCallbacksIgnored() {
        PerformanceDiagnostics.start();
        PerformanceDiagnostics.Session session = PerformanceDiagnostics.active;
        session.touch(1_000, false);
        session.doFrame(10_000_000L);
        session.doFrame(18_000_000L);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(3));
        session.touch(1_000, false);
        session.doFrame(3_018_000_000L);
        session.doFrame(3_028_000_000L);
        PerformanceDiagnostics.stop();
        session.doFrame(3_100_000_000L);
        assertTrue(PerformanceDiagnostics.report().contains("2 次，平均 9.000，最大 10.000"));
    }
}
