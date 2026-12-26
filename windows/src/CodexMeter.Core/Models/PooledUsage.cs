namespace CodexMeter.Core.Models;

public static class PooledUsage
{
    public static readonly TimeSpan StaleAfter = TimeSpan.FromHours(3);
    public const string NotUpdated = "Not updated";
    public const string SignInAgain = "Needs sign-in again";
    public const string All = "All";
    public const string Heading = "All accounts";
    public const string Empty = "Refresh to load usage for your accounts.";

    public sealed class Member(string? id, string? label, string? kind, UsageSnapshot? snapshot, bool needsSignIn)
    {
        public string Id { get; } = id ?? "";
        public string Label { get; } = label ?? "";
        public string Kind { get; } = kind ?? "";
        public UsageSnapshot? Snapshot { get; } = snapshot;
        public bool NeedsSignIn { get; } = needsSignIn;

        public string Title => Kind.Length == 0 ? Label : $"{Label} · {Kind}";

        public bool Fresh(DateTimeOffset now, TimeSpan staleAfter) =>
            Snapshot is { } snapshot && snapshot.FetchedAt.ToUnixTimeMilliseconds() > 0 && now - snapshot.FetchedAt <= staleAfter;
    }

    public sealed record Line(Member Member, bool Updated, int RemainingPercent, DateTimeOffset? ResetAt, bool LimitReached);

    public sealed record Meter(string SectionKey, string Title, long WindowSeconds, int RemainingPercent, DateTimeOffset? ResetAt,
        bool LimitReached, int Reporting, IReadOnlyList<Line> Lines)
    {
        public UsageWindow Window() => new(100 - RemainingPercent, WindowSeconds, 0, ResetAt);
    }

    public sealed record Pool(IReadOnlyList<Member> Members, IReadOnlyList<Meter> Meters, DateTimeOffset? FetchedAt)
    {
        public Meter? MeterFor(string sectionKey) => Meters.FirstOrDefault(m => m.SectionKey == sectionKey);

        public UsageSnapshot? Snapshot()
        {
            var fiveHour = MeterFor(DashboardSections.FiveHour);
            var weekly = MeterFor(DashboardSections.Weekly);
            var monthly = MeterFor(DashboardSections.Monthly);
            if (fiveHour is null && weekly is null && monthly is null) return null;
            var reached = new[] { fiveHour, weekly, monthly }.Any(m => m is { LimitReached: true });
            return new UsageSnapshot("", true, reached, fiveHour?.Window(), weekly?.Window(), monthly?.Window(), null, [], null, null,
                FetchedAt ?? DateTimeOffset.UnixEpoch);
        }
    }

    private sealed class Group(string sectionKey, string title, long windowSeconds)
    {
        public string SectionKey { get; } = sectionKey;
        public string Title { get; } = title;
        public long WindowSeconds { get; } = windowSeconds;
        public Dictionary<Member, UsageWindow> Windows { get; } = new(ReferenceEqualityComparer.Instance);
    }

    public static Pool Build(IEnumerable<Member?>? members, DateTimeOffset now) => Build(members, now, StaleAfter);

    public static Pool Build(IEnumerable<Member?>? members, DateTimeOffset now, TimeSpan staleAfter)
    {
        var all = (members ?? []).OfType<Member>().ToList();
        var groups = new List<(string Id, Group Group)>();
        DateTimeOffset? newest = null;
        for (var pass = 0; pass < 4; pass++)
        {
            foreach (var member in all)
            {
                if (!member.Fresh(now, staleAfter)) continue;
                var snapshot = member.Snapshot!;
                if (newest is null || snapshot.FetchedAt > newest) newest = snapshot.FetchedAt;
                if (pass == 0 && snapshot.FiveHour is { } fiveHour)
                    Add(groups, DashboardSections.FiveHour, CadenceLabel(fiveHour), true, member, fiveHour);
                else if (pass == 1 && snapshot.Weekly is { } weekly)
                    Add(groups, DashboardSections.Weekly, "Weekly", false, member, weekly);
                else if (pass == 2 && snapshot.Monthly is { } monthly)
                    Add(groups, DashboardSections.Monthly, "Monthly", false, member, monthly);
                else if (pass == 3)
                {
                    foreach (var limit in snapshot.AdditionalLimits)
                    {
                        var key = DashboardSections.LimitKey(limit);
                        if (limit.Primary is { } primary)
                            Add(groups, key, $"{limit.DisplayName} · {CadenceLabel(primary)}", true, member, primary);
                        if (limit.Secondary is { } secondary)
                            Add(groups, key, $"{limit.DisplayName} · {CadenceLabel(secondary)}", true, member, secondary);
                    }
                }
            }
        }
        return new Pool(all, groups.Select(g => MeterOf(g.Group, all, now, staleAfter)).ToList(), newest);
    }

    private static void Add(List<(string Id, Group Group)> groups, string sectionKey, string title, bool byCadence, Member member,
        UsageWindow window)
    {
        var id = byCadence ? $"{sectionKey}@{window.WindowSeconds}" : sectionKey;
        var group = groups.FirstOrDefault(g => g.Id == id).Group;
        if (group is null)
        {
            group = new Group(sectionKey, title, window.WindowSeconds);
            groups.Add((id, group));
        }
        group.Windows.TryAdd(member, window);
    }

    private static Meter MeterOf(Group group, List<Member> all, DateTimeOffset now, TimeSpan staleAfter)
    {
        var lines = new List<Line>();
        long total = 0;
        var reporting = 0;
        DateTimeOffset? soonest = null;
        var everyReached = true;
        foreach (var member in all)
        {
            if (!group.Windows.TryGetValue(member, out var window))
            {
                if (!member.Fresh(now, staleAfter)) lines.Add(new Line(member, false, -1, null, false));
                continue;
            }
            var resetAt = window.EffectiveResetDate(member.Snapshot!.FetchedAt);
            var remaining = window.RemainingPercent;
            if (window.ShowsResetCountdown && resetAt is { } passed && passed <= now)
            {
                remaining = 100;
                resetAt = null;
            }
            var reached = remaining <= 0;
            total += remaining;
            reporting++;
            everyReached &= reached;
            if (resetAt is { } reset && reset > now && (soonest is null || reset < soonest)) soonest = reset;
            lines.Add(new Line(member, true, remaining, resetAt, reached));
        }
        var average = reporting == 0 ? 0 : (int)Math.Round(total / (double)reporting, MidpointRounding.AwayFromZero);
        return new Meter(group.SectionKey, group.Title, group.WindowSeconds, average, soonest, reporting > 0 && everyReached, reporting, lines);
    }

    public static List<Line> Idle(IEnumerable<Member> members) => members.Select(m => new Line(m, false, -1, null, false)).ToList();

    public static string CadenceLabel(UsageWindow window)
    {
        var seconds = window.WindowSeconds;
        if (seconds is >= 432_000 and <= 777_600) return "Weekly";
        if (seconds is >= 2_419_200 and <= 2_678_400) return "Monthly";
        if (seconds is >= 10_800 and <= 28_800) return $"{Math.Max(1, (long)Math.Round(seconds / 3600.0, MidpointRounding.AwayFromZero))}-hour";
        if (seconds == 86_400) return "Daily";
        if (seconds % 86_400 == 0) return $"{seconds / 86_400}-day";
        if (seconds % 3_600 == 0) return $"{seconds / 3_600}-hour";
        return "Usage";
    }

    public static string LineValue(Line line, DateTimeOffset now)
    {
        if (line.Member.NeedsSignIn) return SignInAgain;
        if (!line.Updated) return NotUpdated;
        var left = line.LimitReached ? "Limit reached" : $"{line.RemainingPercent}% left";
        return line.ResetAt is { } reset ? $"{left} · Resets {Formatting.UsageFormat.Relative(reset, now)}" : left;
    }

    public const string SameAsApp = "";
    public const string AllChoice = "all";
    public const string ActiveChoice = "active";

    public static string MemberId(string backendId, string accountKey) => $"{backendId}|{accountKey}";

    public static string Resolve(string? choice, IReadOnlyCollection<string>? memberIds, bool appShowsAll)
    {
        if (memberIds is null || memberIds.Count < 2) return ActiveChoice;
        if (choice == AllChoice) return AllChoice;
        if (!string.IsNullOrEmpty(choice) && memberIds.Contains(choice)) return choice;
        return appShowsAll ? AllChoice : ActiveChoice;
    }

    public static bool OffersChoice(IReadOnlyCollection<string>? memberIds) => memberIds is { Count: >= 2 };
}
