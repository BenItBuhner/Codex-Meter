package dev.bennett.codexmeter;

public final class NowBarPercentMode {
    public static final String AUTO = "auto";
    public static final String FIVE_HOUR = "five_hour";
    public static final String WEEKLY = "weekly";

    private NowBarPercentMode() {
    }

    public static String normalize(String mode) {
        if (FIVE_HOUR.equals(mode) || WEEKLY.equals(mode)) {
            return mode;
        }
        return AUTO;
    }

    public static String normalizeFocusMetric(String focus) {
        if (FIVE_HOUR.equals(focus) || WEEKLY.equals(focus)) {
            return focus;
        }
        return null;
    }

    public static String triggeredFocus(String autoStartMetric, int threshold,
            UsageWindow fiveHour, UsageWindow weekly) {
        String watched = NowBarAutoStart.normalizeMetric(autoStartMetric);
        boolean fiveTriggered = fiveHour != null
                && !NowBarAutoStart.METRIC_WEEKLY.equals(watched)
                && fiveHour.remainingPercent() <= threshold;
        boolean weeklyTriggered = weekly != null
                && !NowBarAutoStart.METRIC_FIVE_HOUR.equals(watched)
                && weekly.remainingPercent() <= threshold;
        if (fiveTriggered && weeklyTriggered) {
            return fiveHour.remainingPercent() <= weekly.remainingPercent()
                    ? FIVE_HOUR : WEEKLY;
        }
        if (fiveTriggered) return FIVE_HOUR;
        if (weeklyTriggered) return WEEKLY;
        return null;
    }

    public static String lowerRemainingFocus(UsageWindow fiveHour, UsageWindow weekly) {
        if (fiveHour != null && weekly != null) {
            return fiveHour.remainingPercent() <= weekly.remainingPercent()
                    ? FIVE_HOUR : WEEKLY;
        }
        if (fiveHour != null) return FIVE_HOUR;
        if (weekly != null) return WEEKLY;
        return null;
    }

    public static String resolveFocus(String mode, UsageWindow fiveHour, UsageWindow weekly,
            String lockedFocusMetric) {
        String normalized = normalize(mode);
        if (FIVE_HOUR.equals(normalized)) {
            if (fiveHour != null) return FIVE_HOUR;
            if (weekly != null) return WEEKLY;
            return null;
        }
        if (WEEKLY.equals(normalized)) {
            if (weekly != null) return WEEKLY;
            if (fiveHour != null) return FIVE_HOUR;
            return null;
        }
        String locked = normalizeFocusMetric(lockedFocusMetric);
        if (FIVE_HOUR.equals(locked) && fiveHour != null) return FIVE_HOUR;
        if (WEEKLY.equals(locked) && weekly != null) return WEEKLY;
        return lowerRemainingFocus(fiveHour, weekly);
    }

    public static UsageWindow selectWindow(String focus, UsageWindow fiveHour,
            UsageWindow weekly) {
        if (WEEKLY.equals(focus)) {
            return weekly != null ? weekly : fiveHour;
        }
        if (FIVE_HOUR.equals(focus)) {
            return fiveHour != null ? fiveHour : weekly;
        }
        return fiveHour != null ? fiveHour : weekly;
    }

    public static boolean isWeeklyFocus(String focus) {
        return WEEKLY.equals(normalizeFocusMetric(focus));
    }

    public static String focusForSettingsChange(String mode, UsageWindow fiveHour,
            UsageWindow weekly, String sessionAutoTriggerFocus) {
        String normalized = normalize(mode);
        if (!AUTO.equals(normalized)) {
            return resolveFocus(normalized, fiveHour, weekly, null);
        }
        return resolveFocus(AUTO, fiveHour, weekly, sessionAutoTriggerFocus);
    }
}
