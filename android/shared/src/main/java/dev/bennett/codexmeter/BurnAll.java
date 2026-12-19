package dev.bennett.codexmeter;

/**
 * "Burn all": a weekly or longer limit that will reset soon with a lot left over. At the pace used so far this
 * window, part of the allowance would go unused, so it is worth spending now.
 *
 * <p>The rule: the window is a day or longer, at most a quarter of it is left (under 42 hours of a week, under
 * 7.5 days of a month), and the pace so far would still leave at least {@link #MIN_UNUSED}% unused at the reset.
 * For example, a weekly limit at 50% used after six days spends about 8% a day, so with one day left about 42%
 * would go unused.
 */
public final class BurnAll {
    public static final String SECTION = "burn";
    public static final String TITLE = "Burn all";
    /** The card line on every meter in surplus, on Priority and on the provider's own page. */
    public static final String LABEL = "Surplus to burn";

    static final long MIN_WINDOW_SECONDS = 86_400L;
    static final double MAX_TIME_LEFT = 0.25;
    static final int MIN_UNUSED = 25;

    private BurnAll() {
    }

    /** The percent of the allowance that would go unused at the reset at the pace so far, or -1 when not in surplus. */
    public static int surplus(UsageWindow window, long fetchedAtMillis, long nowMillis) {
        if (window == null || window.windowSeconds < MIN_WINDOW_SECONDS) {
            return -1;
        }
        long resetAt = window.effectiveResetAtMillis(fetchedAtMillis);
        long windowMillis = window.windowSeconds * 1000L;
        long leftMillis = resetAt - nowMillis;
        if (resetAt <= 0L || leftMillis <= 0L || leftMillis > windowMillis * MAX_TIME_LEFT) {
            return -1;
        }
        int left = window.remainingPercent();
        long elapsedMillis = Math.max(1L, windowMillis - leftMillis);
        double projectedUse = window.usedPercent * (double) leftMillis / elapsedMillis;
        int unused = (int) Math.floor(left - projectedUse);
        return unused >= MIN_UNUSED ? unused : -1;
    }

    public static boolean inSurplus(UsageWindow window, long fetchedAtMillis, long nowMillis) {
        return surplus(window, fetchedAtMillis, nowMillis) >= 0;
    }

    /** The value beside {@link #LABEL}: how much would go unused at the pace so far. */
    public static String unusedText(int surplus) {
        return "~" + surplus + "% unused";
    }
}
