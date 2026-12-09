package dev.bennett.codexmeter;

final class RefillGuard {
    private RefillGuard() {}

    static final long CONFIRM_DELAY_MS = 120_000L;
    static final long MIN_CONFIRM_GAP_MS = 90_000L;
    static final long HOLD_EXPIRES_MS = 30L * 60L * 1000L;
    static final int MIN_REFILL_USED_PERCENT = 3;

    static boolean refilled(UsageWindow before, UsageWindow after) {
        return before != null && after != null
                && before.usedPercent >= MIN_REFILL_USED_PERCENT && after.usedPercent == 0;
    }

    static boolean suspect(UsageSnapshot previous, UsageSnapshot current) {
        if (previous == null || current == null) return false;
        long observedAt = current.fetchedAtMillis > 0L ? current.fetchedAtMillis : System.currentTimeMillis();
        if (suspect(previous, previous.fiveHour, current.fiveHour, observedAt)) return true;
        if (suspect(previous, previous.weekly, current.weekly, observedAt)) return true;
        if (suspect(previous, previous.monthly, current.monthly, observedAt)) return true;
        for (UsageLimit now : current.additionalLimits) {
            if (now == null || now.id.isEmpty() || now.primary == null) continue;
            for (UsageLimit before : previous.additionalLimits) {
                if (before == null || !now.id.equals(before.id)) continue;
                if (suspect(previous, before.primary, now.primary, observedAt)) return true;
            }
        }
        return false;
    }

    static boolean suspect(UsageSnapshot previous, UsageWindow before, UsageWindow after, long observedAt) {
        if (before == null || after == null) return false;
        boolean refilled = refilled(before, after);
        boolean back = before.windowSeconds > 0L && before.remainingPercent() <= 0 && after.remainingPercent() > 0;
        if (!refilled && !back) return false;
        long expected = CelebrationDetector.expectedResetMillis(previous, before);
        if (expected <= 0L) return back;
        return CelebrationDetector.wellBeforeReset(expected, observedAt);
    }

    static boolean hold(UsageSnapshot previous, UsageSnapshot current, long heldSince, long now) {
        if (!suspect(previous, current)) return false;
        return !confirms(heldSince, now);
    }

    static boolean confirms(long heldSince, long now) {
        if (heldSince <= 0L || heldSince > now) return false;
        long age = now - heldSince;
        return age >= MIN_CONFIRM_GAP_MS && age <= HOLD_EXPIRES_MS;
    }
}
