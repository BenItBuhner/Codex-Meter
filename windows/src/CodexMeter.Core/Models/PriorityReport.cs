using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Models;

public sealed record PriorityItem(UsageProvider Provider, string Title, string Detail, int? RemainingPercent, DateTimeOffset? At)
{
    public string? Link { get; init; }

    /// <summary>Set on a pinned meter's row: the id it is saved under.</summary>
    public string? MeterId { get; init; }

    /// <summary>For a limit in Burn all (or a pinned meter in surplus): the percent that would go unused.</summary>
    public int? Surplus { get; init; }
}

public sealed record PriorityReport(
    IReadOnlyList<PriorityItem> Watch,
    IReadOnlyList<PriorityItem> UsedUp,
    IReadOnlyList<PriorityItem> ComingUp,
    IReadOnlyList<PriorityItem> NewModels)
{
    public const int LowPercent = 15;
    public static readonly TimeSpan ComingUpWindow = TimeSpan.FromDays(3);

    public IReadOnlyList<PriorityItem> Service { get; init; } = [];
    public IReadOnlyList<PriorityItem> Slow { get; init; } = [];

    /// <summary>Weekly or longer limits near their reset with much left over, the most that would go unused first.</summary>
    public IReadOnlyList<PriorityItem> Burn { get; init; } = [];

    /// <summary>The meters the user pinned. They sit first on the page and never count as needing attention.</summary>
    public IReadOnlyList<PriorityItem> Meters { get; init; } = [];

    public PriorityReport WithMeters(IEnumerable<(UsageProvider Provider, UsageSnapshot? Usage)> providers,
        IEnumerable<string>? pinned, DateTimeOffset now) =>
        this with { Meters = PriorityMeters.Items(providers, pinned, now) };

    public const string SlowNote = "Performance figures come from official status pages and public OpenRouter data, not your own requests.";

    public bool IsEmpty => Watch.Count == 0 && UsedUp.Count == 0 && ComingUp.Count == 0 && NewModels.Count == 0
        && Service.Count == 0 && Slow.Count == 0 && Burn.Count == 0;

    public string Headline => IsEmpty ? "Nothing needs you right now. Every connected limit is on track."
        : Service.Count > 0 ? $"{Service[0].Title}."
        : Watch.Count > 0 ? $"{Watch.Count} {(Watch.Count == 1 ? "limit needs" : "limits need")} watching."
        : UsedUp.Count > 0 ? $"{UsedUp.Count} {(UsedUp.Count == 1 ? "limit is" : "limits are")} used up."
        : Burn.Count > 0 ? $"{Burn.Count} {(Burn.Count == 1 ? "limit resets" : "limits reset")} soon with plenty left to use."
        : "Nothing urgent. Here's what's coming up.";

    public static PriorityReport Build(IEnumerable<(UsageProvider Provider, UsageSnapshot? Usage, ResetCreditsSnapshot? Credits)> providers,
        IEnumerable<PriorityItem> newModels, DateTimeOffset now, PaceSensitivity sensitivity = PaceSensitivity.Balanced)
    {
        var watch = new List<PriorityItem>();
        var usedUp = new List<PriorityItem>();
        var coming = new List<PriorityItem>();
        var burn = new List<PriorityItem>();
        foreach (var (provider, usage, credits) in providers)
        {
            if (usage is null) continue;
            foreach (var (label, window) in Windows(usage))
            {
                var resetAt = window.EffectiveResetDate(usage.FetchedAt);
                if (resetAt is { } past && past <= now) continue;
                if (window.RemainingPercent <= 0)
                {
                    usedUp.Add(new PriorityItem(provider, $"{provider.DisplayName} {label}",
                        resetAt is { } r ? UsageFormat.ResetText(r, ResetDisplayMode.Relative, now) : "Used up", 0, resetAt));
                    continue;
                }
                var pace = UsagePace.Assess(window, usage.FetchedAt, now, sensitivity);
                var surplus = pace is { IsAvailable: true, IsAccelerated: true } ? null : BurnAll.Surplus(window, usage.FetchedAt, now);
                if (surplus is { } unused)
                {
                    burn.Add(new PriorityItem(provider, $"{provider.DisplayName} {label}",
                        $"{window.RemainingPercent}% left · {BurnAll.Line(unused)}" + (resetAt is { } at ? " · resets " + When(at, now) : ""),
                        window.RemainingPercent, resetAt)
                    { Surplus = unused });
                }
                if (surplus is null && (pace.IsAvailable && pace.IsAccelerated) || window.RemainingPercent <= LowPercent)
                {
                    var detail = pace is { IsAvailable: true, IsAccelerated: true }
                        ? $"{window.RemainingPercent}% left · at this pace, runs out in {UsageFormat.Duration(pace.EstimatedRemaining)}"
                        : $"{window.RemainingPercent}% left" + (resetAt is { } at2 ? " · resets " + When(at2, now) : "");
                    watch.Add(new PriorityItem(provider, $"{provider.DisplayName} {label}", detail, window.RemainingPercent, pace.EstimatedExhaustionAt));
                }
                else if (window == usage.Monthly && resetAt is { } renews && renews - now <= ComingUpWindow)
                {
                    coming.Add(new PriorityItem(provider, $"{provider.DisplayName} monthly renews",
                        $"{window.RemainingPercent}% left to use · renews " + UsageFormat.ResetText(renews, ResetDisplayMode.Relative, now),
                        window.RemainingPercent, renews));
                }
            }
            if (credits is not null)
            {
                foreach (var credit in credits.Credits.Where(c => c.IsAvailable && c.ExpiresAt is { } e && e > now && e - now <= ComingUpWindow))
                {
                    coming.Add(new PriorityItem(provider, $"{provider.DisplayName} reset credit expires",
                        "Expires " + When(credit.ExpiresAt!.Value, now) + ". Use it before then or it's lost.",
                        null, credit.ExpiresAt));
                }
            }
        }
        return new PriorityReport(
            watch.OrderBy(i => i.RemainingPercent).ToList(),
            usedUp.OrderBy(i => i.At ?? DateTimeOffset.MaxValue).ToList(),
            coming.OrderBy(i => i.At ?? DateTimeOffset.MaxValue).ToList(),
            newModels.ToList())
        {
            Burn = burn.OrderByDescending(i => i.Surplus).ToList(),
        };
    }

    public PriorityReport WithService(IEnumerable<(UsageProvider Provider, ProviderStatus? Status, IReadOnlyList<ModelSlowdown> Slowdowns)> providers)
    {
        var service = new List<(PriorityItem Item, double Rank)>();
        var slow = new List<(PriorityItem Item, double Rank)>();
        foreach (var (provider, status, slowdowns) in providers)
        {
            if (status is { ShouldShowCard: true })
            {
                var detail = status.Detail.Length > 0 ? status.Detail : "From the official status page.";
                var item = new PriorityItem(provider, status.Headline(provider.DisplayName), detail, null, status.Issues.FirstOrDefault()?.StartedAt)
                {
                    Link = status.Issues.FirstOrDefault(i => i.Link.Length > 0)?.Link is { } link && IsWebLink(link) ? link : status.PageUrl,
                };
                (status.State == ServiceState.Degraded ? slow : service).Add((item, status.State.Severity()));
            }
            foreach (var slowdown in slowdowns)
                slow.Add((new PriorityItem(provider, slowdown.Title, slowdown.Detail, null, null), slowdown.Factor));
        }
        return this with
        {
            Service = service.OrderByDescending(s => s.Rank).Select(s => s.Item).ToList(),
            Slow = slow.OrderByDescending(s => s.Rank).Select(s => s.Item).ToList(),
        };
    }

    private static bool IsWebLink(string link) =>
        Uri.TryCreate(link, UriKind.Absolute, out var uri) && uri.Scheme == Uri.UriSchemeHttps;

    private static string When(DateTimeOffset at, DateTimeOffset now)
    {
        var text = UsageFormat.ResetText(at, ResetDisplayMode.Relative, now);
        return text.StartsWith("Resets ", StringComparison.Ordinal) ? text[7..] : text;
    }

    private static IEnumerable<(string Label, UsageWindow Window)> Windows(UsageSnapshot usage)
    {
        if (usage.FiveHour is { } five) yield return ("5-hour", five);
        if (usage.Weekly is { } weekly) yield return ("weekly", weekly);
        if (usage.Monthly is { } monthly) yield return ("monthly", monthly);
    }
}
