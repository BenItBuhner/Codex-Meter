using CodexMeter.Core.Models;

namespace CodexMeter.Core.Tests;

public class PooledUsageTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.FromUnixTimeMilliseconds(1_800_000_000_000);
    private static readonly TimeSpan Hour = TimeSpan.FromHours(1);
    private const long FiveHours = 18_000, Week = 604_800, Month = 2_592_000;

    private static UsageWindow Window(int used, long seconds, DateTimeOffset? resetAt) => new(used, seconds, 0, resetAt);

    private static UsageSnapshot Snapshot(UsageWindow? five, UsageWindow? weekly, UsageWindow? monthly, DateTimeOffset fetchedAt,
        IReadOnlyList<UsageLimit>? limits = null) =>
        new("", true, false, five, weekly, monthly, null, limits, null, null, fetchedAt);

    private static PooledUsage.Member Member(string id, UsageSnapshot? snapshot, bool needsSignIn = false) =>
        new(id, id + "@example.com", "", snapshot, needsSignIn);

    [Fact]
    public void AveragesEveryAccountEqually()
    {
        var pool = PooledUsage.Build(
        [
            Member("plus", Snapshot(Window(37, FiveHours, Now + 4 * Hour), Window(61, Week, Now + 100 * Hour), null, Now)),
            Member("team", Snapshot(Window(82, FiveHours, Now + 2 * Hour), Window(44, Week, Now + 70 * Hour), null, Now - Hour)),
        ], Now);
        Assert.Equal(2, pool.Meters.Count);
        var five = pool.MeterFor(DashboardSections.FiveHour)!;
        Assert.Equal(41, five.RemainingPercent);
        Assert.Equal(2, five.Reporting);
        Assert.Equal([63, 18], five.Lines.Select(l => l.RemainingPercent));
        Assert.Equal("5-hour", five.Title);
        Assert.Equal(48, pool.MeterFor(DashboardSections.Weekly)!.RemainingPercent);
        Assert.Equal(Now, pool.FetchedAt);
        Assert.Empty(PooledUsage.Build(null, Now).Meters);
    }

    [Fact]
    public void SoonestResetWins()
    {
        var five = PooledUsage.Build(
        [
            Member("a", Snapshot(Window(10, FiveHours, Now + 4 * Hour), null, null, Now)),
            Member("b", Snapshot(Window(20, FiveHours, Now + 2 * Hour), null, null, Now)),
            Member("c", Snapshot(new UsageWindow(30, FiveHours), null, null, Now)),
        ], Now).MeterFor(DashboardSections.FiveHour)!;
        Assert.Equal(Now + 2 * Hour, five.ResetAt);
        Assert.Equal(80, five.RemainingPercent);
        Assert.Null(five.Lines[2].ResetAt);
        Assert.Equal(Now + 2 * Hour, five.Window().ResetAt);
        Assert.Equal(80, five.Window().RemainingPercent);
    }

    [Fact]
    public void LimitReachedNeedsEveryAccount()
    {
        var mixed = PooledUsage.Build(
        [
            Member("a", Snapshot(Window(100, FiveHours, Now + Hour), null, null, Now)),
            Member("b", Snapshot(Window(40, FiveHours, Now + Hour), null, null, Now)),
        ], Now).MeterFor(DashboardSections.FiveHour)!;
        Assert.False(mixed.LimitReached);
        Assert.Equal(30, mixed.RemainingPercent);
        Assert.Equal([true, false], mixed.Lines.Select(l => l.LimitReached));
        var all = PooledUsage.Build(
        [
            Member("a", Snapshot(Window(100, FiveHours, Now + Hour), null, null, Now)),
            Member("b", Snapshot(Window(100, FiveHours, Now + 2 * Hour), null, null, Now)),
        ], Now).MeterFor(DashboardSections.FiveHour)!;
        Assert.True(all.LimitReached);
        Assert.Equal(0, all.RemainingPercent);
    }

    [Fact]
    public void StaleAndMissingAccountsAreLeftOut()
    {
        var fresh = Member("fresh", Snapshot(Window(20, FiveHours, Now + Hour), null, null, Now - Hour));
        var stale = Member("stale", Snapshot(Window(90, FiveHours, Now + Hour), null, null, Now - PooledUsage.StaleAfter - TimeSpan.FromMilliseconds(1)));
        var missing = Member("missing", null);
        var edge = Member("edge", Snapshot(Window(40, FiveHours, Now + Hour), null, null, Now - PooledUsage.StaleAfter));
        var pool = PooledUsage.Build([fresh, stale, missing, edge], Now);
        var five = pool.MeterFor(DashboardSections.FiveHour)!;
        Assert.Equal(70, five.RemainingPercent);
        Assert.Equal(2, five.Reporting);
        Assert.Equal([true, false, false, true], five.Lines.Select(l => l.Updated));
        Assert.Equal(PooledUsage.NotUpdated, PooledUsage.LineValue(five.Lines[1], Now));
        var none = PooledUsage.Build([stale, missing], Now);
        Assert.Empty(none.Meters);
        Assert.Null(none.Snapshot());
        Assert.Equal(2, PooledUsage.Idle(none.Members).Count);
    }

    [Fact]
    public void DifferentCadencesStayApart()
    {
        var pool = PooledUsage.Build(
        [
            Member("weekly", Snapshot(null, Window(30, Week, Now + 50 * Hour), null, Now)),
            Member("monthly", Snapshot(null, null, Window(60, Month, Now + 300 * Hour), Now)),
        ], Now);
        Assert.Equal(2, pool.Meters.Count);
        var weekly = pool.MeterFor(DashboardSections.Weekly)!;
        var monthly = pool.MeterFor(DashboardSections.Monthly)!;
        Assert.Equal((70, 1, 1), (weekly.RemainingPercent, weekly.Reporting, weekly.Lines.Count));
        Assert.Equal((40, 1), (monthly.RemainingPercent, monthly.Reporting));
        var shortWindows = PooledUsage.Build(
        [
            Member("five", Snapshot(Window(10, FiveHours, Now + Hour), null, null, Now)),
            Member("day", Snapshot(Window(50, 86_400, Now + Hour), null, null, Now)),
        ], Now);
        Assert.Equal(["5-hour", "Daily"], shortWindows.Meters.Select(m => m.Title));
    }

    [Fact]
    public void PassedResetCountsAsFull()
    {
        var five = PooledUsage.Build(
        [
            Member("reset", Snapshot(Window(90, FiveHours, Now - Hour), null, null, Now - 2 * Hour)),
            Member("busy", Snapshot(Window(50, FiveHours, Now + Hour), null, null, Now)),
        ], Now).MeterFor(DashboardSections.FiveHour)!;
        Assert.Equal(100, five.Lines[0].RemainingPercent);
        Assert.Null(five.Lines[0].ResetAt);
        Assert.Equal(75, five.RemainingPercent);
        Assert.Equal(Now + Hour, five.ResetAt);
    }

    [Fact]
    public void AdditionalLimitsPoolByName()
    {
        var one = new UsageLimit("opus", "Opus", primary: Window(20, Week, Now + 30 * Hour));
        var two = new UsageLimit("opus", "Opus", primary: Window(60, Week, Now + 20 * Hour));
        var pool = PooledUsage.Build(
        [
            Member("a", Snapshot(null, null, null, Now, [one])),
            Member("b", Snapshot(null, null, null, Now, [two])),
        ], Now);
        var limit = Assert.Single(pool.Meters);
        Assert.Equal(DashboardSections.LimitKey(one), limit.SectionKey);
        Assert.Equal(("Opus · Weekly", 60, Now + 20 * Hour), (limit.Title, limit.RemainingPercent, limit.ResetAt));
    }

    [Fact]
    public void PooledSnapshotCarriesThePooledWindows()
    {
        var pooled = PooledUsage.Build(
        [
            Member("a", Snapshot(Window(20, FiveHours, Now + Hour), Window(40, Week, Now + 90 * Hour), null, Now)),
            Member("b", Snapshot(Window(60, FiveHours, Now + 3 * Hour), Window(80, Week, Now + 30 * Hour), null, Now - Hour)),
        ], Now).Snapshot()!;
        Assert.Equal((60, 40), (pooled.FiveHour!.RemainingPercent, pooled.Weekly!.RemainingPercent));
        Assert.Equal((Now + Hour, Now + 30 * Hour), (pooled.FiveHour.ResetAt, pooled.Weekly.ResetAt));
        Assert.Null(pooled.Monthly);
        Assert.False(pooled.LimitReached);
        Assert.Equal(Now, pooled.FetchedAt);
    }

    [Fact]
    public void AccountChoiceResolution()
    {
        string[] two = ["codex|id:a", "codex|id:b"], one = ["codex|id:a"];
        Assert.Equal(PooledUsage.ActiveChoice, PooledUsage.Resolve("", two, false));
        Assert.Equal(PooledUsage.AllChoice, PooledUsage.Resolve("", two, true));
        Assert.Equal(PooledUsage.AllChoice, PooledUsage.Resolve(PooledUsage.AllChoice, two, false));
        Assert.Equal("codex|id:b", PooledUsage.Resolve("codex|id:b", two, true));
        Assert.Equal(PooledUsage.ActiveChoice, PooledUsage.Resolve("codex|id:gone", two, false));
        Assert.Equal(PooledUsage.AllChoice, PooledUsage.Resolve("codex|id:gone", two, true));
        Assert.Equal(PooledUsage.ActiveChoice, PooledUsage.Resolve(PooledUsage.AllChoice, one, true));
        Assert.Equal(PooledUsage.ActiveChoice, PooledUsage.Resolve(null, [], true));
        Assert.True(PooledUsage.OffersChoice(two));
        Assert.False(PooledUsage.OffersChoice(one));
        Assert.False(PooledUsage.OffersChoice(null));
    }

    [Fact]
    public void AccountLinesSayWhatIsLeftAndWhenItResets()
    {
        var pool = PooledUsage.Build(
        [
            Member("a", Snapshot(Window(37, FiveHours, Now + TimeSpan.FromMinutes(239.5)), null, null, Now)),
            Member("b", Snapshot(Window(100, FiveHours, Now + Hour), null, null, Now)),
            Member("c", Snapshot(new UsageWindow(10, FiveHours), null, null, Now)),
            Member("d", Snapshot(Window(10, FiveHours, Now + Hour), null, null, Now), needsSignIn: true),
        ], Now);
        var lines = pool.MeterFor(DashboardSections.FiveHour)!.Lines;
        Assert.Equal("63% left · Resets in 3h 59m", PooledUsage.LineValue(lines[0], Now));
        Assert.Equal("Limit reached · Resets in 1h 0m", PooledUsage.LineValue(lines[1], Now));
        Assert.Equal("90% left", PooledUsage.LineValue(lines[2], Now));
        Assert.Equal(PooledUsage.SignInAgain, PooledUsage.LineValue(lines[3], Now));
        Assert.Equal("a@example.com · Grok Build", new PooledUsage.Member("a", "a@example.com", "Grok Build", null, false).Title);
    }
}
