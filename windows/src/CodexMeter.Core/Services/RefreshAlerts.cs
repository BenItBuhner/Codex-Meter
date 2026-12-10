using CodexMeter.Core.Formatting;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

public static class RefreshAlerts
{
    public static List<UsageAlert> AfterRefresh(SettingsStore store, UsageProvider provider, UsageSnapshot? previous,
        UsageSnapshot snapshot, DateTimeOffset now)
    {
        var s = store.Current;
        var alerts = UsageAlerts.Evaluate(provider, previous, snapshot, s.LowThreshold, s.NotifyResets, s.NotifyLow,
            s.NotifySurpriseRefills, s.NotifyUsageBack, s.LowAlertMetric).ToList();
        var (armed, back) = UsageRefill.Observe(provider, snapshot, s.UsedUpLimits, now);
        Save(store, armed);
        if (s.NotifyUsageBack) alerts.AddRange(back);
        return alerts;
    }

    public static List<UsageAlert> Tick(SettingsStore store, DateTimeOffset now, IReadOnlyCollection<UsageProvider>? enabled = null)
    {
        var s = store.Current;
        if (s.UsedUpLimits.Count == 0) return [];
        var limits = enabled is null
            ? s.UsedUpLimits
            : s.UsedUpLimits.Where(p => enabled.Any(e => p.Key.StartsWith(e.Id + ":", StringComparison.Ordinal)))
                .ToDictionary(p => p.Key, p => p.Value);
        var (armed, back) = UsageRefill.Due(limits, UsageProvider.Find, now);
        Save(store, armed);
        return s.NotifyUsageBack ? back : [];
    }

    public static void Forget(SettingsStore store, UsageProvider provider)
    {
        var armed = store.Current.UsedUpLimits.Where(p => !p.Key.StartsWith(provider.Id + ":", StringComparison.Ordinal))
            .ToDictionary(p => p.Key, p => p.Value);
        Save(store, armed);
    }

    private static void Save(SettingsStore store, Dictionary<string, long> armed)
    {
        var current = store.Current.UsedUpLimits;
        if (armed.Count == current.Count && armed.All(p => current.TryGetValue(p.Key, out var v) && v == p.Value)) return;
        store.Update(x => x with { UsedUpLimits = armed });
    }

    public static List<UsageAlert> NewResets(SettingsStore store, UsageProvider provider, ResetCreditsSnapshot? before,
        ResetCreditsSnapshot? after)
    {
        if (!store.Current.NotifyNewResets || before is null || after is null || after.AvailableCount <= before.AvailableCount) return [];
        var gained = after.AvailableCount - before.AvailableCount;
        var what = provider == UsageProvider.ClaudeCode ? (gained == 1 ? "saved reset" : "saved resets") : (gained == 1 ? "reset credit" : "reset credits");
        return [new UsageAlert(UsageAlertKind.Reset, $"New {provider.DisplayName} {what}",
            $"You have {after.AvailableCount} available now. Use one from {provider.DisplayName}'s page or let auto-use spend it.",
            $"newresets:{provider.Id}:{after.AvailableCount}:{after.FetchedAt.ToUnixTimeSeconds() / 3600}")];
    }

    public static readonly TimeSpan ExpiryReminder = TimeSpan.FromHours(24);

    public static List<UsageAlert> ExpiringResets(SettingsStore store, IEnumerable<(UsageProvider Provider, ResetCreditsSnapshot? Credits)> providers,
        DateTimeOffset now)
    {
        if (!store.Current.NotifyExpiringResets) return [];
        var alerts = new List<UsageAlert>();
        foreach (var (provider, credits) in providers)
        {
            foreach (var credit in (credits?.Credits ?? []).Where(c => c.IsAvailable && c.ExpiresAt is { } e && e > now && e - now <= ExpiryReminder))
            {
                var title = credit.Title.Length > 0 ? credit.Title : "Reset credit";
                alerts.Add(new UsageAlert(UsageAlertKind.Reset, $"{provider.DisplayName} {title.ToLowerInvariant()} expires soon",
                    $"It expires {UsageFormat.Relative(credit.ExpiresAt!.Value, now)}. Use it before then or it's lost.",
                    $"expiring:{provider.Id}:{ClaudeSavedResets.GrantIdOf(credit.Id)}:{credit.ExpiresAt!.Value.ToUnixTimeSeconds()}"));
            }
        }
        return alerts.DistinctBy(a => a.Key).ToList();
    }

    public static List<UsageAlert> NewModels(IEnumerable<SeenModel> confirmed, IReadOnlyList<UsageProvider> signedIn)
    {
        var alerts = new List<UsageAlert>();
        foreach (var model in confirmed)
        {
            if (ModelDiscovery.MatchedBy(model.Id, signedIn) is not { } provider) continue;
            alerts.Add(new UsageAlert(UsageAlertKind.NewModel, "New on OpenRouter: " + model.Name,
                ModelDiscovery.Reason(provider) + ". Newly listed, not necessarily newly released.", "model:" + model.Id));
        }
        return alerts;
    }
}
