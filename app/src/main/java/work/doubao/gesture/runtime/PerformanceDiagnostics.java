package work.doubao.gesture.runtime;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;

import java.util.Arrays;
import java.util.Locale;

/** In-process counters only. The settings UI starts and stops sessions on the main thread. */
public final class PerformanceDiagnostics {
    static volatile Session active;
    private static Session last;

    private PerformanceDiagnostics() {}

    public static boolean running() { return active != null; }

    public static void start() {
        stop();
        Session session = new Session();
        last = active = session;
        session.main.postDelayed(session.timeout, 60_000L);
    }

    public static void stop() {
        Session session = active;
        active = null;
        if (session != null) {
            session.main.removeCallbacks(session.timeout);
            session.clock.removeFrameCallback(session);
        }
    }

    public static void clear() {
        stop();
        last = null;
    }

    public static String report() {
        if (last == null) return "开始后请切回键盘连续打字，再回来查看。采样 60 秒后自动停止。"
                + "\n\n仅在当前输入法进程内统计次数和耗时，不记录按键或输入内容。";
        return (running() ? "采样中，60 秒后自动停止" : "采样已停止") + last.summary();
    }

    static final class Samples {
        private final long[] recent = new long[512];
        private int count;
        private long total, max;

        void add(long ns) {
            recent[count++ % recent.length] = ns;
            total += ns;
            max = Math.max(max, ns);
        }

        String describe() {
            if (count == 0) return "暂无样本";
            long[] sorted = Arrays.copyOf(recent, Math.min(count, recent.length));
            Arrays.sort(sorted);
            return String.format(Locale.ROOT,
                    "%d 次，平均 %.3f，最大 %.3f ms\nP95 %.3f，P99 %.3f ms", count,
                    total / 1e6 / count, max / 1e6,
                    sorted[(95 * sorted.length - 1) / 100] / 1e6,
                    sorted[(99 * sorted.length - 1) / 100] / 1e6);
        }
    }

    static final class Session implements Choreographer.FrameCallback {
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Choreographer clock = Choreographer.getInstance();
        private final Runnable timeout = () -> { if (active == this) stop(); };
        private final Samples touches = new Samples(), intervals = new Samples();
        private int pointers, draws, labels, selections, boards;
        private long labelNs, selectionNs;
        private long untilMs, previousFrame;
        private boolean posted;

        synchronized void touch(long ns, boolean pointer) {
            touches.add(ns);
            if (pointer) pointers++;
            if (active != this || Looper.myLooper() != Looper.getMainLooper()) return;
            long now = SystemClock.uptimeMillis();
            if (now >= untilMs) previousFrame = 0;
            untilMs = now + 200;
            if (!posted) {
                posted = true;
                clock.postFrameCallback(this);
            }
        }

        @Override public synchronized void doFrame(long frameTimeNanos) {
            posted = false;
            if (active != this || SystemClock.uptimeMillis() >= untilMs) {
                previousFrame = 0;
                return;
            }
            if (previousFrame > 0 && frameTimeNanos > previousFrame) {
                intervals.add(frameTimeNanos - previousFrame);
            }
            previousFrame = frameTimeNanos;
            posted = true;
            clock.postFrameCallback(this);
        }

        synchronized void draw() { draws++; }
        synchronized void label(long ns) { labels++; labelNs += ns; }
        synchronized void selection(long ns) { selections++; selectionNs += ns; }
        synchronized void boardRead() { boards++; }

        synchronized String summary() {
            return "\n\n模块触摸处理\n" + touches.describe()
                    + "\n\n输入期间主线程帧回调间隔\n" + intervals.describe()
                    + String.format(Locale.ROOT, "\n\n额外手指按下 %d 次，键盘类型读取 %d 次"
                            + "\n绘制回调 %d 次，标签回调 %d 次，共 %.2f ms"
                            + "\n选区查询 %d 次，共 %.2f ms", pointers, boards, draws, labels,
                            labelNs / 1e6, selections, selectionNs / 1e6)
                    + "\n\n分位数取最近 512 个样本。帧间隔仅供参考，不能代表实际显示帧率。";
        }
    }
}
