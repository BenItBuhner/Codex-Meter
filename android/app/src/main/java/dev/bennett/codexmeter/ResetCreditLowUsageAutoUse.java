package dev.bennett.codexmeter;

import java.util.concurrent.TimeUnit;

public final class ResetCreditLowUsageAutoUse {
    public static final String METRIC_BOTH = "both";
    public static final String METRIC_FIVE_HOUR = "five_hour";
    public static final String METRIC_WEEKLY = "weekly";
    public static final int[] THRESHOLD_OPTIONS = {0, 1, 2, 5, 10};
    public static final int DEFAULT_THRESHOLD = 1;
    public static final int DEFAULT_WAIT_MINUTES = 15;
    public static final int[] FIVE_HOUR_WAIT_OPTIONS = {0, 5, 15, 30, 60, 120, 180, 240};
    public static final int[] WEEKLY_WAIT_OPTIONS =
            {0, 15, 30, 60, 180, 360, 720, 1440, 2880, 4320};
    public static final long MAX_SNAPSHOT_AGE_MS = TimeUnit.MINUTES.toMillis(2);

    public static final String FIRE = "fire";
    public static final String WAIT = "wait";
    public static final String SKIP_NO_CREDIT = "skip_no_credit";
    public static final String SKIP_RESET_IMMINENT = "skip_reset_imminent";
    public static final String SKIP_ALREADY_USED = "skip_already_used";

    public final String outcome;
    public final String windowLabel;
    public final int remainingPercent;
    public final String windowToken;
    public final long resetAtMillis;

    private ResetCreditLowUsageAutoUse(String outcome, String windowLabel, int remainingPercent,
            String windowToken, long resetAtMillis) {
        this.outcome = outcome;
        this.windowLabel = windowLabel == null ? "" : windowLabel;
        this.remainingPercent = remainingPercent;
        this.windowToken = windowToken == null ? "" : windowToken;
        this.resetAtMillis = Math.max(0L, resetAtMillis);
    }

    public boolean fires() {
        return FIRE.equals(outcome);
    }

    public static String normalizeMetric(String metric) {
        if (METRIC_FIVE_HOUR.equals(metric) || METRIC_WEEKLY.equals(metric)) return metric;
        return METRIC_BOTH;
    }

    public static int normalizeFiveHourWait(int minutes) {
        return normalizeWait(minutes, FIVE_HOUR_WAIT_OPTIONS);
    }

    public static int normalizeWeeklyWait(int minutes) {
        return normalizeWait(minutes, WEEKLY_WAIT_OPTIONS);
    }

    private static int normalizeWait(int minutes, int[] options) {
        for (int option : options) {
            if (option == minutes) return minutes;
        }
        return DEFAULT_WAIT_MINUTES;
    }

    public static String waitLabel(int minutes) {
        if (minutes <= 0) return "Don't wait";
        if (minutes < 60) return minutes == 1 ? "1 minute" : minutes + " minutes";
        if (minutes < 1440 || minutes % 1440 != 0) {
            int hours = minutes / 60;
            return hours == 1 ? "1 hour" : hours + " hours";
        }
        int days = minutes / 1440;
        return days == 1 ? "1 day" : days + " days";
    }

    public static int normalizeThreshold(int threshold) {
        for (int option : THRESHOLD_OPTIONS) {
            if (option == threshold) return threshold;
        }
        return DEFAULT_THRESHOLD;
    }

    public static ResetCreditLowUsageAutoUse evaluate(UsageSnapshot snapshot, String metric,
            int threshold, int availableCredits, String lastFiredToken, long nowMillis) {
        return evaluate(snapshot, metric, threshold, availableCredits, lastFiredToken,
                DEFAULT_WAIT_MINUTES, DEFAULT_WAIT_MINUTES, nowMillis);
    }

    public static ResetCreditLowUsageAutoUse evaluate(UsageSnapshot snapshot, String metric,
            int threshold, int availableCredits, String lastFiredToken, int fiveHourWaitMinutes,
            int weeklyWaitMinutes, long nowMillis) {
        if (snapshot == null || snapshot.fetchedAtMillis <= 0L
                || nowMillis - snapshot.fetchedAtMillis > MAX_SNAPSHOT_AGE_MS) {
            return waiting();
        }
        String watched = normalizeMetric(metric);
        int limit = normalizeThreshold(threshold);
        long observedAt = snapshot.fetchedAtMillis;
        UsageWindow[] windows = new UsageWindow[2];
        String[] labels = new String[2];
        if (!METRIC_WEEKLY.equals(watched)) {
            windows[0] = UsageSnapshot.currentWindow(snapshot.fiveHour, observedAt, nowMillis);
            labels[0] = "5-hour";
        }
        if (!METRIC_FIVE_HOUR.equals(watched)) {
            windows[1] = UsageSnapshot.currentWindow(snapshot.longWindow(), observedAt, nowMillis);
            labels[1] = snapshot.longWindowIsMonthly() ? "monthly" : "weekly";
        }
        int pick = -1;
        for (int index = 0; index < windows.length; index++) {
            UsageWindow window = windows[index];
            if (window == null || window.remainingPercent() > limit) continue;
            if (pick < 0 || window.remainingPercent() < windows[pick].remainingPercent()) {
                pick = index;
            }
        }
        if (pick < 0) return waiting();
        UsageWindow window = windows[pick];
        long resetAt = window.effectiveResetAtMillis(observedAt);
        String token = labels[pick] + ":" + resetAt;
        if (sameWindow(lastFiredToken, labels[pick], resetAt, window.windowSeconds)) {
            return new ResetCreditLowUsageAutoUse(SKIP_ALREADY_USED, labels[pick],
                    window.remainingPercent(), token, resetAt);
        }
        if (availableCredits == 0) {
            return new ResetCreditLowUsageAutoUse(SKIP_NO_CREDIT, labels[pick],
                    window.remainingPercent(), token, resetAt);
        }
        int waitMinutes = pick == 0 ? normalizeFiveHourWait(fiveHourWaitMinutes)
                : normalizeWeeklyWait(weeklyWaitMinutes);
        if (refillsWithin(resetAt, waitMinutes, nowMillis)) {
            return new ResetCreditLowUsageAutoUse(SKIP_RESET_IMMINENT, labels[pick],
                    window.remainingPercent(), token, resetAt);
        }
        return new ResetCreditLowUsageAutoUse(FIRE, labels[pick], window.remainingPercent(),
                token, resetAt);
    }

    public static boolean refillsWithin(long resetAtMillis, int waitMinutes, long nowMillis) {
        return waitMinutes > 0 && resetAtMillis > nowMillis
                && resetAtMillis - nowMillis <= TimeUnit.MINUTES.toMillis(waitMinutes);
    }

    private static boolean sameWindow(String lastFiredToken, String label, long resetAt,
            long windowSeconds) {
        if (lastFiredToken == null || lastFiredToken.isEmpty()) return false;
        int split = lastFiredToken.lastIndexOf(':');
        if (split <= 0) return false;
        if (!label.equals(lastFiredToken.substring(0, split))) return false;
        long lastReset;
        try {
            lastReset = Long.parseLong(lastFiredToken.substring(split + 1));
        } catch (NumberFormatException exception) {
            return false;
        }
        if (resetAt <= 0L || lastReset <= 0L) return resetAt == lastReset;
        return UsageWindow.sameResetWindow(lastReset, windowSeconds, resetAt, windowSeconds);
    }

    private static ResetCreditLowUsageAutoUse waiting() {
        return new ResetCreditLowUsageAutoUse(WAIT, "", -1, "", 0L);
    }
}
