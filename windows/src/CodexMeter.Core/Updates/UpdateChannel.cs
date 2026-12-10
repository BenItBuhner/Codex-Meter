namespace CodexMeter.Core.Updates;

public enum UpdateChannel { Stable, Alpha }

public static class UpdateChannels
{
    public static UpdateChannel Effective(UpdateChannel? chosen, ReleaseVersion? installed) =>
        chosen ?? (installed is { IsPrerelease: true } ? UpdateChannel.Alpha : UpdateChannel.Stable);

    public static string Label(UpdateChannel channel) => channel == UpdateChannel.Alpha ? "Alpha" : "Stable";

    public static ReleaseInfo? Tracked(IEnumerable<ReleaseInfo> releases, UpdateChannel channel) =>
        releases.Where(r => r.HasDownload && (channel == UpdateChannel.Alpha || !r.Prerelease))
            .OrderByDescending(r => r.Version)
            .FirstOrDefault();

    public static ReleaseInfo? SelectUpdate(IEnumerable<ReleaseInfo> releases, ReleaseVersion? installed, UpdateChannel channel,
        bool userChoseChannel)
    {
        var tracked = Tracked(releases, channel);
        if (tracked is null) return null;
        if (tracked.Version.IsNewerThan(installed)) return tracked;
        if (channel == UpdateChannel.Stable && userChoseChannel && IsReturnToStable(tracked, installed)) return tracked;
        return null;
    }

    public static bool IsReturnToStable(ReleaseInfo release, ReleaseVersion? installed) =>
        !release.Prerelease && installed is { IsPrerelease: true } && release.Version.CompareTo(installed) < 0;
}

public static class UpdateCheckFrequency
{
    public static readonly int[] Hours = [1, 6, 12, 24, 168];

    public static int Normalize(int hours) => Hours.Contains(hours) ? hours : 24;

    public static string Label(int hours) => Normalize(hours) switch
    {
        1 => "Every hour",
        6 => "Every 6 hours",
        12 => "Every 12 hours",
        168 => "Weekly",
        _ => "Daily",
    };

    public static bool IsDue(DateTimeOffset? lastCheck, int hours, DateTimeOffset now) =>
        lastCheck is not { } last || last > now || now - last >= TimeSpan.FromHours(Normalize(hours));
}
