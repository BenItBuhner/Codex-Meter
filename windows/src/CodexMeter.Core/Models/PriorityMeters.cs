using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Models;

/// <summary>A meter the picker offers: its id, its name, and what it reads right now.</summary>
public sealed record PriorityMeterChoice(string Id, UsageProvider Provider, string Title, string Summary, bool Pinned);

/// <summary>
/// Pinned meters that sit together and belong to one provider: the page shows the provider's name
/// once above them, then that provider's own card for each meter.
/// </summary>
public sealed record PriorityMeterRun(UsageProvider Provider, IReadOnlyList<string> MeterIds);

/// <summary>The meters a user pinned to the Priority page, stored as ordered <c>providerId:meterKey</c> ids.</summary>
public static class PriorityMeters
{
    public const string Section = "meters";
    public const string Title = "Pinned";
    public const string CarouselLabel = "Show as carousel";
    public const string CarouselFooter = "Pinned meters sit side by side in one row you scroll through.";
    public const string AddLabel = "Add meter";
    public const string NoMetersLine = "No meters yet. Refresh a provider to load its limits.";

    public static string Id(UsageProvider provider, string key) => $"{provider.Id}:{key}";

    public static string ProviderId(string? id)
    {
        var colon = id?.IndexOf(':') ?? -1;
        return colon > 0 ? id![..colon] : "";
    }

    public static string MeterKey(string? id)
    {
        var colon = id?.IndexOf(':') ?? -1;
        return colon > 0 ? id![(colon + 1)..] : "";
    }

    public static bool IsMeterKey(string key) =>
        key is DashboardSections.FiveHour or DashboardSections.Weekly or DashboardSections.Monthly
        || (DashboardSections.IsLimitKey(key) && key.Length > "limit:".Length);

    public static bool IsValid(string? id) => ProviderId(id).Length > 0 && IsMeterKey(MeterKey(id));

    /// <summary>The meter keys a provider reports right now, in the order its own page lists them.</summary>
    public static List<string> Keys(UsageSnapshot? usage) =>
        usage is null ? [] : DashboardSections.Available(usage, hasResetCredits: false, includeHistory: false).Where(IsMeterKey).ToList();

    public static UsageLimit? Limit(UsageSnapshot? usage, string key) =>
        usage is null || !DashboardSections.IsLimitKey(key) ? null
        : usage.AdditionalLimits.FirstOrDefault(l => DashboardSections.LimitKey(l) == key);

    /// <summary>The windows behind one meter key: one for a plain limit, up to two for a model-specific limit.</summary>
    public static List<UsageWindow> Windows(UsageSnapshot? usage, string key)
    {
        if (usage is null) return [];
        UsageWindow?[] windows = key switch
        {
            DashboardSections.FiveHour => [usage.FiveHour],
            DashboardSections.Weekly => [usage.Weekly],
            DashboardSections.Monthly => [usage.Monthly],
            _ => Limit(usage, key) is { } limit ? [limit.Primary, limit.Secondary] : [],
        };
        return windows.OfType<UsageWindow>().ToList();
    }

    /// <summary>Valid ids in their saved order, without repeats.</summary>
    public static List<string> Sanitized(IEnumerable<string>? ids) =>
        (ids ?? []).Select(id => (id ?? "").Trim()).Where(IsValid).Distinct().ToList();

    public static List<string> SetPinned(IEnumerable<string>? saved, string id, bool pinned)
    {
        var ids = Sanitized(saved);
        if (!IsValid(id)) return ids;
        if (!pinned) ids.Remove(id);
        else if (!ids.Contains(id)) ids.Add(id);
        return ids;
    }

    /// <summary>
    /// Applies a new order for the pinned meters that are on screen, leaving the rest (signed-out
    /// providers, meters not reported right now) in the places they had.
    /// </summary>
    public static List<string> Reorder(IEnumerable<string>? saved, IEnumerable<string>? shownOrder)
    {
        var ids = Sanitized(saved);
        var shown = (shownOrder ?? []).Where(ids.Contains).Distinct().ToList();
        var next = 0;
        for (var index = 0; index < ids.Count; index++)
            if (shown.Contains(ids[index])) ids[index] = shown[next++];
        return ids;
    }

    /// <summary>Moves one pinned meter up or down among the pinned meters that are on screen.</summary>
    public static List<string> Move(IEnumerable<string>? saved, IReadOnlyList<string> shown, string id, int by)
    {
        var order = shown.ToList();
        var from = order.IndexOf(id);
        var to = from + by;
        if (from < 0 || to < 0 || to >= order.Count) return Sanitized(saved);
        order.RemoveAt(from);
        order.Insert(to, id);
        return Reorder(saved, order);
    }

    /// <summary>Every meter the given signed-in providers report, pinned ones first in their saved order.</summary>
    public static List<PriorityMeterChoice> Choices(IEnumerable<(UsageProvider Provider, UsageSnapshot? Usage)> providers,
        IEnumerable<string>? saved)
    {
        var pinned = Sanitized(saved);
        var rows = new Dictionary<string, PriorityMeterChoice>();
        var available = new List<string>();
        foreach (var (provider, usage) in providers)
        {
            foreach (var key in Keys(usage))
            {
                var id = Id(provider, key);
                if (rows.ContainsKey(id) || Windows(usage, key) is not [var first, ..]) continue;
                available.Add(id);
                rows[id] = new PriorityMeterChoice(id, provider, $"{provider.DisplayName} · {KeyLabel(usage, key)}",
                    $"{first.RemainingPercent}% left", pinned.Contains(id));
            }
        }
        return pinned.Where(available.Contains).Concat(available.Where(id => !pinned.Contains(id))).Select(id => rows[id]).ToList();
    }

    /// <summary>Pinned meters as Priority rows; a meter whose provider is not in the list is skipped.</summary>
    public static List<PriorityItem> Items(IEnumerable<(UsageProvider Provider, UsageSnapshot? Usage)> providers,
        IEnumerable<string>? saved, DateTimeOffset now)
    {
        var byId = providers.Where(p => p.Usage is not null).GroupBy(p => p.Provider.Id).ToDictionary(g => g.Key, g => g.First());
        var items = new List<PriorityItem>();
        foreach (var id in Sanitized(saved))
        {
            if (!byId.TryGetValue(ProviderId(id), out var entry) || entry.Usage is not { } usage) continue;
            var key = MeterKey(id);
            var limit = Limit(usage, key);
            foreach (var window in Windows(usage, key))
            {
                var label = limit is null ? KeyLabel(usage, key)
                    : entry.Provider == UsageProvider.GrokBuild ? limit.DisplayName
                    : $"{LimitTitle(limit)} · {UsageFormat.WindowName(window.WindowSeconds)}";
                var resetAt = window.EffectiveResetDate(usage.FetchedAt);
                var passed = resetAt is { } at && at <= now;
                var left = passed ? 100 : window.RemainingPercent;
                var detail = passed ? "Reset passed · refresh to update"
                    : $"{left}% left" + (resetAt is { } r ? " · " + UsageFormat.ResetText(r, ResetDisplayMode.Relative, now) : "");
                var fast = UsagePace.Assess(window, usage.FetchedAt, now, PaceSensitivity.Balanced) is { IsAvailable: true, IsAccelerated: true };
                items.Add(new PriorityItem(entry.Provider, $"{entry.Provider.DisplayName} · {label}", detail, left, resetAt)
                {
                    MeterId = id,
                    Surplus = passed || fast ? null : BurnAll.Surplus(window, usage.FetchedAt, now),
                });
            }
        }
        return items;
    }

    /// <summary>
    /// The pinned meters' rows as runs, in pinned order. A provider pinned on both sides of another
    /// gets a run on each side.
    /// </summary>
    public static List<PriorityMeterRun> Runs(IEnumerable<PriorityItem> items)
    {
        var runs = new List<(UsageProvider Provider, List<string> Ids)>();
        foreach (var item in items)
        {
            if (item.MeterId is not { } id) continue;
            if (runs.Count == 0 || runs[^1].Provider != item.Provider) runs.Add((item.Provider, []));
            if (!runs[^1].Ids.Contains(id)) runs[^1].Ids.Add(id);
        }
        return runs.Select(r => new PriorityMeterRun(r.Provider, r.Ids)).ToList();
    }

    private static string KeyLabel(UsageSnapshot? usage, string key) => key switch
    {
        DashboardSections.FiveHour => usage?.FiveHour is { } window ? UsageFormat.WindowName(window.WindowSeconds) : "5-hour",
        DashboardSections.Weekly => "Weekly",
        DashboardSections.Monthly => "Monthly",
        _ => DashboardSections.Label(key, usage),
    };

    private static string LimitTitle(UsageLimit limit) =>
        limit.LimitReached ? limit.DisplayName + " (limit reached)"
        : !limit.Allowed ? limit.DisplayName + " (unavailable)"
        : limit.DisplayName;
}
