using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

public static class UsageRefill
{
    public const long UnknownReset = -1;
    private const long ToleranceSeconds = 60;

    public static string Key(UsageProvider provider, UsageHistoryKind kind) => $"{provider.Id}:{KindId(kind)}";

    public static (Dictionary<string, long> Armed, List<UsageAlert> Alerts) Observe(UsageProvider provider, UsageSnapshot snapshot,
        IReadOnlyDictionary<string, long> armed, DateTimeOffset now)
    {
        var state = new Dictionary<string, long>(armed);
        var alerts = new List<UsageAlert>();
        foreach (var (kind, window) in Windows(snapshot))
        {
            var key = Key(provider, kind);
            if (window is null || window.WindowSeconds <= 0) continue;
            var remembered = state.GetValueOrDefault(key);
            if (RefillGuard.BlockedByLonger(snapshot, window))
            {
                if (remembered != 0)
                {
                    state.Remove(key);
                    DiagnosticLog.Decision("usage_back_ignored", ("provider", provider.Id), ("window", KindId(kind)),
                        ("reason", "longer_limit_used_up"), ("left", window.RemainingPercent));
                }
                continue;
            }
            if (window.RemainingPercent <= 0)
            {
                var resetAt = window.EffectiveResetDate(snapshot.FetchedAt);
                if (resetAt is { } at && at <= now) continue;
                var target = resetAt?.ToUnixTimeSeconds() ?? UnknownReset;
                if (target == remembered || (target > 0 && remembered > 0 && Math.Abs(target - remembered) < ToleranceSeconds)) continue;
                state[key] = target;
                DiagnosticLog.Decision("usage_back_armed", ("provider", provider.Id), ("window", KindId(kind)),
                    ("left", window.RemainingPercent), ("reset_at", target), ("weekly_left", snapshot.Weekly?.RemainingPercent ?? -1));
            }
            else if (remembered != 0)
            {
                state.Remove(key);
                DiagnosticLog.Decision("usage_back_posted", ("provider", provider.Id), ("window", KindId(kind)),
                    ("left", window.RemainingPercent), ("reset_at", remembered), ("weekly_left", snapshot.Weekly?.RemainingPercent ?? -1));
                alerts.Add(Back(provider.DisplayName, kind, window.RemainingPercent, key));
            }
        }
        return (state, alerts);
    }

    public static (Dictionary<string, long> Armed, List<UsageAlert> Alerts) Due(IReadOnlyDictionary<string, long> armed,
        Func<string, UsageProvider?> provider, DateTimeOffset now)
    {
        var state = new Dictionary<string, long>(armed);
        var alerts = new List<UsageAlert>();
        foreach (var (key, resetAt) in armed)
        {
            if (resetAt <= 0 || resetAt > now.ToUnixTimeSeconds()) continue;
            var parts = key.Split(':');
            if (parts.Length != 2 || provider(parts[0]) is not { } p || ParseKind(parts[1]) is not { } kind)
            {
                state.Remove(key);
                continue;
            }
            state.Remove(key);
            DiagnosticLog.Decision("usage_back_posted", ("provider", p.Id), ("window", parts[1]), ("reset_at", resetAt));
            alerts.Add(Back(p.DisplayName, kind, -1, key));
        }
        return (state, alerts);
    }

    public static UsageAlert Back(string provider, UsageHistoryKind kind, int left, string key)
    {
        var limit = $"Your {Label(kind).ToLowerInvariant()} limit";
        var body = left >= 0
            ? $"{limit} refilled to {left}% left. You can use {provider} again."
            : $"{limit} has reset. You can use {provider} again.";
        return new UsageAlert(UsageAlertKind.Back, $"{provider} usage is back", body, key + ":back");
    }

    private static IEnumerable<(UsageHistoryKind, UsageWindow?)> Windows(UsageSnapshot snapshot)
    {
        yield return (UsageHistoryKind.FiveHour, snapshot.FiveHour);
        yield return (UsageHistoryKind.Weekly, snapshot.Weekly);
        yield return (UsageHistoryKind.Monthly, snapshot.Monthly);
    }

    private static string Label(UsageHistoryKind kind) => kind switch
    {
        UsageHistoryKind.FiveHour => "5-hour",
        UsageHistoryKind.Weekly => "Weekly",
        _ => "Monthly",
    };

    private static string KindId(UsageHistoryKind kind) => kind switch
    {
        UsageHistoryKind.FiveHour => "five_hour",
        UsageHistoryKind.Weekly => "weekly",
        _ => "monthly",
    };

    private static UsageHistoryKind? ParseKind(string id) => id switch
    {
        "five_hour" => UsageHistoryKind.FiveHour,
        "weekly" => UsageHistoryKind.Weekly,
        "monthly" => UsageHistoryKind.Monthly,
        _ => null,
    };
}
