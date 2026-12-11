using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

public class RefillGuardTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.Parse("2026-11-24T12:00:00Z");

    private static UsageWindow FiveHour(int used, DateTimeOffset resetAt) => new(used, 18000, 0, resetAt);

    private static UsageSnapshot Snapshot(UsageWindow? fiveHour, DateTimeOffset at, IReadOnlyList<UsageLimit>? extra = null) =>
        new("", true, false, fiveHour, null, null, null, extra, null, null, at);

    [Fact]
    public void ResetAMinuteOrTwoEarlyIsTheScheduledReset()
    {
        var before = Snapshot(FiveHour(70, Now.AddMinutes(2)), Now.AddMinutes(-10));
        var after = Snapshot(FiveHour(0, Now.AddHours(5)), Now);
        Assert.False(RefillGuard.Suspect(before, after));
        Assert.False(RefillGuard.Check(before, after, null, Now).Hold);
        Assert.True(RefillGuard.Suspect(Snapshot(FiveHour(70, Now.AddMinutes(6)), Now.AddMinutes(-10)), after));
    }

    [Fact]
    public void EarlyFullRefillIsHeldThenConfirmed()
    {
        var before = Snapshot(FiveHour(60, Now.AddHours(3)), Now.AddMinutes(-5));
        var full = Snapshot(FiveHour(0, Now.AddHours(5)), Now);
        var first = RefillGuard.Check(before, full, null, Now);
        Assert.True(first.Hold);
        Assert.Equal(Now, first.HeldSince);
        var soon = RefillGuard.Check(before, full, first.HeldSince, Now.AddSeconds(10));
        Assert.True(soon.Hold);
        Assert.Equal(Now, soon.HeldSince);
        var confirmed = RefillGuard.Check(before, full, first.HeldSince, Now + RefillGuard.ConfirmDelay);
        Assert.False(confirmed.Hold);
        Assert.Null(confirmed.HeldSince);
        var stale = RefillGuard.Check(before, full, first.HeldSince, Now + RefillGuard.HoldExpires + TimeSpan.FromMinutes(1));
        Assert.True(stale.Hold);
        Assert.Equal(Now + RefillGuard.HoldExpires + TimeSpan.FromMinutes(1), stale.HeldSince);
    }

    [Fact]
    public void WobbleOnAnUntouchedLimitIsNotARefill()
    {
        var before = Snapshot(FiveHour(2, Now.AddHours(3)), Now.AddMinutes(-5));
        var after = Snapshot(FiveHour(0, Now.AddHours(5)), Now);
        Assert.False(RefillGuard.Suspect(before, after));
        Assert.True(RefillGuard.Suspect(Snapshot(FiveHour(3, Now.AddHours(3)), Now.AddMinutes(-5)), after));
    }

    [Fact]
    public void FlukeThatRevertsIsSavedWithNoAlert()
    {
        var before = Snapshot(FiveHour(60, Now.AddHours(3)), Now.AddMinutes(-5));
        var real = Snapshot(FiveHour(61, Now.AddHours(3)), Now.AddSeconds(45));
        var verdict = RefillGuard.Check(before, real, Now, Now.AddSeconds(45));
        Assert.False(verdict.Hold);
        Assert.Null(verdict.HeldSince);
        Assert.DoesNotContain(UsageAlerts.Evaluate(UsageProvider.Codex, before, real, 20, true, true, true, true),
            a => a.Kind == UsageAlertKind.Refill);
    }

    [Fact]
    public void UsedUpLimitBackEarlyAndModelLimitsAreHeld()
    {
        Assert.True(RefillGuard.Suspect(Snapshot(FiveHour(100, Now.AddHours(2)), Now.AddMinutes(-5)),
            Snapshot(FiveHour(30, Now.AddHours(2)), Now)));
        Assert.False(RefillGuard.Suspect(Snapshot(FiveHour(100, Now.AddMinutes(1)), Now.AddMinutes(-5)),
            Snapshot(FiveHour(30, Now.AddHours(5)), Now)));
        var model = (int used, DateTimeOffset reset) => new UsageLimit("m", "Fable only", primary: new UsageWindow(used, 604800, 0, reset));
        Assert.True(RefillGuard.Suspect(Snapshot(null, Now.AddHours(-1), [model(60, Now.AddDays(2))]),
            Snapshot(null, Now, [model(0, Now.AddDays(7))])));
        Assert.False(RefillGuard.Suspect(Snapshot(null, Now.AddHours(-1), [model(60, Now.AddMinutes(1))]),
            Snapshot(null, Now, [model(0, Now.AddDays(7))])));
    }

    [Fact]
    public void OrdinaryReadingsAreNeverHeld()
    {
        var before = Snapshot(FiveHour(60, Now.AddHours(3)), Now.AddMinutes(-5));
        Assert.False(RefillGuard.Check(before, Snapshot(FiveHour(65, Now.AddHours(3)), Now), null, Now).Hold);
        Assert.False(RefillGuard.Check(null, Snapshot(FiveHour(0, Now.AddHours(5)), Now), null, Now).Hold);
        Assert.False(RefillGuard.Check(Snapshot(FiveHour(60, Now.AddMinutes(-1)), Now.AddMinutes(-10)),
            Snapshot(FiveHour(0, Now.AddHours(5)), Now), null, Now).Hold);
    }

    private static UsageWindow Weekly(int used, DateTimeOffset resetAt) => new(used, 604800, 0, resetAt);

    private static UsageSnapshot Both(UsageWindow? fiveHour, UsageWindow? weekly, DateTimeOffset at) =>
        new("", true, false, fiveHour, weekly, null, null, null, null, null, at);

    [Fact]
    public void FiveHourCannotRefillWhileWeeklyIsUsedUp()
    {
        var week = Now.AddHours(34);
        var before = Both(FiveHour(100, Now.AddHours(3)), Weekly(100, week), Now.AddMinutes(-10));
        var after = Both(FiveHour(0, Now.AddHours(5)), Weekly(100, week), Now);
        Assert.Equal("longer_limit_used_up", RefillGuard.Noise(before, after, before.FiveHour, after.FiveHour));
        Assert.DoesNotContain(UsageAlerts.Evaluate(UsageProvider.ClaudeCode, before, after, 10, true, true, notifySurpriseRefills: true),
            a => a.Kind == UsageAlertKind.Refill);
        Assert.True(RefillGuard.BlockedByLonger(after, after.FiveHour));
        Assert.False(RefillGuard.BlockedByLonger(after, after.Weekly));
        var weeklyBack = Both(FiveHour(0, Now.AddHours(5)), Weekly(0, Now.AddDays(7)), Now);
        Assert.False(RefillGuard.BlockedByLonger(weeklyBack, weeklyBack.FiveHour));
        var key = UsageRefill.Key(UsageProvider.ClaudeCode, UsageHistoryKind.FiveHour);
        var (armed, alerts) = UsageRefill.Observe(UsageProvider.ClaudeCode, after,
            new Dictionary<string, long> { [key] = Now.AddHours(3).ToUnixTimeSeconds() }, Now);
        Assert.False(armed.ContainsKey(key));
        Assert.DoesNotContain(alerts, a => a.Kind == UsageAlertKind.Back && a.Key.StartsWith(key, StringComparison.Ordinal));
    }

    [Fact]
    public void RouteSwitchIsNeverARefill()
    {
        var fallback = Both(FiveHour(100, Now.AddHours(3)), null, Now.AddMinutes(-10));
        var summary = Both(FiveHour(0, Now.AddHours(5)), Weekly(100, Now.AddHours(34)), Now);
        Assert.True(RefillGuard.RouteChanged(fallback, summary));
        Assert.Equal("route_changed", RefillGuard.Noise(fallback, summary, fallback.FiveHour, summary.FiveHour));
        Assert.DoesNotContain(UsageAlerts.Evaluate(UsageProvider.ClaudeCode, fallback, summary, 10, true, true, notifySurpriseRefills: true),
            a => a.Kind == UsageAlertKind.Refill);
        Assert.True(RefillGuard.Suspect(fallback, summary));
    }

    [Fact]
    public void ReadableLineIsOneLinePerEvent()
    {
        var line = DiagnosticLog.ReadableLine("{\"time\":\"t\",\"seq\":1,\"level\":\"info\",\"category\":\"refill\",\"message\":\"refill_held provider=x\"}");
        Assert.Equal("t info refill refill_held provider=x", line);
    }
}
