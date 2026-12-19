using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Formatting;

public sealed record AppMapping(string App, string ProviderId);

public sealed record AppRule(string App, UsageProvider Provider, bool On, bool BuiltIn, bool Edited)
{
    public string Key => AppMappings.Key(App);
}

public static class AppMappings
{
    public static readonly IReadOnlyList<AppMapping> Defaults =
    [
        new("ChatGPT", UsageProvider.Codex.Id),
        new("Codex", UsageProvider.Codex.Id),
        new("Claude", UsageProvider.ClaudeCode.Id),
        new("Grok Build", UsageProvider.GrokBuild.Id),
        new("Cursor", UsageProvider.GrokBuild.Id),
        new("Windsurf", UsageProvider.Windsurf.Id),
        new("Kiro", UsageProvider.Kiro.Id),
        new("Antigravity", UsageProvider.Antigravity.Id),
        new("Warp", UsageProvider.Warp.Id),
        new("Grok", UsageProvider.Grok.Id),
        new("Grok Bot", UsageProvider.Grok.Id),
        new("Kimi", UsageProvider.Kimi.Id),
    ];

    private static readonly HashSet<string> DefaultKeys = Defaults.Select(d => Key(d.App)).ToHashSet(StringComparer.Ordinal);

    public static string Key(string? app)
    {
        var name = (app ?? "").Trim();
        if (name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) name = name[..^4];
        return string.Concat(name.Where(char.IsLetterOrDigit)).ToLowerInvariant();
    }

    public static bool IsBuiltIn(string app) => DefaultKeys.Contains(Key(app));

    public static IReadOnlyList<AppRule> Resolve(AppSettings settings)
    {
        var added = new Dictionary<string, AppMapping>(StringComparer.Ordinal);
        foreach (var mapping in settings.LiveAppsAdded)
        {
            var key = Key(mapping.App);
            if (key.Length > 0) added[key] = mapping;
        }
        var off = settings.LiveAppsOff.Select(Key).ToHashSet(StringComparer.Ordinal);
        var removed = settings.LiveAppsRemoved.Select(Key).ToHashSet(StringComparer.Ordinal);
        var rules = new List<AppRule>();
        foreach (var builtIn in Defaults)
        {
            var key = Key(builtIn.App);
            if (removed.Contains(key)) continue;
            var edit = added.GetValueOrDefault(key);
            if (UsageProvider.Find(edit?.ProviderId ?? builtIn.ProviderId) is not { } provider) continue;
            rules.Add(new AppRule(edit?.App ?? builtIn.App, provider, !off.Contains(key), BuiltIn: true,
                Edited: edit is not null && edit.ProviderId != builtIn.ProviderId));
        }
        foreach (var (key, mapping) in added)
        {
            if (DefaultKeys.Contains(key) || UsageProvider.Find(mapping.ProviderId) is not { } provider) continue;
            rules.Add(new AppRule(mapping.App.Trim(), provider, !off.Contains(key), BuiltIn: false, Edited: false));
        }
        return rules;
    }

    public static IReadOnlyList<AppRule> Shown(IEnumerable<AppRule> rules, IReadOnlyCollection<UsageProvider> signedIn) =>
        rules.Where(r => !r.BuiltIn || r.Edited || ProviderFamily.ContainsFamily(signedIn, r.Provider)).ToList();

    public static AppSettings Set(AppSettings settings, string app, UsageProvider provider, string? replacing = null)
    {
        var name = app.Trim();
        var key = Key(name);
        if (key.Length == 0) return settings;
        if (replacing is not null && Key(replacing) != key) settings = Remove(settings, replacing);
        var added = settings.LiveAppsAdded.Where(m => Key(m.App) != key).ToList();
        var builtIn = Defaults.FirstOrDefault(d => Key(d.App) == key);
        if (builtIn is null || builtIn.ProviderId != provider.Id) added.Add(new AppMapping(name, provider.Id));
        return settings with
        {
            LiveAppsAdded = added,
            LiveAppsOff = settings.LiveAppsOff.Where(k => Key(k) != key).ToList(),
            LiveAppsRemoved = settings.LiveAppsRemoved.Where(k => Key(k) != key).ToList(),
        };
    }

    public static AppSettings Remove(AppSettings settings, string app)
    {
        var key = Key(app);
        var removed = settings.LiveAppsRemoved.Where(k => Key(k) != key).ToList();
        if (DefaultKeys.Contains(key)) removed.Add(key);
        return settings with
        {
            LiveAppsAdded = settings.LiveAppsAdded.Where(m => Key(m.App) != key).ToList(),
            LiveAppsOff = settings.LiveAppsOff.Where(k => Key(k) != key).ToList(),
            LiveAppsRemoved = removed,
        };
    }

    public static AppSettings SetOn(AppSettings settings, string app, bool on)
    {
        var key = Key(app);
        var off = settings.LiveAppsOff.Where(k => Key(k) != key).ToList();
        if (!on) off.Add(key);
        return settings with { LiveAppsOff = off };
    }

    public static AppSettings RestoreDefaults(AppSettings settings) =>
        settings with { LiveAppsAdded = [], LiveAppsOff = [], LiveAppsRemoved = [] };

    public static bool IsCustomized(AppSettings settings) =>
        settings.LiveAppsAdded.Count > 0 || settings.LiveAppsOff.Count > 0 || settings.LiveAppsRemoved.Count > 0;
}

public sealed class AppMatcher
{
    private static readonly Dictionary<string, UsageProvider> KnownCompanies = new(StringComparer.Ordinal)
    {
        ["anthropic"] = UsageProvider.ClaudeCode,
        ["anysphere"] = UsageProvider.GrokBuild,
        ["spacexai"] = UsageProvider.Grok,
        ["spacexsi"] = UsageProvider.Grok,
        ["xai"] = UsageProvider.Grok,
    };

    private static readonly HashSet<string> CompanySuffixes = new(StringComparer.Ordinal)
    {
        "inc", "incorporated", "llc", "ltd", "limited", "pbc", "corp", "corporation", "co", "company", "gmbh", "plc",
    };

    private static AppMatcher? cached;

    private readonly Dictionary<string, UsageProvider?> rules = new(StringComparer.Ordinal);

    private readonly HashSet<UsageProvider> followed = [];

    public AppMatcher(IEnumerable<AppRule> rules)
    {
        foreach (var rule in rules)
        {
            if (rule.Key.Length == 0) continue;
            this.rules[rule.Key] = rule.On ? rule.Provider : null;
            if (rule.On) followed.Add(rule.Provider);
        }
    }

    public static AppMatcher Default { get; } = new(AppMappings.Resolve(new AppSettings()));

    public AppSettings? Source { get; private init; }

    public static AppMatcher For(AppSettings settings)
    {
        var current = cached;
        if (current is not null && ReferenceEquals(current.Source, settings)) return current;
        current = new AppMatcher(AppMappings.Resolve(settings)) { Source = settings };
        cached = current;
        return current;
    }

    public bool TryMatch(string? appName, out UsageProvider? provider)
    {
        provider = null;
        if (string.IsNullOrWhiteSpace(appName)) return false;
        var name = appName.Trim();
        if (name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) name = name[..^4];
        var words = Words(name);
        for (var count = words.Count; count >= 1; count--)
        {
            if (rules.TryGetValue(string.Concat(words.Take(count)), out provider)) return true;
        }
        return false;
    }

    public UsageProvider? ProviderForApp(string? appName) => TryMatch(appName, out var provider) ? provider : null;

    public UsageProvider? ProviderForApp(string? processName, string? productName, string? companyName)
    {
        if (TryMatch(processName, out var byProcess)) return byProcess;
        if (TryMatch(productName, out var byProduct)) return byProduct;
        return ProviderForCompany(companyName);
    }

    public UsageProvider? ProviderForCompany(string? companyName)
    {
        if (string.IsNullOrWhiteSpace(companyName)) return null;
        var words = Words(companyName);
        while (words.Count > 1 && CompanySuffixes.Contains(words[^1])) words.RemoveAt(words.Count - 1);
        var key = string.Concat(words);
        return key.Length > 0 && KnownCompanies.TryGetValue(key, out var provider) && followed.Contains(provider) ? provider : null;
    }

    private static List<string> Words(string value)
    {
        var words = new List<string>();
        var start = -1;
        for (var i = 0; i <= value.Length; i++)
        {
            var inWord = i < value.Length && char.IsLetterOrDigit(value[i]);
            if (inWord && start < 0) start = i;
            else if (!inWord && start >= 0)
            {
                words.Add(value[start..i].ToLowerInvariant());
                start = -1;
            }
        }
        return words;
    }
}
