using System.Text.Json;
using CodexMeter.Core.Formatting;

namespace CodexMeter.Core.Services;

public enum AppTheme { System, Light, Dark }

public enum BackdropKind { Mica, MicaAlt, Acrylic }

public sealed record AppSettings
{
    public AppTheme Theme { get; init; } = AppTheme.System;
    public BackdropKind Backdrop { get; init; } = BackdropKind.Mica;
    public List<string> EnabledProviders { get; init; } = [];
    public List<string> ProviderOrder { get; init; } = [];
    public string SelectedProvider { get; init; } = "codex";
    public Dictionary<string, string> FamilyShown { get; init; } = [];
    public List<string> FamilyViewAll { get; init; } = [];
    public string GrokLogo { get; init; } = Providers.ProviderFamily.LogoGrokBuild;
    public Dictionary<string, string> LiveAccounts { get; init; } = [];
    public UsageDisplayMode DisplayMode { get; init; } = UsageDisplayMode.Remaining;
    public ResetDisplayMode ResetDisplay { get; init; } = ResetDisplayMode.Both;
    public bool Use24HourClock { get; init; }
    public bool ShowPace { get; init; } = true;
    public int RefreshMinutes { get; init; } = 15;
    public bool ShowTrayIcon { get; init; } = true;
    public string LiveProvider { get; init; } = LiveUsage.AutomaticProvider;
    public bool LiveFollowApps { get; init; } = true;
    public List<AppMapping> LiveAppsAdded { get; init; } = [];
    public List<string> LiveAppsOff { get; init; } = [];
    public List<string> LiveAppsRemoved { get; init; } = [];
    public LiveWindowChoice LiveWindow { get; init; } = LiveWindowChoice.Auto;
    public LiveIconStyle LiveIconStyle { get; init; } = LiveIconStyle.Ring;
    public bool CloseToTray { get; init; } = true;
    public bool StartWithWindows { get; init; }
    public bool StartMinimized { get; init; }
    public bool NotifyResets { get; init; } = true;
    public bool NotifyLow { get; init; } = true;
    public int LowThreshold { get; init; } = 15;
    public Models.LowUsageAutoUseMetric LowAlertMetric { get; init; } = Models.LowUsageAutoUseMetric.Both;
    public bool NotifyNewResets { get; init; } = true;
    public bool NotifyExpiringResets { get; init; } = true;
    public bool OnboardingDone { get; init; }
    public string? WhatsNewSeen { get; init; }

    public Dictionary<string, List<string>> SectionOrder { get; init; } = [];
    public Dictionary<string, List<string>> HiddenSections { get; init; } = [];
    public List<string> HistoryOverrides { get; init; } = [];

    public bool AutoUseExpiringResets { get; init; }
    public int AutoUseLeadMinutes { get; init; } = Models.CreditExpiryAutoApply.DefaultLeadMinutes;
    public bool AutoUseWhenLow { get; init; }
    public Models.LowUsageAutoUseMetric AutoUseMetric { get; init; } = Models.LowUsageAutoUseMetric.Both;
    public int AutoUseThreshold { get; init; } = Models.LowUsageAutoUse.DefaultThreshold;
    public string? AutoUseLastToken { get; init; }
    public int AutoUseFiveHourWaitMinutes { get; init; } = Models.LowUsageAutoUse.DefaultWaitMinutes;
    public int AutoUseWeeklyWaitMinutes { get; init; } = Models.LowUsageAutoUse.DefaultWaitMinutes;
    public Models.RefillWait? AutoUseRefillWait { get; init; }

    public Updates.UpdatePreferences Updates { get; init; } = new();
    public bool NotifyUsageBack { get; init; } = true;
    public bool NotifySurpriseRefills { get; init; } = true;
    public Dictionary<string, long> UsedUpLimits { get; init; } = [];
    public bool NotifyNewModels { get; init; } = true;
    public bool ShowPriority { get; init; } = true;
    public List<string> PriorityMeters { get; init; } = [];

    /// <summary>Pinned meters as a sideways shelf (default) or as full cards down the page.</summary>
    public bool PriorityPinnedCarousel { get; init; } = true;
    public bool ShowServiceStatus { get; init; } = true;
    public bool ShowSlowdowns { get; init; } = true;
    public ClaudeResetRules ClaudeResets { get; init; } = new();
    public bool DiagnosticLogging { get; init; }
    public Formatting.PaceSensitivity PaceSensitivity { get; init; }

    public List<string> SectionOrderFor(string providerId) => SectionOrder.GetValueOrDefault(providerId) ?? [];
    public List<string> HiddenSectionsFor(string providerId) => HiddenSections.GetValueOrDefault(providerId) ?? [];

    public string LiveAccountFor(Providers.UsageProvider provider) =>
        LiveAccounts.GetValueOrDefault(Providers.ProviderFamily.Id(provider)) ?? Models.PooledUsage.SameAsApp;

    public AppSettings WithLiveAccount(Providers.UsageProvider provider, string? choice)
    {
        var map = new Dictionary<string, string>(LiveAccounts);
        if (string.IsNullOrEmpty(choice)) map.Remove(Providers.ProviderFamily.Id(provider));
        else map[Providers.ProviderFamily.Id(provider)] = choice;
        return this with { LiveAccounts = map };
    }

    public AppSettings WithSections(string providerId, List<string> order, List<string> hidden) => this with
    {
        SectionOrder = new Dictionary<string, List<string>>(SectionOrder) { [providerId] = order },
        HiddenSections = new Dictionary<string, List<string>>(HiddenSections) { [providerId] = hidden },
    };

    public static readonly int[] RefreshChoices = [5, 15, 30, 60];
    public static readonly int[] LowThresholdChoices = [10, 15, 25, 50];
}

public sealed record ClaudeResetRules
{
    public bool AutoUseExpiring { get; init; }
    public int LeadMinutes { get; init; } = Models.CreditExpiryAutoApply.DefaultLeadMinutes;
    public bool AutoUseWhenLow { get; init; }
    public Models.LowUsageAutoUseMetric Metric { get; init; } = Models.LowUsageAutoUseMetric.Both;
    public int Threshold { get; init; } = Models.LowUsageAutoUse.DefaultThreshold;
    public string? LastExpiryKey { get; init; }
    public string? LastLowToken { get; init; }
    public int FiveHourWaitMinutes { get; init; } = Models.LowUsageAutoUse.DefaultWaitMinutes;
    public int WeeklyWaitMinutes { get; init; } = Models.LowUsageAutoUse.DefaultWaitMinutes;
    public Models.RefillWait? RefillWait { get; init; }
}

public sealed class SettingsStore(string? path)
{
    private AppSettings? current;

    public AppSettings Current => current ??= Load();

    public event EventHandler<AppSettings>? Changed;

    private AppSettings Load()
    {
        if (path is null || !File.Exists(path)) return new AppSettings();
        try
        {
            return JsonSerializer.Deserialize<AppSettings>(File.ReadAllBytes(path), Storage.Options) ?? new AppSettings();
        }
        catch (JsonException)
        {
            return new AppSettings();
        }
    }

    public void Update(Func<AppSettings, AppSettings> change)
    {
        var updated = change(Current);
        if (updated == current) return;
        current = updated;
        if (path is not null)
        {
            Directory.CreateDirectory(Path.GetDirectoryName(path)!);
            var temp = path + ".tmp";
            File.WriteAllBytes(temp, JsonSerializer.SerializeToUtf8Bytes(updated, Storage.Options));
            File.Move(temp, path, overwrite: true);
        }
        Changed?.Invoke(this, updated);
    }
}
