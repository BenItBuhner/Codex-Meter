using CodexMeter.Core.Models;

namespace CodexMeter.Core.Providers;

public static class OpenCodeFree
{
    public const string CardTitle = "Daily free limit";

    public const string Explanation = "OpenCode counts free-model requests from your network each day and resets them "
        + "at midnight UTC. It doesn't share how many are left.";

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
