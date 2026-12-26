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

    /** Why a refill between these two readings is not real, or "" when it could be. */
    static String noise(UsageSnapshot previous, UsageSnapshot current, UsageWindow before, UsageWindow after) {
        if (previous == null || current == null || before == null || after == null) return "";
        if (routeChanged(previous, current)) return "route_changed";
        if (blockedByLonger(current, after) || blockedByLonger(previous, before)) return "longer_limit_used_up";
        return "";
    }

    /** The provider answered from a different route (a weekly limit appeared or vanished), so values don't compare. */
    static boolean routeChanged(UsageSnapshot previous, UsageSnapshot current) {
        if (previous == null || current == null) return false;
        return (previous.weekly == null) != (current.weekly == null)
                || (previous.fiveHour == null) != (current.fiveHour == null);
    }

    /** A longer limit of the same kind is used up, so this shorter one can't give usage back. */
    static boolean blockedByLonger(UsageSnapshot snapshot, UsageWindow window) {
        if (snapshot == null || window == null || window.windowSeconds <= 0L) return false;
        boolean main = window == snapshot.fiveHour || window == snapshot.weekly || window == snapshot.monthly;
        if (main) {
            return usedUpLonger(snapshot.fiveHour, window) || usedUpLonger(snapshot.weekly, window)
                    || usedUpLonger(snapshot.monthly, window);
        }
        for (UsageLimit limit : snapshot.additionalLimits) {
            if (limit != null && usedUpLonger(limit.primary, window)) return true;
        }
        return false;
    }

    private static boolean usedUpLonger(UsageWindow other, UsageWindow window) {
        return other != null && other != window && other.windowSeconds > window.windowSeconds
                && other.remainingPercent() <= 0;
    }

    static boolean suspect(UsageSnapshot previous, UsageSnapshot current) {
        if (previous == null || current == null) return false;
        if (routeChanged(previous, current)) return true;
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

    /** A short, token-free summary of a reading for the refill log. */
    static String describe(UsageSnapshot s) {
        if (s == null) return "none";
        StringBuilder b = new StringBuilder();
        part(b, "5h", s.fiveHour, s);
        part(b, "wk", s.weekly, s);
        part(b, "mo", s.monthly, s);
        for (UsageLimit l : s.additionalLimits) {
            if (l != null) part(b, l.id, l.primary, s);
        }
        b.append("at=").append(s.fetchedAtMillis);
        return b.toString();
    }

    private static void part(StringBuilder b, String name, UsageWindow w, UsageSnapshot s) {
        if (w == null) return;
        long reset = CelebrationDetector.expectedResetMillis(s, w);
        b.append(name).append('=').append(w.usedPercent).append("%used");
        if (reset > 0L && s.fetchedAtMillis > 0L) b.append("/reset+").append((reset - s.fetchedAtMillis) / 60000L).append('m');
        b.append(' ');
    }
}
