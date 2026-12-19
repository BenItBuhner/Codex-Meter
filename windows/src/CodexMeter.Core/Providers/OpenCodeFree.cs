using CodexMeter.Core.Models;

namespace CodexMeter.Core.Providers;

public static class OpenCodeFree
{
    public const string CardTitle = "Daily free limit";

    public const string Explanation = "For free models, counted per network. OpenCode doesn't share how much is left.";

    public const string HowItWorks = "No sign-in needed. OpenCode's free models have a daily limit for each network, "
        + "and Codex Meter shows when it resets. OpenCode doesn't share how much of it is used, so there's no percentage.";

    public static DateTimeOffset NextReset(DateTimeOffset now)
    {
        var utc = now.ToUniversalTime();
        return new DateTimeOffset(utc.Year, utc.Month, utc.Day, 0, 0, 0, TimeSpan.Zero).AddDays(1);
    }

    public static UsageSnapshot Snapshot(DateTimeOffset now) =>
        new("Free", true, false, null, null, null, null, null, null, null, now);
}
