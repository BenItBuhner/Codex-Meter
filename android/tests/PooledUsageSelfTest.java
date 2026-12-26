package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PooledUsageSelfTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long HOUR = 3_600_000L;
    private static final long FIVE_HOURS = 18_000L;
    private static final long WEEK = 604_800L;
    private static final long MONTH = 2_592_000L;

    public static void main(String[] args) {
        averagesEveryAccountEqually();
        soonestResetWins();
        limitReachedNeedsEveryAccount();
        staleAndMissingAccountsAreLeftOut();
        differentCadencesStayApart();
        passedResetCountsAsFull();
        additionalLimitsPoolByName();
        pooledSnapshotForWidgets();
        widgetChoiceResolution();
        widgetChoiceStorage();
        System.out.println("Pooled usage: averages, soonest reset, stale accounts and widget account choices hold.");
    }

    private static UsageWindow window(int used, long seconds, long resetAtMillis) {
        return new UsageWindow(used, seconds, 0L, resetAtMillis / 1000L);
    }

    private static UsageSnapshot snapshot(UsageWindow five, UsageWindow weekly, UsageWindow monthly,
            long fetchedAt) {
        return new UsageSnapshot("", true, false, five, weekly, monthly, Collections.emptyList(),
                null, -1, fetchedAt);
    }

    private static PooledUsage.Member member(String id, UsageSnapshot snapshot) {
        return new PooledUsage.Member(id, id + "@example.com", "", snapshot, false);
    }

    private static void averagesEveryAccountEqually() {
        PooledUsage.Pool pool = PooledUsage.pool(Arrays.asList(
                member("plus", snapshot(window(37, FIVE_HOURS, NOW + 4 * HOUR),
                        window(61, WEEK, NOW + 100 * HOUR), null, NOW)),
                member("team", snapshot(window(82, FIVE_HOURS, NOW + 2 * HOUR),
                        window(44, WEEK, NOW + 70 * HOUR), null, NOW - HOUR))), NOW);
        check(pool.meters.size() == 2, "two pooled meters");
        PooledUsage.Meter five = pool.meter(DashboardSections.FIVE_HOUR);
        check(five.remainingPercent == 41, "(63 + 18) / 2 rounds to 41, got " + five.remainingPercent);
        check(five.reporting == 2 && five.lines.size() == 2, "both accounts listed");
        check(five.lines.get(0).remainingPercent == 63 && five.lines.get(1).remainingPercent == 18,
                "each line keeps its own percent");
        check("5-hour".equals(five.title), "five-hour title");
        PooledUsage.Meter weekly = pool.meter(DashboardSections.WEEKLY);
        check(weekly.remainingPercent == 48, "(39 + 56) / 2 rounds to 48, got " + weekly.remainingPercent);
        check(pool.fetchedAtMillis == NOW, "newest fetch time");
        check(PooledUsage.pool(null, NOW).meters.isEmpty(), "no accounts, no meters");
    }

    private static void soonestResetWins() {
        PooledUsage.Meter five = PooledUsage.pool(Arrays.asList(
                member("a", snapshot(window(10, FIVE_HOURS, NOW + 4 * HOUR), null, null, NOW)),
                member("b", snapshot(window(20, FIVE_HOURS, NOW + 2 * HOUR), null, null, NOW)),
                member("c", snapshot(new UsageWindow(30, FIVE_HOURS, 0L, 0L), null, null, NOW))),
                NOW).meter(DashboardSections.FIVE_HOUR);
        check(five.resetAtMillis == NOW + 2 * HOUR, "soonest reset");
        check(five.remainingPercent == 80, "three accounts averaged");
        check(five.lines.get(2).resetAtMillis == 0L, "an account without a reset time has none");
        check(five.window().resetAtMillis() == NOW + 2 * HOUR
                && five.window().remainingPercent() == 80, "pooled window");
    }

    private static void limitReachedNeedsEveryAccount() {
        PooledUsage.Meter mixed = PooledUsage.pool(Arrays.asList(
                member("a", snapshot(window(100, FIVE_HOURS, NOW + HOUR), null, null, NOW)),
                member("b", snapshot(window(40, FIVE_HOURS, NOW + HOUR), null, null, NOW))),
                NOW).meter(DashboardSections.FIVE_HOUR);
        check(!mixed.limitReached && mixed.remainingPercent == 30, "one account left keeps it open");
        check(mixed.lines.get(0).limitReached && !mixed.lines.get(1).limitReached, "line flags");
        PooledUsage.Meter all = PooledUsage.pool(Arrays.asList(
                member("a", snapshot(window(100, FIVE_HOURS, NOW + HOUR), null, null, NOW)),
                member("b", snapshot(window(100, FIVE_HOURS, NOW + 2 * HOUR), null, null, NOW))),
                NOW).meter(DashboardSections.FIVE_HOUR);
        check(all.limitReached && all.remainingPercent == 0, "every account at its limit");
    }

    private static void staleAndMissingAccountsAreLeftOut() {
        PooledUsage.Member fresh = member("fresh",
                snapshot(window(20, FIVE_HOURS, NOW + HOUR), null, null, NOW - HOUR));
        PooledUsage.Member stale = member("stale", snapshot(window(90, FIVE_HOURS, NOW + HOUR),
                null, null, NOW - PooledUsage.STALE_AFTER_MILLIS - 1L));
        PooledUsage.Member missing = member("missing", null);
        PooledUsage.Member edge = member("edge", snapshot(window(40, FIVE_HOURS, NOW + HOUR),
                null, null, NOW - PooledUsage.STALE_AFTER_MILLIS));
        PooledUsage.Pool pool = PooledUsage.pool(Arrays.asList(fresh, stale, missing, edge), NOW);
        PooledUsage.Meter five = pool.meter(DashboardSections.FIVE_HOUR);
        check(five.remainingPercent == 70 && five.reporting == 2,
                "only fresh accounts are averaged, got " + five.remainingPercent);
        check(five.lines.size() == 4, "every account has a line");
        check(!five.lines.get(1).updated && !five.lines.get(2).updated, "stale and missing say so");
        check(five.lines.get(0).updated && five.lines.get(3).updated, "fresh ones report");
        PooledUsage.Pool none = PooledUsage.pool(Arrays.asList(stale, missing), NOW);
        check(none.meters.isEmpty() && none.snapshot() == null, "nothing fresh, nothing pooled");
        check(PooledUsage.idle(none.members).size() == 2, "idle lines list every account");
    }

    private static void differentCadencesStayApart() {
        PooledUsage.Pool pool = PooledUsage.pool(Arrays.asList(
                member("weekly", snapshot(null, window(30, WEEK, NOW + 50 * HOUR), null, NOW)),
                member("monthly", snapshot(null, null, window(60, MONTH, NOW + 300 * HOUR), NOW))),
                NOW);
        check(pool.meters.size() == 2, "weekly and monthly are separate meters");
        PooledUsage.Meter weekly = pool.meter(DashboardSections.WEEKLY);
        PooledUsage.Meter monthly = pool.meter(DashboardSections.MONTHLY);
        check(weekly.remainingPercent == 70 && weekly.reporting == 1 && weekly.lines.size() == 1,
                "weekly holds its one account");
        check(monthly.remainingPercent == 40 && monthly.reporting == 1, "monthly holds the other");
        PooledUsage.Pool shortWindows = PooledUsage.pool(Arrays.asList(
                member("five", snapshot(window(10, FIVE_HOURS, NOW + HOUR), null, null, NOW)),
                member("day", snapshot(window(50, 86_400L, NOW + HOUR), null, null, NOW))), NOW);
        check(shortWindows.meters.size() == 2, "a 5-hour and a daily window are not averaged");
        check("5-hour".equals(shortWindows.meters.get(0).title)
                && "Daily".equals(shortWindows.meters.get(1).title), "cadence titles");
    }

    private static void passedResetCountsAsFull() {
        PooledUsage.Meter five = PooledUsage.pool(Arrays.asList(
                member("reset", snapshot(window(90, FIVE_HOURS, NOW - HOUR), null, null,
                        NOW - 2 * HOUR)),
                member("busy", snapshot(window(50, FIVE_HOURS, NOW + HOUR), null, null, NOW))),
                NOW).meter(DashboardSections.FIVE_HOUR);
        check(five.lines.get(0).remainingPercent == 100 && five.lines.get(0).resetAtMillis == 0L,
                "a window whose reset passed is full again");
        check(five.remainingPercent == 75 && five.resetAtMillis == NOW + HOUR, "pooled with it");
    }

    private static void additionalLimitsPoolByName() {
        UsageLimit one = new UsageLimit("opus", "Opus", "", true, false,
                window(20, WEEK, NOW + 30 * HOUR), null);
        UsageLimit two = new UsageLimit("opus", "Opus", "", true, false,
                window(60, WEEK, NOW + 20 * HOUR), null);
        PooledUsage.Pool pool = PooledUsage.pool(Arrays.asList(
                member("a", new UsageSnapshot("", true, false, null, null, null,
                        Collections.singletonList(one), null, -1, NOW)),
                member("b", new UsageSnapshot("", true, false, null, null, null,
                        Collections.singletonList(two), null, -1, NOW))), NOW);
        check(pool.meters.size() == 1, "one pooled limit");
        PooledUsage.Meter limit = pool.meters.get(0);
        check(DashboardSections.limitKey(one).equals(limit.sectionKey), "limit section key");
        check("Opus · Weekly".equals(limit.title) && limit.remainingPercent == 60
                && limit.resetAtMillis == NOW + 20 * HOUR, "limit pooled");
    }

    private static void pooledSnapshotForWidgets() {
        UsageSnapshot pooled = PooledUsage.pool(Arrays.asList(
                member("a", snapshot(window(20, FIVE_HOURS, NOW + HOUR),
                        window(40, WEEK, NOW + 90 * HOUR), null, NOW)),
                member("b", snapshot(window(60, FIVE_HOURS, NOW + 3 * HOUR),
                        window(80, WEEK, NOW + 30 * HOUR), null, NOW - HOUR))), NOW).snapshot();
        check(pooled.fiveHour.remainingPercent() == 60 && pooled.weekly.remainingPercent() == 40,
                "pooled windows");
        check(pooled.fiveHour.resetAtMillis() == NOW + HOUR
                && pooled.weekly.resetAtMillis() == NOW + 30 * HOUR, "pooled resets");
        check(pooled.monthly == null && !pooled.limitReached && pooled.fetchedAtMillis == NOW,
                "pooled snapshot shape");
    }

    private static void widgetChoiceResolution() {
        List<String> two = Arrays.asList("codex|id:a", "codex|id:b");
        List<String> one = Collections.singletonList("codex|id:a");
        check(WidgetAccounts.ACTIVE.equals(WidgetAccounts.resolve("", two, false)),
                "same as app follows the active account");
        check(WidgetAccounts.ALL.equals(WidgetAccounts.resolve("", two, true)),
                "same as app follows All");
        check(WidgetAccounts.ALL.equals(WidgetAccounts.resolve(WidgetAccounts.ALL, two, false)),
                "All regardless of the app");
        check("codex|id:b".equals(WidgetAccounts.resolve("codex|id:b", two, true)),
                "a chosen account wins over the app's view");
        check(WidgetAccounts.ACTIVE.equals(WidgetAccounts.resolve("codex|id:gone", two, false)),
                "a removed account falls back to same as app");
        check(WidgetAccounts.ALL.equals(WidgetAccounts.resolve("codex|id:gone", two, true)),
                "a removed account falls back to the app's All");
        check(WidgetAccounts.ACTIVE.equals(WidgetAccounts.resolve(WidgetAccounts.ALL, one, true)),
                "one account never pools");
        check(WidgetAccounts.ACTIVE.equals(WidgetAccounts.resolve(null, new ArrayList<>(), true)),
                "no accounts");
        check(WidgetAccounts.offersChoice(two) && !WidgetAccounts.offersChoice(one)
                && !WidgetAccounts.offersChoice(null), "the row needs two accounts");
    }

    private static void widgetChoiceStorage() {
        check("".equals(WidgetAccounts.choice(null, "codex"))
                && "".equals(WidgetAccounts.choice("", "codex"))
                && "".equals(WidgetAccounts.choice("not json", "codex")), "absent means same as app");
        String stored = WidgetAccounts.with("", "codex", WidgetAccounts.ALL);
        stored = WidgetAccounts.with(stored, "grok", WidgetAccounts.memberId("grok", "email:a@b.c"));
        check(WidgetAccounts.ALL.equals(WidgetAccounts.choice(stored, "codex")), "codex choice");
        check("grok|email:a@b.c".equals(WidgetAccounts.choice(stored, "grok")), "grok choice");
        check("".equals(WidgetAccounts.choice(stored, "claude_code")), "others untouched");
        stored = WidgetAccounts.with(stored, "codex", WidgetAccounts.SAME_AS_APP);
        check("".equals(WidgetAccounts.choice(stored, "codex")), "same as app clears the entry");
        check("".equals(WidgetAccounts.with(stored, "grok", "")), "an empty map stores nothing");
        check(WidgetAccounts.ALL.equals(WidgetAccounts.choice(
                WidgetAccounts.with("broken", "codex", WidgetAccounts.ALL), "codex")),
                "a broken value is replaced");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
