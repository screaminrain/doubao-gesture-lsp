package swipe;

/** Per-drag distance and time accounting. There is deliberately no timer or delayed callback. */
final class MoveStepper {
    private static final int MAX_BURST = 2;
    private static final int MAX_PENDING = 2;
    private float lastX, lastY, remainingX, remainingY;
    private long lastStepMs;
    private int intervalMs;
    private boolean active, accelerated;
    int direction;

    void reset(float x, float y, String speed, long now) {
        lastX = x;
        lastY = y;
        remainingX = remainingY = 0;
        accelerated = false;
        intervalMs = "fast".equals(speed) ? 25 : "normal".equals(speed) ? 40
                : "adaptive".equals(speed) ? 0 : 60;
        lastStepMs = now - (intervalMs == 0 ? 60 : intervalMs);
        active = true;
    }

    void stop() {
        active = false;
        remainingX = remainingY = 0;
        accelerated = false;
    }

    // Legacy callers supply an explicit direction rather than a distance.
    int singleStep(int dir, long now) {
        if (!active || now - lastStepMs < (intervalMs == 0 ? 60 : intervalMs)) return 0;
        lastStepMs = now;
        direction = dir;
        remainingX = remainingY = 0;
        accelerated = false;
        return 1;
    }

    int dragTo(float x, float y, float vertical, float horizontal, long now) {
        if (!active) return 0;
        float dx = x - lastX;
        float dy = y - lastY;
        lastX = x;
        lastY = y;
        return byDelta(dx, dy, vertical, horizontal, now);
    }

    int byDelta(float dx, float dy, float vertical, float horizontal, long now) {
        if (!active || (dx == 0 && dy == 0) || !(horizontal > 0) || !(vertical > 0)) return 0;
        // A throttled step must not fire in the old direction when the user turns back.
        if (Math.abs(remainingX) >= horizontal && (remainingX * dx < 0 || Math.abs(dy) >= vertical)) {
            remainingX = 0;
            accelerated = false;
        }
        if (Math.abs(remainingY) >= vertical && (remainingY * dy < 0 || Math.abs(dx) >= horizontal)) {
            remainingY = 0;
            accelerated = false;
        }
        remainingX += dx;
        remainingY += dy;
        boolean alongX = Math.abs(remainingX) >= Math.abs(remainingY);
        float delta = alongX ? remainingX : remainingY;
        float threshold = alongX ? horizontal : vertical;
        if (Math.abs(delta) < threshold) return 0;

        int cells = (int) (Math.abs(delta) / threshold);
        // Accelerate only when the finger outruns the normal step interval.
        // Retain the fast interval until the next step, even if the backlog
        // cap below trimmed a three-cell drag to two cells while throttled.
        accelerated |= cells >= 3;
        int interval = intervalMs != 0 ? intervalMs : accelerated ? 25 : cells == 2 ? 40 : 60;
        int maxSteps = intervalMs == 60 ? 1 : MAX_BURST;
        int allowed = (int) Math.min(maxSteps, (now - lastStepMs) / interval);
        int steps = Math.max(0, Math.min(cells, allowed));
        float remainder = Math.copySign(Math.min(MAX_PENDING, cells - steps) * threshold
                + Math.abs(delta) % threshold, delta);
        // Drop orthogonal drift once a direction wins. Keep fractional and throttled travel.
        remainingX = alongX ? remainder : 0;
        remainingY = alongX ? 0 : remainder;
        if (steps > 0) {
            accelerated = false;
            direction = alongX ? (delta > 0 ? 3 : 2) : (delta > 0 ? 1 : 0);
            lastStepMs = now;
        }
        return steps;
    }
}
