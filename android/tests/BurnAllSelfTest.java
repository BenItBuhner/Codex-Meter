package dev.bennett.codexmeter;

public final class BurnAllSelfTest {
    private static final long HOUR = 3_600_000L;
    private static final long DAY = 24 * HOUR;
    private static final long WEEK_S = 604_800L;
    private static final long NOW = 1_800_000_000_000L;

    public static void main(String[] args) {
        halfLeftWithADayToGoIsSurplus();
        onPaceIsNotSurplus();
        tooEarlyInTheWeekIsNotSurplus();
        shortWindowsAreNeverSurplus();
        passedOrUnknownResetIsNotSurplus();
        monthlyUsesAQuarterOfTheWindow();
        System.out.println("Burn all: surplus near reset verified.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static UsageWindow window(int used, long seconds, long resetAt) {
        return new UsageWindow(used, seconds, 0L, resetAt / 1000L);
    }

    private static void halfLeftWithADayToGoIsSurplus() {
        int s = BurnAll.surplus(window(50, WEEK_S, NOW + DAY), NOW, NOW);
        // 50% over six days is ~8.3% a day: ~41% would be left at the reset
        check(s == 41, "half left, one day: " + s);
        check(BurnAll.unusedText(s).equals("~41% unused"), BurnAll.unusedText(s));
    }

    private static void onPaceIsNotSurplus() {
        check(BurnAll.surplus(window(85, WEEK_S, NOW + DAY), NOW, NOW) < 0, "on pace");
        // 40% left with 20 hours to go at ~0.4% an hour: ~31% would go unused
        check(BurnAll.surplus(window(60, WEEK_S, NOW + 20 * HOUR), NOW, NOW) == 31, "40% left");
        check(BurnAll.surplus(window(72, WEEK_S, NOW + 20 * HOUR), NOW, NOW) < 0, "28% left");
    }

    private static void tooEarlyInTheWeekIsNotSurplus() {
        check(BurnAll.surplus(window(10, WEEK_S, NOW + 3 * DAY), NOW, NOW) < 0, "three days left");
        check(BurnAll.surplus(window(10, WEEK_S, NOW + 41 * HOUR), NOW, NOW) >= 0, "41 hours left");
    }

    private static void shortWindowsAreNeverSurplus() {
        check(BurnAll.surplus(window(0, 18_000L, NOW + 10 * 60_000L), NOW, NOW) < 0, "5-hour");
    }

    private static void passedOrUnknownResetIsNotSurplus() {
        check(BurnAll.surplus(window(5, WEEK_S, NOW - HOUR), NOW, NOW) < 0, "passed");
        check(BurnAll.surplus(new UsageWindow(5, WEEK_S, 0L, 0L), NOW, NOW) < 0, "unknown");
        check(BurnAll.surplus(null, NOW, NOW) < 0, "null");
    }

    private static void monthlyUsesAQuarterOfTheWindow() {
        long month = 2_592_000L;
        check(BurnAll.surplus(window(30, month, NOW + 7 * DAY), NOW, NOW) >= 0, "monthly, a week left");
        check(BurnAll.surplus(window(30, month, NOW + 8 * DAY), NOW, NOW) < 0, "monthly, eight days left");
    }
}
