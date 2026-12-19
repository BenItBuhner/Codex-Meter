using CodexMeter.Core.Services;

namespace CodexMeter.Core.Providers;

public static class ProviderFamily
{
    public const string Grok = "grok";
    public const string OpenCode = "opencode";
    public const string LogoGrokBuild = "grok_build";
    public const string LogoGrok = "grok";

    private static readonly IReadOnlyList<UsageProvider> GrokMembers = [UsageProvider.GrokBuild, UsageProvider.Grok];
    private static readonly IReadOnlyList<UsageProvider> OpenCodeMembers = [UsageProvider.OpencodeGo, UsageProvider.OpencodeFree];

    public static IReadOnlyList<UsageProvider> Family(UsageProvider provider) =>
        provider == UsageProvider.GrokBuild || provider == UsageProvider.Grok ? GrokMembers
        : provider == UsageProvider.OpencodeGo || provider == UsageProvider.OpencodeFree ? OpenCodeMembers
        : [provider];

    public static bool IsMerged(UsageProvider provider) => Family(provider).Count > 1;

    public static bool Same(UsageProvider? a, UsageProvider? b) => a is not null && b is not null && Family(a).Contains(b);

    public static UsageProvider Primary(UsageProvider provider) => Family(provider)[0];

    public static string Id(UsageProvider provider)
    {
        var primary = Primary(provider);
        return primary == UsageProvider.GrokBuild ? Grok : primary == UsageProvider.OpencodeGo ? OpenCode : provider.Id;
    }

    public static string Name(UsageProvider provider) => provider.DisplayName;

    public static bool ChoosesAccountKind(UsageProvider provider) => Primary(provider) == UsageProvider.GrokBuild;

    public static UsageProvider? FromFamilyId(string? id)
    {
        var normalized = id?.Trim().ToLowerInvariant();
        return normalized == OpenCode ? UsageProvider.OpencodeGo : UsageProvider.Find(normalized);
    }

    public static List<UsageProvider> Shown(IEnumerable<UsageProvider>? providers, Func<UsageProvider, UsageProvider?>? shownMember = null)
    {
        var result = new List<UsageProvider>();
        var seen = new List<UsageProvider>();
        foreach (var provider in providers ?? [])
        {
            var primary = Primary(provider);
            if (seen.Contains(primary)) continue;
            seen.Add(primary);
            var member = IsMerged(provider) && shownMember is not null ? shownMember(provider) : provider;
            result.Add(member is not null && Same(member, provider) ? member : provider);
        }
        return result;
    }

    public static List<UsageProvider> Expanded(IEnumerable<UsageProvider>? providers)
    {
        var result = new List<UsageProvider>();
        foreach (var provider in providers ?? [])
        {
            if (!result.Contains(provider)) result.Add(provider);
            foreach (var member in Family(provider))
            {
                if (!result.Contains(member)) result.Add(member);
            }
        }
        return result;
    }

    public static bool ContainsFamily(IEnumerable<UsageProvider>? providers, UsageProvider? provider) =>
        providers is not null && provider is not null && Family(provider).Any(providers.Contains);

    public static UsageProvider? MemberIn(IEnumerable<UsageProvider>? providers, UsageProvider? provider)
    {
        if (providers is null || provider is null) return null;
        var list = providers as ICollection<UsageProvider> ?? providers.ToList();
        return list.Contains(provider) ? provider : Family(provider).FirstOrDefault(list.Contains);
    }

    public static UsageProvider ShownMember(UsageProvider provider, string? savedId, IEnumerable<UsageProvider>? signedIn,
        IEnumerable<UsageProvider>? order)
    {
        var members = Family(provider);
        if (members.Count == 1) return provider;
        var primary = members[0];
        if (!ChoosesAccountKind(provider)) return primary;
        var connected = (signedIn ?? []).ToList();
        var usable = members.Where(connected.Contains).ToList();
        var saved = savedId is null ? null : members.LastOrDefault(m => m.Id == savedId.Trim());
        if (usable.Count == 0) return saved ?? primary;
        if (saved is not null && usable.Contains(saved)) return saved;
        if (usable.Count == 1) return usable[0];
        return (order ?? []).FirstOrDefault(usable.Contains) ?? usable[0];
    }

    public static UsageProvider ShownMember(UsageProvider provider, AppSettings settings, IEnumerable<UsageProvider>? signedIn) =>
        IsMerged(provider)
            ? ShownMember(provider, settings.FamilyShown.GetValueOrDefault(Id(provider)), signedIn, UsageProvider.OrderFromIds(settings.ProviderOrder))
            : provider;

    public static UsageProvider Usable(UsageProvider provider, IEnumerable<UsageProvider>? signedIn) =>
        MemberIn(signedIn, provider) ?? provider;

    public static List<UsageProvider> WithEnabled(IEnumerable<UsageProvider>? enabled, UsageProvider provider, bool on)
    {
        var was = (enabled ?? []).ToList();
        var result = new List<UsageProvider>();
        foreach (var candidate in UsageProvider.All)
        {
            var wasOn = was.Contains(candidate);
            if (Same(candidate, provider))
            {
                if (on && (candidate == provider || wasOn)) result.Add(candidate);
            }
            else if (wasOn) result.Add(candidate);
        }
        return result;
    }

    public static AppSettings WithShown(AppSettings settings, UsageProvider member)
    {
        if (!IsMerged(member)) return settings;
        var selected = Same(member, UsageProvider.Find(settings.SelectedProvider));
        return settings with
        {
            FamilyShown = new Dictionary<string, string>(settings.FamilyShown) { [Id(member)] = member.Id },
            SelectedProvider = selected ? member.Id : settings.SelectedProvider,
        };
    }

    public static bool IsViewAll(AppSettings settings, UsageProvider provider) => settings.FamilyViewAll.Contains(Id(provider));

    public static AppSettings WithViewAll(AppSettings settings, UsageProvider provider, bool all)
    {
        var id = Id(provider);
        if (settings.FamilyViewAll.Contains(id) == all) return settings;
        var list = settings.FamilyViewAll.Where(x => x != id).ToList();
        if (all) list.Add(id);
        return settings with { FamilyViewAll = list };
    }

    public static string Logo(string? saved) => saved == LogoGrok ? LogoGrok : LogoGrokBuild;

    public static UsageProvider LogoProvider(UsageProvider provider, string? grokLogo) =>
        Primary(provider) == UsageProvider.GrokBuild
            ? Logo(grokLogo) == LogoGrok ? UsageProvider.Grok : UsageProvider.GrokBuild
            : Primary(provider);

    public static string LogoId(string? providerId, string? grokLogo) =>
        UsageProvider.Find(providerId) is { } provider ? LogoProvider(provider, grokLogo).Id : providerId ?? "";

    public static string SectionsId(UsageProvider provider) => IsMerged(provider) && !ChoosesAccountKind(provider) ? Primary(provider).Id : provider.Id;
}
