using CodexMeter.Core.Formatting;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

public enum UsageAlertKind { Reset, Low, Exhausted, Back, Refill, Update, NewModel }

public sealed record UsageAlert(UsageAlertKind Kind, string Title, string Body, string Key);

public static class UsageAlerts
{
    private static readonly HashSet<string> Announced = new();

    public static void ResetAnnounced()
    {
        lock (Announced) Announced.Clear();
    }

    public static IReadOnlyList<UsageAlert> Evaluate(UsageProvider provider, UsageSnapshot? previous, UsageSnapshot current,
        int lowThreshold, bool notifyResets, bool notifyLow, bool notifySurpriseRefills = false, bool usageBackOn = false,
        LowUsageAutoUseMetric lowFor = LowUsageAutoUseMetric.Both, HashSet<string>? announced = null)
    {
        var told = announced ?? Announced;
        var alerts = new List<UsageAlert>();
        if (previous is null) return alerts;
        foreach (var (name, before, after) in Pairs(previous, current))
        {
            if (after is null || before is null) continue;
            var key = $"{provider.Id}:{name}";
            if (notifySurpriseRefills && after.UsedPercent + 25 <= before.UsedPercent && before.RemainingPercent > 0
                && before.EffectiveResetDate(previous.FetchedAt) is { } due && due > current.FetchedAt.AddMinutes(30)
                && RefillGuard.Noise(previous, current, before, after).Length == 0)
            {
                DiagnosticLog.Decision("surprise_refill_alerted", ("provider", provider.Id), ("labels", name),
                    ("before", RefillGuard.Describe(previous)), ("after", RefillGuard.Describe(current)));
                alerts.Add(new UsageAlert(UsageAlertKind.Refill, $"{provider.DisplayName} refilled early",
                    $"Your {name.ToLowerInvariant()} limit went from {before.RemainingPercent}% to {after.RemainingPercent}% left before its reset.",
                    key + ":refill"));
                continue;
            }
            if (usageBackOn && before.RemainingPercent == 0 && after.RemainingPercent > 0) continue;
            if (notifyResets && after.UsedPercent + 10 < before.UsedPercent && before.UsedPercent >= 50
                && (before.EffectiveResetDate(previous.FetchedAt) is not { } resetAt || resetAt <= current.FetchedAt.AddMinutes(15)))
            {
                alerts.Add(new UsageAlert(UsageAlertKind.Reset, $"{provider.DisplayName} {name.ToLowerInvariant()} limit reset",
                    $"You have {after.RemainingPercent}% of your {name.ToLowerInvariant()} allowance again.", key + ":reset"));
                continue;
            }
            if (!notifyLow || (lowFor == LowUsageAutoUseMetric.FiveHour && name != "5-hour")
                || (lowFor == LowUsageAutoUseMetric.Weekly && name == "5-hour")) continue;
            if (after.RemainingPercent > lowThreshold && after.RemainingPercent > 0)
            {
                lock (told) { told.Remove(key + ":low"); told.Remove(key + ":exhausted"); }
                continue;
            }
            if (before.RemainingPercent > lowThreshold && before.RemainingPercent > 0) continue;
            if (RefillGuard.RouteChanged(previous, current)) continue;
            var kind = after.RemainingPercent == 0 ? ":exhausted" : ":low";
            bool fresh;
            lock (told) fresh = !told.Contains(key + ":exhausted") && told.Add(key + kind);
            if (!fresh) continue;
            if (after.RemainingPercent == 0)
            {
                var reset = after.EffectiveResetDate(current.FetchedAt) is { } r
                    ? " " + UsageFormat.ResetText(r, ResetDisplayMode.Relative, current.FetchedAt) + "."
                    : "";
                alerts.Add(new UsageAlert(UsageAlertKind.Exhausted, $"{provider.DisplayName} {name.ToLowerInvariant()} limit reached",
                    $"You've used all of this window.{reset}", key + ":exhausted"));
            }
            else
            {
                alerts.Add(new UsageAlert(UsageAlertKind.Low, $"{provider.DisplayName} is running low",
                    $"{after.RemainingPercent}% of your {name.ToLowerInvariant()} allowance is left.", key + ":low"));
            }
        }
        return alerts;
    }

    private static IEnumerable<(string Name, UsageWindow? Before, UsageWindow? After)> Pairs(UsageSnapshot previous, UsageSnapshot current)
    {
        yield return ("5-hour", previous.FiveHour, current.FiveHour);
        yield return ("Weekly", previous.Weekly, current.Weekly);
        yield return ("Monthly", previous.Monthly, current.Monthly);
    }
}
