package dev.bennett.codexmeter;

import java.util.concurrent.TimeUnit;

public final class LowAlertGuard {
    public static final long CONFIRM_MILLIS = TimeUnit.SECONDS.toMillis(30);
    public static final long STALE_MILLIS = TimeUnit.HOURS.toMillis(3);

    public enum Action { CLEAR, SKIP, WAIT, ALERT }

    private LowAlertGuard() {
    }

    public static Action decide(boolean low, long observedAt, long pendingSince, long announcedResetAt,
            long resetAt, long windowSeconds) {
        if (!low) return Action.CLEAR;
        if (resetAt <= 0L || observedAt <= 0L) return Action.SKIP;
        if (announcedResetAt > 0L && observedAt
                < announcedResetAt + UsageWindow.resetWindowToleranceMillis(windowSeconds)) {
            return Action.SKIP;
        }
        if (pendingSince <= 0L || observedAt < pendingSince || observedAt - pendingSince > STALE_MILLIS) {
            return Action.WAIT;
        }
        return observedAt - pendingSince >= CONFIRM_MILLIS ? Action.ALERT : Action.WAIT;
    }
}
