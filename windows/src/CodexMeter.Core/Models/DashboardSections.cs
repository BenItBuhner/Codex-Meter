namespace CodexMeter.Core.Models;

public static class DashboardSections
{
    public const string FiveHour = "five_hour";
    public const string Weekly = "weekly";
    public const string Monthly = "monthly";
    public const string UsageCredits = "usage_credits";
    public const string SpendControl = "spend_control";
    public const string UsageHistory = "usage_history";
    public const string ResetCredits = "reset_credits";
    public const string ValueEstimate = "value_estimate";
    public const string FreeLimit = "free_limit";

    private const string LimitPrefix = "limit:";

    public static string LimitKey(UsageLimit limit)
    {
        var identity = new[] { limit.Id, limit.Name, limit.MeteredFeature, "additional" }.First(s => !string.IsNullOrWhiteSpace(s));
        return LimitPrefix + identity.ToLowerInvariant().Replace(',', '_');
    }

    public static bool IsLimitKey(string key) => key.StartsWith(LimitPrefix, StringComparison.Ordinal);

    public static List<string> Available(UsageSnapshot? snapshot, bool hasResetCredits, bool includeHistory = true, string? providerId = null)
    {
        var result = new List<string>();
        if (snapshot is not null)
        {
            if (snapshot.FiveHour is not null) result.Add(FiveHour);
            if (snapshot.Weekly is not null) result.Add(Weekly);
            if (snapshot.Monthly is not null) result.Add(Monthly);
            if (snapshot.SpendControlLimit is not null) result.Add(SpendControl);
            foreach (var limit in snapshot.AdditionalLimits)
            {
                var key = LimitKey(limit);
                if (!result.Contains(key)) result.Add(key);
            }
            if (snapshot.UsageCredits?.ShouldDisplay == true) result.Add(UsageCredits);
        }
        if (includeHistory) result.Add(UsageHistory);
        if (PlanPricing.ForProvider(providerId, snapshot) is not null) result.Add(ValueEstimate);
        if (hasResetCredits) result.Add(ResetCredits);
        if (Providers.UsageProvider.Find(providerId) is { HasFreeLimit: true }) result.Add(FreeLimit);
        return result;
    }

    public static List<string> ResolveOrder(IEnumerable<string>? saved, IEnumerable<string> available)
    {
        var availableKeys = available.Distinct().ToList();
        var result = (saved ?? []).Distinct().Where(availableKeys.Contains).ToList();
        for (var index = 0; index < availableKeys.Count; index++)
        {
            var key = availableKeys[index];
            if (result.Contains(key)) continue;
            var insertion = 0;
            foreach (var preceding in availableKeys.Take(index))
            {
                var position = result.IndexOf(preceding);
                if (position >= 0) insertion = Math.Max(insertion, position + 1);
            }
            result.Insert(insertion, key);
        }
        return result;
    }

    public static List<string> Visible(UsageSnapshot? snapshot, bool hasResetCredits, IEnumerable<string>? savedOrder,
        IEnumerable<string>? hidden, bool includeHistory = true, string? providerId = null)
    {
        var hiddenKeys = (hidden ?? []).ToHashSet();
        return ResolveOrder(savedOrder, Available(snapshot, hasResetCredits, includeHistory, providerId)).Where(k => !hiddenKeys.Contains(k)).ToList();
    }

    private static string LimitLabel(UsageLimit limit)
    {
        if (limit.Primary is not { } window || limit.Secondary is not null) return limit.DisplayName;
        var cadence = Formatting.UsageFormat.WindowName(window.WindowSeconds);
        return limit.DisplayName.Contains(cadence, StringComparison.OrdinalIgnoreCase) ? limit.DisplayName : $"{limit.DisplayName} · {cadence}";
    }

    public static string Label(string key, UsageSnapshot? snapshot)
    {
        if (IsLimitKey(key))
            return snapshot?.AdditionalLimits.FirstOrDefault(l => LimitKey(l) == key) is { } limit ? LimitLabel(limit) : "Additional limit";
        return key switch
        {
            FiveHour => snapshot?.FiveHour is { } window ? Formatting.UsageFormat.WindowName(window.WindowSeconds) + " limit" : "5-hour limit",
            Weekly => "Weekly limit",
            Monthly => "Monthly limit",
            UsageCredits => "Credits",
            SpendControl => "Monthly credit limit",
            UsageHistory => "Usage history",
            ResetCredits => "Reset credits",
            ValueEstimate => "Estimated value",
            FreeLimit => Providers.OpenCodeFree.CardTitle,
            _ => key,
        };
    }
}

public static class HistorySections
{
    public const string Guide = "guide";
    public const string WindowList = "window_list";
    public const string InsightPace = "insight_pace";
    public const string InsightExhaustion = "insight_exhaustion";
    public const string InsightAverage = "insight_average";
    public const string InsightPeak = "insight_peak";

    public static IReadOnlyList<string> All { get; } = [Guide, WindowList, InsightPace, InsightExhaustion, InsightAverage, InsightPeak];

    public static bool DefaultVisible(string key) => key != Guide;

    public static string Label(string key) => key switch
    {
        Guide => "How to read the chart",
        WindowList => "Previous windows",
        InsightPace => "Pace vs. typical",
        InsightExhaustion => "Projected run-out",
        InsightAverage => "Average completed window",
        InsightPeak => "Peak burn rate",
        _ => key,
    };

    public static bool IsVisible(IEnumerable<string>? overrides, string key) => DefaultVisible(key) != (overrides ?? []).Contains(key);

    public static List<string> SetVisible(IEnumerable<string>? overrides, string key, bool visible)
    {
        var keys = (overrides ?? []).Where(k => k.Trim().Length > 0).Distinct().ToList();
        if (visible == DefaultVisible(key)) keys.Remove(key);
        else if (!keys.Contains(key)) keys.Add(key);
        return keys;
    }
}
