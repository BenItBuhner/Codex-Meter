namespace CodexMeter.Core.Models;

public sealed record CreditExpiryAutoApply(string CreditId, DateTimeOffset ExpiresAt, DateTimeOffset TriggerAt)
{
    public static IReadOnlyList<int> LeadMinuteOptions { get; } = [1, 15, 30, 60, 120, 360, 720, 1440];
    public const int DefaultLeadMinutes = 30;

    public string Token => $"{CreditId}:{ExpiresAt.ToUnixTimeSeconds()}";

    public static int NormalizedLeadMinutes(int minutes) =>
        minutes <= 0 ? DefaultLeadMinutes : LeadMinuteOptions.MinBy(option => Math.Abs(option - minutes));

    public static TimeSpan LeadInterval(int minutes) => TimeSpan.FromMinutes(NormalizedLeadMinutes(minutes));

    public static string LeadLabel(int minutes)
    {
        var value = NormalizedLeadMinutes(minutes);
        if (value < 60) return value == 1 ? "1 minute" : $"{value} minutes";
        var hours = value / 60;
        return hours == 1 ? "1 hour" : $"{hours} hours";
    }

    public static List<CreditExpiryAutoApply> Plan(IEnumerable<RateLimitResetCredit> credits, DateTimeOffset now, int leadMinutes) =>
        credits.Where(c => c.IsAvailable && c.ExpiresAt is { } e && e > now)
            .Select(c => new CreditExpiryAutoApply(c.Id, c.ExpiresAt!.Value, c.ExpiresAt!.Value - LeadInterval(leadMinutes)))
            .OrderBy(p => p.TriggerAt).ThenBy(p => p.ExpiresAt).ThenBy(p => p.CreditId, StringComparer.Ordinal)
            .ToList();

    public static List<CreditExpiryAutoApply> Due(IEnumerable<RateLimitResetCredit> credits, DateTimeOffset now, int leadMinutes) =>
        Plan(credits, now, leadMinutes).Where(p => IsDue(p.ExpiresAt, now, leadMinutes)).ToList();

    public static bool IsDue(DateTimeOffset expiresAt, DateTimeOffset now, int leadMinutes) =>
        expiresAt > now && expiresAt - now <= LeadInterval(leadMinutes);
}

public enum LowUsageAutoUseMetric { Both, Weekly, FiveHour }

public enum LowUsageOutcome { Fire, Wait, SkipNoCredit, SkipResetImminent, SkipAlreadyUsed }

public sealed record LowUsageAutoUse(LowUsageOutcome Outcome, string WindowLabel, int RemainingPercent, string WindowToken,
    DateTimeOffset? ResetAt = null)
{
    public static IReadOnlyList<int> ThresholdOptions { get; } = [0, 1, 2, 5, 10];
    public const int DefaultThreshold = 1;
    public const int DefaultWaitMinutes = 15;
    public static IReadOnlyList<int> FiveHourWaitOptions { get; } = [0, 5, 15, 30, 60, 120, 180, 240];
    public static IReadOnlyList<int> WeeklyWaitOptions { get; } = [0, 15, 30, 60, 180, 360, 720, 1440, 2880, 4320];
    public static readonly TimeSpan MaxSnapshotAge = TimeSpan.FromMinutes(2);

    public bool Fires => Outcome == LowUsageOutcome.Fire;

    public static int NormalizedThreshold(int value) => ThresholdOptions.Contains(value) ? value : DefaultThreshold;

    public static int NormalizedFiveHourWait(int minutes) => FiveHourWaitOptions.Contains(minutes) ? minutes : DefaultWaitMinutes;

    public static int NormalizedWeeklyWait(int minutes) => WeeklyWaitOptions.Contains(minutes) ? minutes : DefaultWaitMinutes;

    public static string WaitLabel(int minutes)
    {
        if (minutes <= 0) return "Don't wait";
        if (minutes < 60) return minutes == 1 ? "1 minute" : $"{minutes} minutes";
        if (minutes < 1440 || minutes % 1440 != 0)
        {
            var hours = minutes / 60;
            return hours == 1 ? "1 hour" : $"{hours} hours";
        }
        var days = minutes / 1440;
        return days == 1 ? "1 day" : $"{days} days";
    }

    public static bool RefillsWithin(DateTimeOffset? resetAt, int waitMinutes, DateTimeOffset now) =>
        waitMinutes > 0 && resetAt is { } reset && reset > now && reset - now <= TimeSpan.FromMinutes(waitMinutes);

    private static readonly LowUsageAutoUse Waiting = new(LowUsageOutcome.Wait, "", -1, "");

    public static LowUsageAutoUse Evaluate(UsageSnapshot? snapshot, LowUsageAutoUseMetric metric, int threshold, int? availableCredits,
        string? lastFiredToken, DateTimeOffset now, int fiveHourWaitMinutes = DefaultWaitMinutes, int weeklyWaitMinutes = DefaultWaitMinutes)
    {
        if (snapshot is null || now - snapshot.FetchedAt > MaxSnapshotAge) return Waiting;
        var limit = NormalizedThreshold(threshold);
        var candidates = new List<(UsageWindow Window, string Label, bool FiveHour)>();
        if (metric != LowUsageAutoUseMetric.Weekly && Current(snapshot.FiveHour, snapshot, now) is { } five) candidates.Add((five, "5-hour", true));
        if (metric != LowUsageAutoUseMetric.FiveHour && Current(snapshot.LongWindow, snapshot, now) is { } longWindow)
            candidates.Add((longWindow, snapshot.LongWindowIsMonthly ? "monthly" : "weekly", false));
        var low = candidates.Where(c => c.Window.RemainingPercent <= limit).OrderBy(c => c.Window.RemainingPercent).ToList();
        if (low.Count == 0) return Waiting;
        var (window, label, fiveHour) = low[0];
        var resetAt = window.EffectiveResetDate(snapshot.FetchedAt);
        var token = $"{label}:{resetAt?.ToUnixTimeMilliseconds() ?? 0}";
        if (SameWindow(lastFiredToken, label, resetAt, window))
            return new(LowUsageOutcome.SkipAlreadyUsed, label, window.RemainingPercent, token, resetAt);
        if (availableCredits == 0) return new(LowUsageOutcome.SkipNoCredit, label, window.RemainingPercent, token, resetAt);
        var wait = fiveHour ? NormalizedFiveHourWait(fiveHourWaitMinutes) : NormalizedWeeklyWait(weeklyWaitMinutes);
        if (RefillsWithin(resetAt, wait, now))
            return new(LowUsageOutcome.SkipResetImminent, label, window.RemainingPercent, token, resetAt);
        return new(LowUsageOutcome.Fire, label, window.RemainingPercent, token, resetAt);
    }

    private static UsageWindow? Current(UsageWindow? window, UsageSnapshot snapshot, DateTimeOffset now) =>
        window is null || window.EffectiveResetDate(snapshot.FetchedAt) is { } reset && reset <= now ? null : window;

    private static bool SameWindow(string? lastToken, string label, DateTimeOffset? resetAt, UsageWindow window)
    {
        if (lastToken is null) return false;
        var split = lastToken.LastIndexOf(':');
        if (split < 0 || lastToken[..split] != label || !long.TryParse(lastToken[(split + 1)..], out var millis)) return false;
        if (resetAt is null || millis <= 0) return resetAt is null && millis == 0;
        return (DateTimeOffset.FromUnixTimeMilliseconds(millis) - resetAt.Value).Duration() <= UsageHistory.ResetTolerance(window.WindowSeconds);
    }
}

public sealed record RefillWait(string WindowLabel, DateTimeOffset ResetAt, DateTimeOffset SkippedAt)
{
    public bool IsActive(DateTimeOffset now) => ResetAt > now && WindowLabel.Length > 0;

    public string Summary(Func<DateTimeOffset, string> formatWhen) =>
        $"Your {WindowLabel} limit refills on its own {formatWhen(ResetAt)}, so no reset was used.";

    public static RefillWait? After(RefillWait? current, LowUsageAutoUse decision, DateTimeOffset now) => decision.Outcome switch
    {
        LowUsageOutcome.SkipResetImminent when decision.ResetAt is { } reset => new(decision.WindowLabel, reset, now),
        LowUsageOutcome.Fire => null,
        _ => current is { } held && held.IsActive(now) ? held : null,
    };

    public static RefillWait? After(RefillWait? current, ClaudeResetAutoUse decision, DateTimeOffset now) => decision.Outcome switch
    {
        ClaudeAutoUseOutcome.SkipRefillsSoon when decision.ResetAt is { } reset => new(decision.WindowLabel, reset, now),
        ClaudeAutoUseOutcome.FireLowUsage => null,
        _ => current is { } held && held.IsActive(now) ? held : null,
    };
}
