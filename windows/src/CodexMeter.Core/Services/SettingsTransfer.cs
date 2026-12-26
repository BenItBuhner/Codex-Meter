using System.Text.Json;
using System.Text.Json.Nodes;

namespace CodexMeter.Core.Services;

public static class SettingsTransfer
{
    public const string Format = "codex_meter_transfer";
    public const int Version = 1;
    public const string Section = "desktop_settings";
    public const int MaxBytes = 1024 * 1024;
    public const string FileName = "codex-meter-settings.json";

    public const string Note = "Codex Meter settings. No accounts, tokens or API keys are included.";

    public static string Export(AppSettings settings, string platform, DateTimeOffset now)
    {
        var portable = Portable(settings);
        var root = new JsonObject
        {
            ["format"] = Format,
            ["version"] = Version,
            ["exported_at"] = now.ToUnixTimeMilliseconds(),
            ["platform"] = platform,
            ["note"] = Note,
            ["sections"] = new JsonObject { [Section] = JsonSerializer.SerializeToNode(portable, Storage.Options) },
        };
        return root.ToJsonString(new JsonSerializerOptions { WriteIndented = true });
    }

    public static AppSettings Import(string? json, AppSettings current)
    {
        if (string.IsNullOrWhiteSpace(json)) throw new FormatException("The file is empty.");
        if (json.Length > MaxBytes) throw new FormatException("The file is too large to be a Codex Meter settings file.");
        JsonObject? root;
        try { root = JsonNode.Parse(json) as JsonObject; }
        catch (JsonException) { throw new FormatException("The file isn't a Codex Meter settings file."); }
        if (root is null || (string?)root["format"] != Format) throw new FormatException("The file isn't a Codex Meter settings file.");
        var version = root["version"] is JsonValue v && v.TryGetValue<int>(out var n) ? n : 0;
        if (version is < 1 or > Version) throw new FormatException("This settings file is from a newer Codex Meter. Update the app and try again.");
        if (root["sections"]?[Section] is not JsonObject section)
            throw new FormatException("This file has no desktop settings. Files exported from the phone apps can only be imported on a phone.");
        AppSettings? imported;
        try { imported = section.Deserialize<AppSettings>(Storage.Options); }
        catch (JsonException) { throw new FormatException("The settings in this file couldn't be read."); }
        if (imported is null) throw new FormatException("The settings in this file couldn't be read.");
        return KeepLocal(Sanitize(imported), current);
    }

    public static AppSettings Portable(AppSettings settings) => settings with
    {
        UsedUpLimits = [],
        AutoUseLastToken = null,
        AutoUseRefillWait = null,
        ClaudeResets = settings.ClaudeResets with { LastExpiryKey = null, LastLowToken = null, RefillWait = null },
        Updates = settings.Updates with { LastCheck = null, LastNotified = null },
        WhatsNewSeen = null,
        StartWithWindows = false,
    };

    private static AppSettings KeepLocal(AppSettings imported, AppSettings current) => imported with
    {
        UsedUpLimits = current.UsedUpLimits,
        AutoUseLastToken = current.AutoUseLastToken,
        AutoUseRefillWait = current.AutoUseRefillWait,
        ClaudeResets = imported.ClaudeResets with
        {
            LastExpiryKey = current.ClaudeResets.LastExpiryKey,
            LastLowToken = current.ClaudeResets.LastLowToken,
            RefillWait = current.ClaudeResets.RefillWait,
        },
        Updates = imported.Updates with { LastCheck = current.Updates.LastCheck, LastNotified = current.Updates.LastNotified },
        StartWithWindows = current.StartWithWindows,
        StartMinimized = current.StartMinimized,
        OnboardingDone = current.OnboardingDone || imported.OnboardingDone,
        WhatsNewSeen = current.WhatsNewSeen,
    };

    private static AppSettings Sanitize(AppSettings s)
    {
        var defaults = new AppSettings();
        return s with
        {
            Theme = Enum.IsDefined(s.Theme) ? s.Theme : defaults.Theme,
            Backdrop = Enum.IsDefined(s.Backdrop) ? s.Backdrop : defaults.Backdrop,
            DisplayMode = Enum.IsDefined(s.DisplayMode) ? s.DisplayMode : defaults.DisplayMode,
            ResetDisplay = Enum.IsDefined(s.ResetDisplay) ? s.ResetDisplay : defaults.ResetDisplay,
            LiveWindow = Enum.IsDefined(s.LiveWindow) ? s.LiveWindow : defaults.LiveWindow,
            LiveIconStyle = Enum.IsDefined(s.LiveIconStyle) ? s.LiveIconStyle : defaults.LiveIconStyle,
            AutoUseMetric = Enum.IsDefined(s.AutoUseMetric) ? s.AutoUseMetric : defaults.AutoUseMetric,
            LowAlertMetric = Enum.IsDefined(s.LowAlertMetric) ? s.LowAlertMetric : defaults.LowAlertMetric,
            PaceSensitivity = Enum.IsDefined(s.PaceSensitivity) ? s.PaceSensitivity : defaults.PaceSensitivity,
            RefreshMinutes = AppSettings.RefreshChoices.Contains(s.RefreshMinutes) ? s.RefreshMinutes : defaults.RefreshMinutes,
            LowThreshold = s.LowThreshold is >= 1 and <= 50 ? s.LowThreshold : defaults.LowThreshold,
            EnabledProviders = s.EnabledProviders ?? [],
            ProviderOrder = s.ProviderOrder ?? [],
            FamilyShown = s.FamilyShown ?? [],
            FamilyViewAll = s.FamilyViewAll ?? [],
            GrokLogo = Providers.ProviderFamily.Logo(s.GrokLogo),
            LiveAccounts = s.LiveAccounts ?? [],
            SectionOrder = s.SectionOrder ?? [],
            HiddenSections = s.HiddenSections ?? [],
            HistoryOverrides = s.HistoryOverrides ?? [],
            PriorityMeters = Models.PriorityMeters.Sanitized(s.PriorityMeters),
            AutoUseFiveHourWaitMinutes = Models.LowUsageAutoUse.NormalizedFiveHourWait(s.AutoUseFiveHourWaitMinutes),
            AutoUseWeeklyWaitMinutes = Models.LowUsageAutoUse.NormalizedWeeklyWait(s.AutoUseWeeklyWaitMinutes),
            ClaudeResets = s.ClaudeResets is { } rules
                ? rules with
                {
                    FiveHourWaitMinutes = Models.LowUsageAutoUse.NormalizedFiveHourWait(rules.FiveHourWaitMinutes),
                    WeeklyWaitMinutes = Models.LowUsageAutoUse.NormalizedWeeklyWait(rules.WeeklyWaitMinutes),
                }
                : new ClaudeResetRules(),
            Updates = s.Updates ?? new Updates.UpdatePreferences(),
        };
    }
}
