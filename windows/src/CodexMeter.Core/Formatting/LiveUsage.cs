using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Formatting;

public enum LiveWindowChoice { Auto, FiveHour, Weekly }

public enum LiveIconStyle { Ring, Number }

public enum LiveLevel { None, Healthy, Low, Critical }

public sealed record LiveReading(UsageProvider Provider, UsageWindow? Window, string WindowLabel, DateTimeOffset FetchedAt)
{
    public int RemainingPercent => Window?.RemainingPercent ?? 0;

    public bool Exhausted => Window is { RemainingPercent: 0 };

    public LiveLevel Level => Window is null ? LiveLevel.None
        : RemainingPercent <= 15 ? LiveLevel.Critical
        : RemainingPercent <= 35 ? LiveLevel.Low
        : LiveLevel.Healthy;

    public double Fraction(UsageDisplayMode mode) => Window is null ? 0 : UsageFormat.Value(Window, mode) / 100.0;

    public TimeSpan? UntilReset(DateTimeOffset now) =>
        Window?.EffectiveResetDate(FetchedAt) is { } reset && reset > now ? reset - now : null;

    public string IconText(UsageDisplayMode mode, DateTimeOffset now)
    {
        if (Window is null) return "–";
        if (Exhausted && UntilReset(now) is { } left) return LiveUsage.TinyDuration(left);
        return UsageFormat.Value(Window, mode).ToString();
    }

    public string CompactText(UsageDisplayMode mode, DateTimeOffset now)
    {
        if (Window is null) return "—";
        if (Exhausted && UntilReset(now) is { } left) return LiveUsage.ShortDuration(left);
        return $"{UsageFormat.Value(Window, mode)}%";
    }

    public string Headline(UsageDisplayMode mode, DateTimeOffset now)
    {
        if (Window is null) return $"{Provider.DisplayName} · no data yet";
        if (Exhausted)
        {
            return UntilReset(now) is { } left
                ? $"{Provider.DisplayName} · {WindowLabel} resets in {LiveUsage.ShortDuration(left)}"
                : $"{Provider.DisplayName} · {WindowLabel} used up";
        }
        return $"{Provider.DisplayName} · {WindowLabel} {UsageFormat.Percent(Window, mode)}";
    }
}

public static class LiveUsage
{
    public const string AutomaticProvider = "";

    public static UsageProvider? ProviderForApp(string? appName) => AppMatcher.Default.ProviderForApp(appName);

    public static UsageProvider? ProviderForApp(string? processName, string? productName, string? companyName) =>
        AppMatcher.Default.ProviderForApp(processName, productName, companyName);

    public static UsageProvider? ChooseProvider(string? chosenId, UsageProvider? frontApp, IReadOnlyList<UsageProvider> candidates)
    {
        if (ProviderFamily.MemberIn(candidates, frontApp) is { } front) return front;
        if (ProviderFamily.MemberIn(candidates, ProviderFamily.FromFamilyId(chosenId)) is { } chosen) return chosen;
        return candidates.FirstOrDefault();
    }

    public static (UsageWindow? Window, string Label) ChooseWindow(UsageSnapshot? usage, LiveWindowChoice choice)
    {
        if (usage is null) return (null, "");
        var five = usage.FiveHour;
        var longWindow = usage.LongWindow;
        var longLabel = usage.LongWindowIsMonthly ? "Monthly" : "Weekly";
        if (five is null && longWindow is null)
        {
            var limit = usage.AdditionalLimits.FirstOrDefault();
            var window = limit?.Primary ?? limit?.Secondary;
            return window is null ? (null, "") : (window, limit!.DisplayName);
        }
        var useLong = choice switch
        {
            LiveWindowChoice.FiveHour => five is null,
            LiveWindowChoice.Weekly => longWindow is not null,
            _ => five is null || (longWindow is not null && longWindow.RemainingPercent < five.RemainingPercent),
        };
        return useLong ? (longWindow, longLabel) : (five, "5-hour");
    }

    public static LiveReading Read(UsageProvider provider, UsageSnapshot? usage, LiveWindowChoice choice)
    {
        var (window, label) = ChooseWindow(usage, choice);
        return new LiveReading(provider, window, label, usage?.FetchedAt ?? DateTimeOffset.UtcNow);
    }

    public static string ShortDuration(TimeSpan span)
    {
        var minutes = (long)Math.Ceiling(Math.Max(0, span.TotalMinutes));
        var days = minutes / 1440;
        var hours = minutes % 1440 / 60;
        if (days > 0) return hours > 0 ? $"{days}d {hours}h" : $"{days}d";
        if (hours > 0) return minutes % 60 > 0 ? $"{hours}h {minutes % 60}m" : $"{hours}h";
        return $"{Math.Max(1, minutes)}m";
    }

    public static string TinyDuration(TimeSpan span)
    {
        var minutes = (long)Math.Ceiling(Math.Max(0, span.TotalMinutes));
        if (minutes >= 2 * 1440) return $"{(minutes + 720) / 1440}d";
        if (minutes >= 60) return $"{(minutes + 59) / 60}h";
        return $"{Math.Max(1, minutes)}m";
    }
}
