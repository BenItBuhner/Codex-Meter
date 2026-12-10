package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class WatchMeters {
    public static final String KIND_SHORT = "short";
    public static final String KIND_WEEKLY = "weekly";
    public static final String KIND_MONTHLY = "monthly";
    public static final String KIND_LIMIT = "limit";

    private static final int MAX_LABEL = 12;

    private WatchMeters() {
    }

    public static final class Meter {
        public final String kind;
        public final String shortLabel;
        public final String label;
        public final UsageWindow window;

        Meter(String kind, String shortLabel, String label, UsageWindow window) {
            this.kind = kind;
            this.shortLabel = shortLabel;
            this.label = label;
            this.window = window;
        }

        public boolean longCadence() {
            return KIND_WEEKLY.equals(kind) || KIND_MONTHLY.equals(kind)
                    || (window != null && window.windowSeconds >= TimeUnit.DAYS.toSeconds(2));
        }
    }

    public static List<Meter> all(UsageSnapshot snapshot, long nowMillis) {
        List<Meter> meters = new ArrayList<>();
        if (snapshot == null) return meters;
        long observed = snapshot.fetchedAtMillis;
        UsageWindow shortWindow = UsageSnapshot.currentWindow(snapshot.fiveHour, observed,
                nowMillis);
        if (shortWindow != null) {
            meters.add(new Meter(KIND_SHORT, shortLabel(shortWindow), longLabel(shortWindow),
                    shortWindow));
        }
        UsageWindow weekly = UsageSnapshot.currentWindow(snapshot.weekly, observed, nowMillis);
        if (weekly != null) meters.add(new Meter(KIND_WEEKLY, "Week", "Weekly", weekly));
        UsageWindow monthly = UsageSnapshot.currentWindow(snapshot.monthly, observed, nowMillis);
        if (monthly != null) meters.add(new Meter(KIND_MONTHLY, "Month", "Monthly", monthly));
        for (UsageLimit limit : snapshot.additionalLimits) {
            if (limit == null) continue;
            UsageWindow window = limit.primary != null ? limit.primary : limit.secondary;
            window = UsageSnapshot.currentWindow(window, observed, nowMillis);
            if (window == null) continue;
            String name = limit.displayName();
            meters.add(new Meter(KIND_LIMIT, Text.ellipsize(Text.orDefault(name, "Limit"), MAX_LABEL), name, window));
        }
        return meters;
    }

    public static Meter primary(UsageSnapshot snapshot, long nowMillis) {
        List<Meter> meters = all(snapshot, nowMillis);
        return meters.isEmpty() ? null : meters.get(0);
    }

    public static Meter secondary(UsageSnapshot snapshot, long nowMillis) {
        List<Meter> meters = all(snapshot, nowMillis);
        return meters.size() < 2 ? null : meters.get(1);
    }

    public static UsageWindow window(Meter meter) {
        return meter == null ? null : meter.window;
    }

    public static String pairShortText(UsageSnapshot snapshot, long nowMillis) {
        Meter first = primary(snapshot, nowMillis);
        Meter second = secondary(snapshot, nowMillis);
        String left = WearGlanceFormat.remainingNumberText(window(first));
        return second == null ? left
                : left + "·" + WearGlanceFormat.remainingNumberText(second.window);
    }

    public static String pairLongText(UsageSnapshot snapshot, long nowMillis) {
        Meter first = primary(snapshot, nowMillis);
        Meter second = secondary(snapshot, nowMillis);
        if (first == null) return "No usage yet";
        String text = first.shortLabel + " " + WearGlanceFormat.remainingPercentText(first.window);
        return second == null ? text : text + " · " + second.shortLabel + " "
                + WearGlanceFormat.remainingPercentText(second.window);
    }

    public static int constrainedRemaining(UsageSnapshot snapshot, long nowMillis) {
        Meter first = primary(snapshot, nowMillis);
        Meter second = secondary(snapshot, nowMillis);
        if (first == null) return 0;
        if (second == null) return first.window.remainingPercent();
        return Math.min(first.window.remainingPercent(), second.window.remainingPercent());
    }

    public static Meter nextReset(UsageSnapshot snapshot, long nowMillis) {
        Meter best = null;
        long bestAt = Long.MAX_VALUE;
        if (snapshot == null) return null;
        for (Meter meter : all(snapshot, nowMillis)) {
            long at = meter.window.effectiveResetAtMillis(snapshot.fetchedAtMillis);
            if (at > nowMillis && at < bestAt) {
                best = meter;
                bestAt = at;
            }
        }
        return best;
    }

    static String shortLabel(UsageWindow window) {
        long seconds = window.windowSeconds;
        if (seconds <= 0L) return "Now";
        long hours = Math.round(seconds / 3600.0);
        if (seconds >= TimeUnit.HOURS.toSeconds(20)) return "Day";
        return Math.max(1L, hours) + "h";
    }

    static String longLabel(UsageWindow window) {
        long seconds = window.windowSeconds;
        if (seconds <= 0L) return "Current";
        if (seconds >= TimeUnit.HOURS.toSeconds(20)) return "Daily";
        long hours = Math.max(1L, Math.round(seconds / 3600.0));
        return hours + "-hour";
    }
}
