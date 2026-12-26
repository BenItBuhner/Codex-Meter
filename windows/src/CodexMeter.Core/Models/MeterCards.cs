using CodexMeter.Core.Formatting;

namespace CodexMeter.Core.Models;

/// <summary>One usage card of a provider's page: its title, its window and the name its control carries.</summary>
public sealed record MeterCard(string Key, string Title, UsageWindow Window, string Id, bool LimitReached = false);

/// <summary>The usage cards a provider's page draws for its limits. Priority draws a pinned meter from the same list.</summary>
public static class MeterCards
{
    /// <summary>The cards for one meter key: one for a plain limit, up to two for a model-specific limit.</summary>
    public static List<MeterCard> For(UsageSnapshot usage, string key)
    {
        var cards = new List<MeterCard>();
        void Add(string title, UsageWindow? window, string id, bool reached = false)
        {
            if (window is not null) cards.Add(new MeterCard(key, title, window, id, reached));
        }
        switch (key)
        {
            case DashboardSections.FiveHour:
                Add(usage.FiveHour is { } five ? UsageFormat.WindowName(five.WindowSeconds) : "5-hour", usage.FiveHour, "Meter_fiveHour");
                break;
            case DashboardSections.Weekly:
                Add("Weekly", usage.Weekly, "Meter_weekly");
                break;
            case DashboardSections.Monthly:
                Add("Monthly", usage.Monthly, "Meter_monthly");
                break;
            default:
                if (!DashboardSections.IsLimitKey(key)) break;
                foreach (var limit in usage.AdditionalLimits.Where(l => DashboardSections.LimitKey(l) == key))
                {
                    var both = limit.Primary is not null && limit.Secondary is not null;
                    Add(both ? $"{limit.DisplayName} · {UsageFormat.WindowName(limit.Primary!.WindowSeconds)}" : limit.DisplayName,
                        limit.Primary, "Meter_" + limit.Id + "_primary", limit.LimitReached);
                    Add(both ? $"{limit.DisplayName} · {UsageFormat.WindowName(limit.Secondary!.WindowSeconds)}" : limit.DisplayName,
                        limit.Secondary, "Meter_" + limit.Id + "_secondary", limit.LimitReached);
                }
                break;
        }
        return cards;
    }

    /// <summary>The history that dates a card's pace: the 5-hour, weekly and monthly limits keep one, model limits don't.</summary>
    public static UsageHistory? History(ProviderHistory history, string key) => key switch
    {
        DashboardSections.FiveHour => history.FiveHour,
        DashboardSections.Weekly => history.Weekly,
        DashboardSections.Monthly => history.Monthly,
        _ => null,
    };
}
