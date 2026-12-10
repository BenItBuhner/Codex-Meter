package dev.bennett.codexmeter;

import java.util.concurrent.TimeUnit;

public final class ClaudeResetAutoUse {
    public static final long MAX_STATUS_AGE_MS = TimeUnit.MINUTES.toMillis(2);

    public static final String FIRE_EXPIRING = "fire_expiring";
    public static final String FIRE_LOW_USAGE = "fire_low_usage";
    public static final String WAIT = "wait";
    public static final String SKIP_ALREADY_TRIED = "skip_already_tried";
    public static final String SKIP_NO_MATCHING_RESET = "skip_no_matching_reset";
    public static final String SKIP_REFILLS_SOON = "skip_refills_soon";

    public final String outcome;
    public final ClaudeSavedResets.Grant grant;
    public final String attemptKey;
    public final String windowLabel;
    public final int remainingPercent;
    public final long resetAtMillis;

    private ClaudeResetAutoUse(String outcome, ClaudeSavedResets.Grant grant, String attemptKey,
            String windowLabel, int remainingPercent) {
        this(outcome, grant, attemptKey, windowLabel, remainingPercent, 0L);
    }

    private ClaudeResetAutoUse(String outcome, ClaudeSavedResets.Grant grant, String attemptKey,
            String windowLabel, int remainingPercent, long resetAtMillis) {
        this.outcome = outcome;
        this.grant = grant;
        this.attemptKey = attemptKey == null ? "" : attemptKey;
        this.windowLabel = windowLabel == null ? "" : windowLabel;
        this.remainingPercent = remainingPercent;
        this.resetAtMillis = resetAtMillis;
    }

    public boolean fires() {
        return FIRE_EXPIRING.equals(outcome) || FIRE_LOW_USAGE.equals(outcome);
    }

    public static ClaudeResetAutoUse evaluate(ClaudeSavedResets status, UsageSnapshot usage,
            boolean expiryEnabled, long leadMillis, boolean lowUsageEnabled, int threshold,
            String metric, String lastExpiryKey, String lastLowUsageToken, long nowMillis) {
        return evaluate(status, usage, expiryEnabled, leadMillis, lowUsageEnabled, threshold,
                metric, ResetCreditLowUsageAutoUse.DEFAULT_WAIT_MINUTES,
                ResetCreditLowUsageAutoUse.DEFAULT_WAIT_MINUTES, lastExpiryKey,
                lastLowUsageToken, nowMillis);
    }

    public static ClaudeResetAutoUse evaluate(ClaudeSavedResets status, UsageSnapshot usage,
            boolean expiryEnabled, long leadMillis, boolean lowUsageEnabled, int threshold,
            String metric, int fiveHourWaitMinutes, int weeklyWaitMinutes, String lastExpiryKey,
            String lastLowUsageToken, long nowMillis) {
        if ((!expiryEnabled && !lowUsageEnabled) || status == null
                || status.fetchedAtMillis <= 0L
                || nowMillis - status.fetchedAtMillis > MAX_STATUS_AGE_MS) {
            return waiting();
        }
        ClaudeResetAutoUse skipped = null;
        if (expiryEnabled) {
            long lead = ResetCreditExpiryApply.normalizeLead(leadMillis);
            ClaudeSavedResets.Grant expiring = null;
            for (ClaudeSavedResets.Grant grant : status.grants) {
                if (!grant.hasResets(nowMillis) || !grant.usableNow
                        || grant.endsAtMillis <= 0L
                        || grant.endsAtMillis - nowMillis > lead) {
                    continue;
                }
                if (expiring == null || grant.endsAtMillis < expiring.endsAtMillis) {
                    expiring = grant;
                }
            }
            if (expiring != null) {
                String key = "expiry:" + expiring.id + ":" + expiring.resetsLeft;
                if (!key.equals(lastExpiryKey)) {
                    return new ClaudeResetAutoUse(FIRE_EXPIRING, expiring, key, "", -1);
                }
                skipped = new ClaudeResetAutoUse(SKIP_ALREADY_TRIED, expiring, key, "", -1);
            }
        }
        if (lowUsageEnabled && usage != null) {
            ResetCreditLowUsageAutoUse low = ResetCreditLowUsageAutoUse.evaluate(usage, metric,
                    threshold, status.availableCount(nowMillis), lastLowUsageToken,
                    fiveHourWaitMinutes, weeklyWaitMinutes, nowMillis);
            if (low.fires()) {
                ClaudeSavedResets.Grant grant = status.usableGrantFor(low.windowLabel, nowMillis);
                if (grant == null) {
                    return new ClaudeResetAutoUse(SKIP_NO_MATCHING_RESET, null, low.windowToken,
                            low.windowLabel, low.remainingPercent);
                }
                return new ClaudeResetAutoUse(FIRE_LOW_USAGE, grant, low.windowToken,
                        low.windowLabel, low.remainingPercent);
            }
            if (ResetCreditLowUsageAutoUse.SKIP_ALREADY_USED.equals(low.outcome)) {
                return new ClaudeResetAutoUse(SKIP_ALREADY_TRIED, null, low.windowToken,
                        low.windowLabel, low.remainingPercent);
            }
            if (ResetCreditLowUsageAutoUse.SKIP_RESET_IMMINENT.equals(low.outcome)
                    && skipped == null) {
                return new ClaudeResetAutoUse(SKIP_REFILLS_SOON, null, low.windowToken,
                        low.windowLabel, low.remainingPercent, low.resetAtMillis);
            }
        }
        return skipped == null ? waiting() : skipped;
    }

    private static ClaudeResetAutoUse waiting() {
        return new ClaudeResetAutoUse(WAIT, null, "", "", -1);
    }
}
