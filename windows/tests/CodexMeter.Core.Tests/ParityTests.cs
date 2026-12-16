using CodexMeter.Core.Models;
using CodexMeter.Core.Parsing;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

public class PlanPricingTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.Parse("2026-11-14T12:00:00Z");

    private static UsageSnapshot Snapshot(string plan, UsageWindow? fiveHour = null, UsageWindow? weekly = null, UsageWindow? monthly = null) =>
        new(plan, true, false, fiveHour, weekly, monthly, null, null, null, null, Now);

    [Fact]
    public void ClaudeProIsPricedAsClaudeProNotChatGptPro()
    {
        var snapshot = Snapshot("Pro", new UsageWindow(20, 18000), new UsageWindow(40, 604800));
        var pricing = PlanPricing.ForProvider("claude_code", snapshot)!;
        Assert.Equal("Claude Pro · $20/month", pricing.Title);
        Assert.Contains(pricing.SummaryRows(snapshot), row => row.Label.StartsWith("All on ", StringComparison.Ordinal));
        Assert.Equal("Pro 200", PlanPricing.ForProvider("codex", snapshot)!.PlanLabel);
        Assert.Null(PlanPricing.ForClaudePlan("Team"));
    }

    [Fact]
    public void OtherProvidersGetNoCard()
    {
        Assert.Null(PlanPricing.ForProvider("copilot", Snapshot("Pro")));
        Assert.Null(PlanPricing.ForProvider("cursor", Snapshot("Pro")));
        Assert.Null(PlanPricing.ForProvider("codex", Snapshot("free")));
    }

    [Fact]
    public void GrokBuildUsesItsOwnIncludedUsage()
    {
        var json = """{"billingCycleStart":"1762000000000","billingCycleEnd":"1762604800000","planUsage":{"limit":2000,"includedSpend":500}}""";
        var snapshot = GrokBuildUsageParser.Parse(json, "Pro", Now);
        Assert.Equal(20, snapshot.IncludedValueUsd);
        var pricing = PlanPricing.ForProvider("cursor", snapshot)!;
        Assert.True(pricing.Reported);
        Assert.Equal(80, pricing.MonthlyValueUsd);
        Assert.Equal(("Included usage", "$20/week"), pricing.SummaryRows(snapshot)[0]);
    }

    [Fact]
    public void RowsOnlyForTheWindowsThePlanHas()
    {
        var weeklyOnly = Snapshot("plus", weekly: new UsageWindow(25, 604800));
        var rows = PlanPricing.ForProvider("codex", weeklyOnly)!.SummaryRows(weeklyOnly).Select(r => r.Label).ToList();
        Assert.DoesNotContain("5-hour allowance", rows);
        Assert.Contains("Value used this week", rows);
        Assert.Equal("$3,500", PlanPricing.FormatUsd(3500));
        Assert.Equal("$4.20", PlanPricing.FormatUsd(4.2));
    }
}

public class UnknownPlanValueTests
{
    [Fact]
    public void PlansWithNoPublishedFigureKeepTheCardButShowUnknown()
    {
        var snapshot = new UsageSnapshot("prolite", true, false, null, new UsageWindow(30, 604800), null, null, null, null, null,
            DateTimeOffset.Parse("2026-11-14T12:00:00Z"));
        var pricing = PlanPricing.ForProvider("codex", snapshot)!;
        Assert.Equal("Pro 100 · $100/month", pricing.Title);
        Assert.False(pricing.HasValue);
        Assert.Equal([("Est. included usage", "Unknown")], pricing.SummaryRows(snapshot));
        Assert.False(PlanPricing.ForCodexPlan("pro500")!.HasValue);
    }
}

public class UsageBackTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.Parse("2026-11-14T12:00:00Z");
    private static readonly UsageProvider Claude = UsageProvider.ClaudeCode;

    private static UsageSnapshot At(DateTimeOffset at, int fiveHourUsed, DateTimeOffset? resetAt) =>
        new("pro", true, fiveHourUsed >= 100, new UsageWindow(fiveHourUsed, 18000, 0, resetAt), null, null, null, null, null, null, at);

    [Fact]
    public void AnnouncesOnceWhenAUsedUpLimitComesBack()
    {
        var reset = Now.AddHours(2);
        var (armed, alerts) = UsageRefill.Observe(Claude, At(Now, 100, reset), new Dictionary<string, long>(), Now);
        Assert.Empty(alerts);
        Assert.Equal(reset.ToUnixTimeSeconds(), armed["claude_code:five_hour"]);
        (armed, alerts) = UsageRefill.Observe(Claude, At(Now.AddMinutes(15), 100, reset), armed, Now.AddMinutes(15));
        Assert.Empty(alerts);

        (armed, alerts) = UsageRefill.Observe(Claude, At(Now.AddHours(2.1), 3, Now.AddHours(7)), armed, Now.AddHours(2.1));
        var alert = Assert.Single(alerts);
        Assert.Equal("Claude usage is back", alert.Title);
        Assert.Equal("Your 5-hour limit refilled to 97% left. You can use Claude again.", alert.Body);
        Assert.Empty(armed);
        (_, alerts) = UsageRefill.Observe(Claude, At(Now.AddHours(2.2), 5, Now.AddHours(7)), armed, Now.AddHours(2.2));
        Assert.Empty(alerts);
    }

    [Fact]
    public void AnnouncesWhenTheResetTimePassesWithoutARefresh()
    {
        var (armed, _) = UsageRefill.Observe(Claude, At(Now, 100, Now.AddHours(1)), new Dictionary<string, long>(), Now);
        var (still, none) = UsageRefill.Due(armed, UsageProvider.Find, Now.AddMinutes(30));
        Assert.Empty(none);
        var (cleared, alerts) = UsageRefill.Due(still, UsageProvider.Find, Now.AddHours(1).AddSeconds(1));
        Assert.Equal("Your 5-hour limit has reset. You can use Claude again.", Assert.Single(alerts).Body);
        Assert.Empty(cleared);
    }

    [Fact]
    public void ResetAlertDefersToUsageIsBackAndSurpriseRefillsAreFlagged()
    {
        var before = At(Now, 100, Now.AddMinutes(5));
        var after = At(Now.AddMinutes(10), 0, Now.AddHours(5));
        Assert.Empty(UsageAlerts.Evaluate(Claude, before, after, 15, true, true, true, usageBackOn: true));
        Assert.Single(UsageAlerts.Evaluate(Claude, before, after, 15, true, true, true, usageBackOn: false));

        var early = UsageAlerts.Evaluate(Claude, At(Now, 80, Now.AddHours(3)), At(Now.AddMinutes(10), 10, Now.AddHours(3)), 15, true, true, true);
        var refill = Assert.Single(early);
        Assert.Equal(UsageAlertKind.Refill, refill.Kind);
        Assert.Equal("Claude refilled early", refill.Title);
    }
}

public class PriorityAndModelsTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.Parse("2026-11-14T12:00:00Z");

    [Fact]
    public void ListsWhatNeedsAttention()
    {
        var codex = new UsageSnapshot("plus", true, false,
            new UsageWindow(90, 18000, 0, Now.AddHours(1)),
            new UsageWindow(100, 604800, 0, Now.AddDays(2)),
            null, null, null, null, null, Now);
        var cursor = new UsageSnapshot("Pro", true, false, null, null,
            new UsageWindow(40, 2592000, 0, Now.AddDays(2)), null, null, null, null, Now);
        var credits = new ResetCreditsSnapshot(1, [new RateLimitResetCredit("c1", "full", "available", Now.AddDays(-20), Now.AddDays(1))], Now);
        var report = PriorityReport.Build([(UsageProvider.Codex, codex, credits), (UsageProvider.GrokBuild, cursor, null)], [], Now);
        Assert.Equal("ChatGPT 5-hour", Assert.Single(report.Watch).Title);
        Assert.Equal("ChatGPT weekly", Assert.Single(report.UsedUp).Title);
        Assert.Equal(["Grok Build monthly renews", "ChatGPT reset credit expires"], report.ComingUp.Select(i => i.Title).OrderBy(t => t.StartsWith("ChatGPT")));
        Assert.Equal("1 limit needs watching.", report.Headline);
        Assert.True(PriorityReport.Build([], [], Now).IsEmpty);
    }

    private static (UsageProvider, UsageSnapshot?)[] Metered()
    {
        var codex = new UsageSnapshot("plus", true, false,
            new UsageWindow(37, 18000, 0, Now.AddHours(4)),
            new UsageWindow(61, 604800, 0, Now.AddDays(6)),
            null, null,
            [new UsageLimit("Spark", "Spark", primary: new UsageWindow(10, 18000, 0, Now.AddHours(1)),
                secondary: new UsageWindow(20, 604800, 0, Now.AddDays(1)))],
            null, null, Now);
        var claude = new UsageSnapshot("Max", true, false,
            new UsageWindow(71, 18000, 0, Now.AddHours(1)),
            new UsageWindow(34, 604800, 0, Now.AddDays(5)),
            null, null, null, null, null, Now);
        return [(UsageProvider.Codex, codex), (UsageProvider.ClaudeCode, claude), (UsageProvider.GrokBuild, null)];
    }

    [Fact]
    public void MeterIdsSplitOnTheFirstColonAndStorageDropsJunk()
    {
        var id = PriorityMeters.Id(UsageProvider.ClaudeCode, "limit:opus");
        Assert.Equal("claude_code:limit:opus", id);
        Assert.Equal("claude_code", PriorityMeters.ProviderId(id));
        Assert.Equal("limit:opus", PriorityMeters.MeterKey(id));
        Assert.Equal(["claude_code:weekly", "codex:five_hour"], PriorityMeters.Sanitized(
            ["claude_code:weekly", " codex:five_hour", "claude_code:weekly", "junk", "", "codex:x", "codex:usage_history", ":weekly", "codex:limit:"]));
        Assert.Empty(PriorityMeters.Sanitized(null));
        Assert.Empty(new AppSettings().PriorityMeters);
    }

    [Fact]
    public void PinnedMetersShowInSavedOrderAndNothingIsPinnedByDefault()
    {
        var plain = PriorityReport.Build([], [], Now).WithMeters(Metered(), [], Now);
        Assert.Empty(plain.Meters);
        var report = PriorityReport.Build([], [], Now).WithMeters(Metered(), ["claude_code:weekly", "codex:five_hour"], Now);
        Assert.Equal(["Claude · Weekly", "ChatGPT · 5-hour"], report.Meters.Select(i => i.Title));
        Assert.Equal([66, 63], report.Meters.Select(i => i.RemainingPercent ?? -1));
        Assert.StartsWith("66% left · ", report.Meters[0].Detail);
        Assert.Equal(UsageProvider.ClaudeCode, report.Meters[0].Provider);
        Assert.Equal("claude_code:weekly", report.Meters[0].MeterId);
        Assert.True(report.IsEmpty, "a pinned meter is not something that needs attention");
        Assert.Equal(plain.Headline, report.Headline);
    }

    [Fact]
    public void SignedOutOrUnreportedMetersAreSkippedAndModelLimitsShowBothWindows()
    {
        var report = PriorityReport.Build([], [], Now)
            .WithMeters(Metered(), ["cursor:weekly", "kimi:weekly", "codex:monthly", "codex:limit:spark"], Now);
        Assert.Equal(["ChatGPT · Spark · 5-hour", "ChatGPT · Spark · Weekly"], report.Meters.Select(i => i.Title));
        Assert.Equal([90, 80], report.Meters.Select(i => i.RemainingPercent ?? -1));
    }

    [Fact]
    public void PinnedMetersGroupIntoOneRunPerProviderAndDrawTheProviderPagesCards()
    {
        var metered = Metered();
        var report = PriorityReport.Build([], [], Now).WithMeters(metered,
            ["codex:weekly", "codex:limit:spark", "claude_code:weekly", "cursor:weekly", "codex:five_hour"], Now);
        var runs = PriorityMeters.Runs(report.Meters);
        Assert.Equal([UsageProvider.Codex, UsageProvider.ClaudeCode, UsageProvider.Codex], runs.Select(r => r.Provider));
        Assert.Equal<IEnumerable<string>>([["codex:weekly", "codex:limit:spark"], ["claude_code:weekly"], ["codex:five_hour"]],
            runs.Select(r => r.MeterIds));
        Assert.Empty(PriorityMeters.Runs(report.Watch));

        var codex = metered[0].Item2!;
        var weekly = Assert.Single(MeterCards.For(codex, "weekly"));
        Assert.Equal(("Weekly", codex.Weekly, "Meter_weekly", false), (weekly.Title, weekly.Window, weekly.Id, weekly.LimitReached));
        Assert.Equal("5-hour", Assert.Single(MeterCards.For(codex, "five_hour")).Title);
        var spark = MeterCards.For(codex, "limit:spark");
        Assert.Equal(["Spark · 5-hour", "Spark · Weekly"], spark.Select(c => c.Title));
        Assert.Equal(["Meter_Spark_primary", "Meter_Spark_secondary"], spark.Select(c => c.Id));
        Assert.Empty(MeterCards.For(codex, "monthly"));
        Assert.Empty(MeterCards.For(codex, "usage_history"));

        var history = new ProviderHistory();
        Assert.Same(history.Weekly, MeterCards.History(history, "weekly"));
        Assert.Same(history.FiveHour, MeterCards.History(history, "five_hour"));
        Assert.Null(MeterCards.History(history, "limit:spark"));
    }

    [Fact]
    public void MeterPickerOffersWhatSignedInProvidersReportPinnedFirst()
    {
        var metered = Metered();
        Assert.Equal(["five_hour", "weekly", "limit:spark"], PriorityMeters.Keys(metered[0].Item2));
        Assert.Empty(PriorityMeters.Keys(null));
        var choices = PriorityMeters.Choices(metered, ["claude_code:weekly", "kimi:weekly"]);
        Assert.Equal(["claude_code:weekly", "codex:five_hour", "codex:weekly", "codex:limit:spark", "claude_code:five_hour"],
            choices.Select(c => c.Id));
        Assert.Equal([true, false, false, false, false], choices.Select(c => c.Pinned));
        Assert.Equal("Claude · Weekly", choices[0].Title);
        Assert.Equal("66% left", choices[0].Summary);
        Assert.Equal("ChatGPT · Spark", choices[3].Title);
    }

    [Fact]
    public void PinningAndReorderingKeepMetersThatAreNotShown()
    {
        var ids = PriorityMeters.SetPinned([], "codex:weekly", true);
        ids = PriorityMeters.SetPinned(ids, "claude_code:weekly", true);
        ids = PriorityMeters.SetPinned(ids, "codex:weekly", true);
        Assert.Equal(["codex:weekly", "claude_code:weekly"], ids);
        Assert.Equal(["claude_code:weekly"], PriorityMeters.SetPinned(ids, "codex:weekly", false));
        Assert.Equal(ids, PriorityMeters.SetPinned(ids, "nonsense", true));

        List<string> saved = ["codex:weekly", "kimi:weekly", "claude_code:weekly", "codex:five_hour"];
        Assert.Equal(["codex:five_hour", "kimi:weekly", "claude_code:weekly", "codex:weekly"],
            PriorityMeters.Reorder(saved, ["codex:five_hour", "zai:weekly", "claude_code:weekly", "codex:weekly"]));
        Assert.Equal(saved, PriorityMeters.Reorder(saved, null));
        List<string> shown = ["codex:weekly", "claude_code:weekly", "codex:five_hour"];
        Assert.Equal(["claude_code:weekly", "kimi:weekly", "codex:weekly", "codex:five_hour"],
            PriorityMeters.Move(saved, shown, "codex:weekly", 1));
        Assert.Equal(saved, PriorityMeters.Move(saved, shown, "codex:weekly", -1));
    }

    private static (string, string, DateTimeOffset?)[] Catalog(params (string Id, DateTimeOffset? Created)[] extra) =>
        Enumerable.Range(0, 60).Select(i => ($"filler/model-{i}", $"Model {i}", (DateTimeOffset?)Now.AddYears(-1)))
            .Concat(extra.Select(e => (e.Id, e.Id, e.Created))).ToArray();

    [Fact]
    public void NewModelsNeedABaselineTwoSightingsAndAMatchingProvider()
    {
        var state = new ModelDiscoveryState();
        (state, var confirmed) = ModelDiscovery.Observe(state, Catalog(("anthropic/old", Now.AddYears(-1))), Now);
        Assert.Empty(confirmed);
        var catalog = Catalog(("anthropic/claude-fable-6", Now.AddDays(-1)), ("openai/gpt-6", Now.AddDays(-1)),
            ("anthropic/claude-fable-6:free", Now.AddDays(-1)), ("anthropic/claude-relisted", Now.AddYears(-2)));
        (state, confirmed) = ModelDiscovery.Observe(state, catalog, Now.AddHours(12));
        Assert.Empty(confirmed);
        (state, confirmed) = ModelDiscovery.Observe(state, catalog, Now.AddHours(24));
        Assert.Equal(["anthropic/claude-fable-6", "openai/gpt-6"], confirmed.Select(m => m.Id).Order());
        Assert.Same(state, ModelDiscovery.Observe(state, [("x/y", "y", Now)], Now.AddHours(36)).State);

        var items = ModelDiscovery.Items(state, [UsageProvider.ClaudeCode, UsageProvider.GrokBuild], Now.AddHours(25));
        var item = Assert.Single(items);
        Assert.Equal("Anthropic model, for your Claude", item.Detail);
        Assert.StartsWith("Shown for Claude. Tools that offer many makers' models, like Grok Build or Copilot, add none.", ModelDiscovery.Note(items));
        Assert.Empty(ModelDiscovery.Items(state, [UsageProvider.GrokBuild, UsageProvider.Copilot], Now.AddHours(25)));
    }
}
