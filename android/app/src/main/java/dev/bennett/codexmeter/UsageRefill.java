package dev.bennett.codexmeter;

final class UsageRefill {
    private UsageRefill() {}

    static final long UNKNOWN_RESET = -1L;
    static final long ALARM_TOLERANCE_MS = 60_000L;

    enum Action {
        NONE,
        ARM,
        BACK
    }

    static final class Decision {
        final Action action;
        final long resetAt;
        final int left;

        Decision(Action action, long resetAt, int left) {
            this.action = action;
            this.resetAt = resetAt;
            this.left = left;
        }
    }

    static boolean usedUp(UsageWindow w) {
        return w != null && w.windowSeconds > 0L && w.remainingPercent() <= 0;
    }

    static Decision decide(long armed, UsageWindow w, long observedAt, long now) {
        if (w == null || w.windowSeconds <= 0L) {
            return new Decision(Action.NONE, armed, -1);
        }
        if (usedUp(w)) {
            long resetAt = w.effectiveResetAtMillis(observedAt);
            long target;
            if (resetAt > now) {
                target = resetAt;
            } else if (resetAt <= 0L) {
                target = UNKNOWN_RESET;
            } else {
                return new Decision(Action.NONE, armed, -1);
            }
            if (target == armed || (target > 0L && armed > 0L
                    && Math.abs(target - armed) < ALARM_TOLERANCE_MS)) {
                return new Decision(Action.NONE, armed, -1);
            }
            return new Decision(Action.ARM, target, 0);
        }
        if (armed != 0L) {
            return new Decision(Action.BACK, 0L, w.remainingPercent());
        }
        return new Decision(Action.NONE, 0L, -1);
    }

    static boolean alarmStillDue(long armed, long alarmResetAt) {
        return armed > 0L && alarmResetAt > 0L && Math.abs(armed - alarmResetAt) < ALARM_TOLERANCE_MS;
    }

    static String title(String provider) {
        return provider + " usage is back";
    }

    static String text(String provider, String label, int left) {
        String limit = "Your " + lower(label) + " limit";
        if (left >= 0) {
            return limit + " refilled to " + left + "% left. You can use " + provider + " again.";
        }
        return limit + " has reset. You can use " + provider + " again.";
    }

    private static String lower(String label) {
        return label == null || label.isEmpty() ? "usage" : label.toLowerCase(java.util.Locale.ROOT);
    }
}
