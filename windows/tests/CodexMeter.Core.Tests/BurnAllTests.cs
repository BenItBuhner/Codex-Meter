using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

public class BurnAllTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.Parse("2026-12-19T12:00:00Z");

    private static UsageWindow Weekly(int used, TimeSpan resetIn) => new(used, 604_800, 0, Now + resetIn);

    [Fact]
    public void SurplusNeedsALongWindowNearItsResetWithMuchLeft()
    {
        // half used after six days, one day left: ~8% a day, so ~41% would go unused (same as Android and Apple)
        Assert.Equal(41, BurnAll.Surplus(Weekly(50, TimeSpan.FromDays(1)), Now, Now));
        Assert.Null(BurnAll.Surplus(Weekly(50, TimeSpan.FromDays(3)), Now, Now));
        Assert.Null(BurnAll.Surplus(Weekly(80, TimeSpan.FromDays(1)), Now, Now));
        Assert.Null(BurnAll.Surplus(new UsageWindow(0, 18_000, 0, Now.AddMinutes(10)), Now, Now));
        Assert.Null(BurnAll.Surplus(Weekly(10, TimeSpan.FromMinutes(-1)), Now, Now));
        Assert.Equal("Surplus to burn · ~41% unused", BurnAll.Line(41));
    }

    [Fact]
    public void LimitsInSurplusGoToBurnAllMostUnusedFirstAndNeverToWatch()
    {
        var claude = new UsageSnapshot("Pro", true, false, null, Weekly(38, TimeSpan.FromHours(20)), null, null, null, null, null, Now);
        var codex = new UsageSnapshot("plus", true, false, null, Weekly(60, TimeSpan.FromHours(20)), null, null, null, null, null, Now);
        var report = PriorityReport.Build([(UsageProvider.Codex, codex, null), (UsageProvider.ClaudeCode, claude, null)], [], Now);
        Assert.Equal([UsageProvider.ClaudeCode, UsageProvider.Codex], report.Burn.Select(i => i.Provider));
        Assert.Equal(56, report.Burn[0].Surplus);
        Assert.StartsWith("62% left · Surplus to burn · ~56% unused · resets ", report.Burn[0].Detail);
        Assert.Empty(report.Watch);
        Assert.False(report.IsEmpty);
    }

    [Fact]
    public void PinnedMetersCarryTheirSurplusAndTheShelfIsTheDefault()
    {
        var claude = new UsageSnapshot("Pro", true, false, null, Weekly(38, TimeSpan.FromHours(20)), null, null, null, null, null, Now);
        var items = PriorityMeters.Items([(UsageProvider.ClaudeCode, claude)], ["claude_code:weekly"], Now);
        Assert.Equal(56, Assert.Single(items).Surplus);
        Assert.True(new AppSettings().PriorityPinnedCarousel);
        Assert.Equal("Pinned", PriorityMeters.Title);
    }
}
