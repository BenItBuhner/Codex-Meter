package dev.bennett.codexmeter;

import android.content.Context;
import android.content.SharedPreferences;
import dev.bennett.codexmeter.wear.PhoneWearSync;
import org.json.JSONException;
import org.json.JSONObject;

public final class AppPreferences {
    private static final String KEY_APP_STYLE = "app_surface_style";
    private static final String KEY_APP_THEME = "app_theme";
    private static final String KEY_DASHBOARD_ADDITIONAL_LIMITS = "dashboard_additional_limits";
    private static final String KEY_DASHBOARD_FIVE_HOUR = "dashboard_five_hour";
    private static final String KEY_DASHBOARD_HIDDEN_SECTIONS = "dashboard_hidden_sections";
    private static final String KEY_DASHBOARD_MONTHLY = "dashboard_monthly";
    private static final String KEY_DASHBOARD_RESET_CREDITS = "dashboard_reset_credits";
    private static final String KEY_DASHBOARD_SECTION_ORDER = "dashboard_section_order";
    private static final String KEY_DASHBOARD_SPEND_CONTROL = "dashboard_spend_control";
    private static final String KEY_DASHBOARD_USAGE_CREDITS = "dashboard_usage_credits";
    private static final String KEY_DASHBOARD_USAGE_HISTORY = "dashboard_usage_history";
    private static final String KEY_DASHBOARD_WEEKLY = "dashboard_weekly";
    private static final String KEY_HISTORY_SECTION_OVERRIDES = "history_section_overrides";
    private static final String KEY_MATERIAL_YOU = "material_you";
    private static final String KEY_ONE_UI_9_DESIGN = "one_ui_9_design";
    private static final String KEY_APP_DESIGN = "app_design";
    public static final String DESIGN_CLASSIC = "classic";
    public static final String DESIGN_ONE_UI_9 = "one_ui_9";
    public static final String DESIGN_ONE_UI_9_5 = DesignIds.ONE_UI_9_5;
    public static final String DESIGN_LIQUID_GLASS = DesignIds.LIQUID_GLASS;
    public static final String DESIGN_MATERIAL_3_EXPRESSIVE = DesignIds.MATERIAL_3_EXPRESSIVE;
    private static final String KEY_DESIGN_SUGGESTED = "design_suggested_on_first_run";
    static final String KEY_GLASS_TINT = "glass_tint_level";
    static final String KEY_GLASS_DUO_LAYOUT = "glass_duo_layout";
    static final String KEY_GLASS_DUO_MODE = "glass_duo_mode";
    static final String KEY_GLASS_IOS_VERSION = "glass_ios_version";
    static final String KEY_HAPTICS = "haptics";
    private static final String KEY_ERROR = "last_error";
    private static final String KEY_ERROR_AT = "last_error_at";
    private static final String KEY_OAUTH_PENDING = "oauth_pending";
    private static final String KEY_OAUTH_STARTED_AT = "oauth_started_at";
    private static final String KEY_OAUTH_URL = "oauth_url";
    private static final String KEY_ONBOARDING_COMPLETE = "onboarding_complete";
    private static final String KEY_ONBOARDING_STEP = "onboarding_step";
    private static final String KEY_ONBOARDING_PROVIDERS = "onboarding_providers";
    private static final String KEY_WHATS_NEW_SEEN = "whats_new_seen";
    private static final String KEY_AUTOMATIC_REFRESH = "automatic_refresh";
    private static final String KEY_REFRESH_FAILURES = "refresh_failures";
    private static final String KEY_REFRESH_MINUTES = "refresh_minutes";
    private static final String KEY_REFRESH_ON_LAUNCH = "refresh_on_launch";
    private static final String KEY_RESET_CREDITS = "reset_credits_snapshot";
    private static final String KEY_RESET_ERROR = "reset_credits_error";
    private static final String KEY_RESET_ERROR_AT = "reset_credits_error_at";
    private static final String KEY_SCHEDULER_ERROR = "scheduler_error";
    static final String KEY_SNAPSHOT = "last_snapshot";
    private static final String KEY_HISTORY_FIVE_HOUR = "usage_history_five_hour";
    private static final String KEY_HISTORY_WEEKLY = "usage_history_weekly";
    private static final String KEY_HISTORY_MONTHLY = "usage_history_monthly";
    private static final long OAUTH_STALE_AFTER_MS = 720000;
    private static final String PREFS = "codex_meter_settings_v1";

    private AppPreferences() {
    }

    public static void addChangeListener(Context context, SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs(context).registerOnSharedPreferenceChangeListener(listener);
    }

    public static void removeChangeListener(Context context, SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, 0);
    }

    public static boolean saveSnapshot(Context context, UsageSnapshot usageSnapshot) {
        if (usageSnapshot == null) {
            return false;
        }
        try {
            return prefs(context).edit().putString(KEY_SNAPSHOT, usageSnapshot.toJson().toString()).remove(KEY_ERROR).remove(KEY_ERROR_AT).commit();
        } catch (Exception e) {
            setLastError(context, "Could not cache the latest usage response.");
            return false;
        }
    }

    public static UsageSnapshot loadSnapshot(Context context) {
        String string = prefs(context).getString(KEY_SNAPSHOT, null);
        if (string == null || string.isEmpty()) {
            return null;
        }
        try {
            return ParsedCache.get("snapshot/codex", string,
                    raw -> UsageSnapshot.fromJson(new JSONObject(raw)));
        } catch (Exception e) {
            return null;
        }
    }

    public static void clearReading(Context context) {
        prefs(context).edit().remove(KEY_SNAPSHOT).remove(KEY_ERROR).remove(KEY_ERROR_AT)
                .remove(KEY_RESET_CREDITS).remove(KEY_RESET_ERROR).remove(KEY_RESET_ERROR_AT)
                .remove(KEY_REFRESH_FAILURES).apply();
    }

    static final String[] ACCOUNT_KEYS = {KEY_SNAPSHOT, KEY_ERROR, KEY_ERROR_AT, KEY_RESET_CREDITS,
            KEY_RESET_ERROR, KEY_RESET_ERROR_AT, KEY_HISTORY_FIVE_HOUR, KEY_HISTORY_WEEKLY,
            KEY_HISTORY_MONTHLY, KEY_REFRESH_FAILURES};

    static SharedPreferences accountPrefs(Context context) {
        return prefs(context);
    }

    public static void clearSnapshot(Context context) {
        prefs(context).edit().remove(KEY_SNAPSHOT).remove(KEY_ERROR).remove(KEY_ERROR_AT)
                .remove(KEY_RESET_CREDITS).remove(KEY_RESET_ERROR).remove(KEY_RESET_ERROR_AT)
                .remove(KEY_HISTORY_FIVE_HOUR).remove(KEY_HISTORY_WEEKLY)
                .remove(KEY_HISTORY_MONTHLY)
                .remove(KEY_REFRESH_FAILURES).apply();
        NowBarManager.stop(context);
        NowBarPreferences.clearSuppression(context);
        ResetNotificationManager.clearState(context);
        ResetCreditExpiryScheduler.cancelAll(context);
        ResetCreditExpiryApplyScheduler.cancelAll(context);
        ResetCreditExpiryApplyReceiver.clearState(context);
        PhoneWearSync.pushUsage(context, null);
    }

    public static void setLastError(Context context, String message) {
        if (message == null || message.trim().isEmpty()) {
            clearLastError(context);
        } else {
            prefs(context).edit().putString(KEY_ERROR, Text.clip(Text.orDefault(message, "Refresh failed."), 240)).putLong(KEY_ERROR_AT, System.currentTimeMillis()).apply();
        }
    }

    public static void clearLastError(Context context) {
        prefs(context).edit().remove(KEY_ERROR).remove(KEY_ERROR_AT).apply();
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Object[]> HISTORY_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    public static UsageHistory loadUsageHistory(Context context, String kind) {
        String key = historyKey(kind);
        String stored = prefs(context).getString(key, null);
        if (stored == null || stored.isEmpty()) return UsageHistory.empty(kind);
        Object[] cached = HISTORY_CACHE.get(key);
        if (cached != null && cached[0] == stored) {
            return (UsageHistory) cached[1];
        }
        try {
            UsageHistory parsed = UsageHistory.fromJson(new JSONObject(stored), kind);
            HISTORY_CACHE.put(key, new Object[] {stored, parsed});
            return parsed;
        } catch (Exception ignored) {
            return UsageHistory.empty(kind);
        }
    }

    public static boolean saveUsageHistory(Context context, UsageHistory history) {
        if (history == null) return false;
        try {
            return prefs(context).edit()
                    .putString(historyKey(history.kind), history.toJson().toString()).commit();
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void clearUsageHistory(Context context) {
        prefs(context).edit().remove(KEY_HISTORY_FIVE_HOUR).remove(KEY_HISTORY_WEEKLY)
                .remove(KEY_HISTORY_MONTHLY).apply();
    }

    private static String historyKey(String kind) {
        if (UsageHistory.WEEKLY.equals(kind)) return KEY_HISTORY_WEEKLY;
        if (UsageHistory.MONTHLY.equals(kind)) return KEY_HISTORY_MONTHLY;
        return KEY_HISTORY_FIVE_HOUR;
    }

    public static String getLastError(Context context) {
        return prefs(context).getString(KEY_ERROR, "");
    }

    public static String getVisibleRefreshError(Context context) {
        String lastError = getLastError(context);
        if (lastError.isEmpty()) {
            return "";
        }
        UsageSnapshot snapshot = loadSnapshot(context);
        if (snapshot != null) {
            long errorAt = prefs(context).getLong(KEY_ERROR_AT, 0L);
            if (errorAt <= 0 || errorAt > snapshot.fetchedAtMillis) {
                return Math.max(0L, System.currentTimeMillis() - snapshot.fetchedAtMillis) < 900000 ? "" : lastError;
            }
            clearLastError(context);
            return "";
        }
        return lastError;
    }

    public static boolean saveResetCredits(Context context, ResetCreditsSnapshot resetCreditsSnapshot) {
        if (resetCreditsSnapshot == null) {
            return false;
        }
        try {
            return prefs(context).edit().putString(KEY_RESET_CREDITS, resetCreditsSnapshot.toJson().toString()).remove(KEY_RESET_ERROR).remove(KEY_RESET_ERROR_AT).commit();
        } catch (Exception e) {
            setResetCreditsError(context, "Could not cache ChatGPT reset credits.");
            return false;
        }
    }

    public static ResetCreditsSnapshot loadResetCredits(Context context) {
        ResetCreditsSnapshot savedCredits = null;
        String string = prefs(context).getString(KEY_RESET_CREDITS, null);
        if (string != null && !string.isEmpty()) {
            try {
                savedCredits = ResetCreditsSnapshot.fromJson(new JSONObject(string));
            } catch (JSONException | RuntimeException error) {
                DiagnosticLog.error(context, "storage", "reset_credits_cache_unreadable", error);
            }
        }
        UsageSnapshot snapshot = loadSnapshot(context);
        if (snapshot != null && snapshot.resetCreditsAvailable >= 0) {
            if (savedCredits == null) {
                return ResetCreditsSnapshot.summary(snapshot.resetCreditsAvailable, snapshot.fetchedAtMillis);
            }
            if (snapshot.fetchedAtMillis > savedCredits.fetchedAtMillis && snapshot.resetCreditsAvailable != savedCredits.availableCount) {
                return ResetCreditsSnapshot.summary(snapshot.resetCreditsAvailable, snapshot.fetchedAtMillis);
            }
            return savedCredits;
        }
        return savedCredits;
    }

    public static void setResetCreditsError(Context context, String message) {
        if (message == null || message.trim().isEmpty()) {
            clearResetCreditsError(context);
        } else {
            prefs(context).edit().putString(KEY_RESET_ERROR, Text.clip(Text.orDefault(message, "Reset-credit refresh failed."), 240)).putLong(KEY_RESET_ERROR_AT, System.currentTimeMillis()).apply();
        }
    }

    public static void clearResetCreditsError(Context context) {
        prefs(context).edit().remove(KEY_RESET_ERROR).remove(KEY_RESET_ERROR_AT).apply();
    }

    public static String getResetCreditsError(Context context) {
        return prefs(context).getString(KEY_RESET_ERROR, "");
    }

    public static String getVisibleResetCreditsError(Context context) {
        String resetCreditsError = getResetCreditsError(context);
        if (resetCreditsError.isEmpty()) {
            return "";
        }
        ResetCreditsSnapshot storedCredits = loadResetCredits(context);
        if (storedCredits != null) {
            long errorAt = prefs(context).getLong(KEY_RESET_ERROR_AT, 0L);
            if (errorAt <= 0 || errorAt > storedCredits.fetchedAtMillis) {
                return Math.max(0L, System.currentTimeMillis() - storedCredits.fetchedAtMillis) < 1800000 ? "" : resetCreditsError;
            }
            clearResetCreditsError(context);
            return "";
        }
        return resetCreditsError;
    }

    public static void setSchedulerError(Context context, String message) {
        if (message == null || message.trim().isEmpty()) {
            prefs(context).edit().remove(KEY_SCHEDULER_ERROR).apply();
        } else {
            prefs(context).edit().putString(KEY_SCHEDULER_ERROR, Text.clip(Text.orDefault(message, "Background scheduling is unavailable."), 240)).apply();
        }
    }

    public static String getSchedulerError(Context context) {
        return prefs(context).getString(KEY_SCHEDULER_ERROR, "");
    }

    public static int getRefreshMinutes(Context context) {
        int minutes = prefs(context).getInt(KEY_REFRESH_MINUTES, 30);
        if (validRefresh(minutes)) {
            return minutes;
        }
        return 30;
    }

    public static void setRefreshMinutes(Context context, int minutes) {
        SharedPreferences.Editor editor = prefs(context).edit();
        if (!validRefresh(minutes)) {
            minutes = 30;
        }
        editor.putInt(KEY_REFRESH_MINUTES, minutes).apply();
    }

    public static boolean getAutomaticRefresh(Context context) {
        return prefs(context).getBoolean(KEY_AUTOMATIC_REFRESH, true);
    }

    public static void setAutomaticRefresh(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUTOMATIC_REFRESH, enabled).apply();
    }

    public static int getRefreshFailures(Context context) {
        return Math.max(0, Math.min(3, prefs(context).getInt(KEY_REFRESH_FAILURES, 0)));
    }

    public static void recordRefreshSuccess(Context context) {
        prefs(context).edit().remove(KEY_REFRESH_FAILURES).apply();
    }

    public static void recordRefreshFailure(Context context) {
        int failures = Math.min(3, getRefreshFailures(context) + 1);
        prefs(context).edit().putInt(KEY_REFRESH_FAILURES, failures).apply();
    }

    public static boolean getRefreshOnLaunch(Context context) {
        return prefs(context).getBoolean(KEY_REFRESH_ON_LAUNCH, true);
    }

    public static void setRefreshOnLaunch(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_REFRESH_ON_LAUNCH, enabled).apply();
    }

    public static boolean showDashboardFiveHour(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_FIVE_HOUR, true);
    }

    public static void setShowDashboardFiveHour(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_FIVE_HOUR, show).apply();
    }

    public static boolean showDashboardWeekly(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_WEEKLY, true);
    }

    public static void setShowDashboardWeekly(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_WEEKLY, show).apply();
    }

    public static boolean showDashboardMonthly(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_MONTHLY, true);
    }

    public static void setShowDashboardMonthly(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_MONTHLY, show).apply();
    }

    public static boolean showDashboardSpendControl(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_SPEND_CONTROL, true);
    }

    public static void setShowDashboardSpendControl(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_SPEND_CONTROL, show).apply();
    }

    public static boolean showDashboardAdditionalLimits(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_ADDITIONAL_LIMITS, true);
    }

    public static boolean showDashboardUsageCredits(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_USAGE_CREDITS, true);
    }

    public static void setShowDashboardUsageCredits(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_USAGE_CREDITS, show).apply();
    }

    public static boolean showDashboardUsageHistory(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_USAGE_HISTORY, true);
    }

    public static void setShowDashboardUsageHistory(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_USAGE_HISTORY, show).apply();
    }

    public static boolean showDashboardResetCredits(Context context) {
        return prefs(context).getBoolean(KEY_DASHBOARD_RESET_CREDITS, true);
    }

    public static void setShowDashboardResetCredits(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_DASHBOARD_RESET_CREDITS, show).apply();
    }

    public static String getDashboardHiddenSections(Context context) {
        return prefs(context).getString(KEY_DASHBOARD_HIDDEN_SECTIONS, "");
    }

    public static void setDashboardHiddenSections(Context context, String hiddenCsv) {
        if (hiddenCsv == null || hiddenCsv.trim().isEmpty()) {
            prefs(context).edit().remove(KEY_DASHBOARD_HIDDEN_SECTIONS).apply();
        } else {
            prefs(context).edit().putString(KEY_DASHBOARD_HIDDEN_SECTIONS, hiddenCsv).apply();
        }
    }

    public static boolean isDashboardSectionHidden(Context context, String key) {
        return DashboardSections.isHidden(getDashboardHiddenSections(context), key);
    }

    public static void setDashboardSectionHidden(Context context, String key, boolean hidden) {
        setDashboardHiddenSections(context,
                DashboardSections.setHidden(getDashboardHiddenSections(context), key, hidden));
    }

    public static String getHistorySectionOverrides(Context context) {
        return prefs(context).getString(KEY_HISTORY_SECTION_OVERRIDES, "");
    }

    public static void setHistorySectionOverrides(Context context, String overridesCsv) {
        if (overridesCsv == null || overridesCsv.trim().isEmpty()) {
            prefs(context).edit().remove(KEY_HISTORY_SECTION_OVERRIDES).apply();
        } else {
            prefs(context).edit().putString(KEY_HISTORY_SECTION_OVERRIDES, overridesCsv).apply();
        }
    }

    public static boolean isHistorySectionVisible(Context context, String key) {
        return HistorySections.isVisible(getHistorySectionOverrides(context), key);
    }

    public static void setHistorySectionVisible(Context context, String key, boolean visible) {
        setHistorySectionOverrides(context,
                HistorySections.setVisible(getHistorySectionOverrides(context), key, visible));
    }

    public static void setDashboardVisibility(Context context, boolean fiveHour,
            boolean weekly, boolean monthly, boolean additionalLimits, boolean usageCredits,
            boolean resetCredits, boolean usageHistory) {
        prefs(context).edit()
                .putBoolean(KEY_DASHBOARD_FIVE_HOUR, fiveHour)
                .putBoolean(KEY_DASHBOARD_WEEKLY, weekly)
                .putBoolean(KEY_DASHBOARD_MONTHLY, monthly)
                .putBoolean(KEY_DASHBOARD_ADDITIONAL_LIMITS, additionalLimits)
                .putBoolean(KEY_DASHBOARD_USAGE_CREDITS, usageCredits)
                .putBoolean(KEY_DASHBOARD_RESET_CREDITS, resetCredits)
                .putBoolean(KEY_DASHBOARD_USAGE_HISTORY, usageHistory)
                .apply();
    }

    public static String getDashboardOrder(Context context) {
        return prefs(context).getString(KEY_DASHBOARD_SECTION_ORDER, "");
    }

    public static void setDashboardOrder(Context context, java.util.List<String> order) {
        String csv = DashboardSections.serialize(order);
        if (csv.isEmpty()) {
            prefs(context).edit().remove(KEY_DASHBOARD_SECTION_ORDER).apply();
        } else {
            prefs(context).edit().putString(KEY_DASHBOARD_SECTION_ORDER, csv).apply();
        }
    }

    private static boolean validRefresh(int minutes) {
        return minutes == 5 || minutes == 10 || minutes == 15 || minutes == 30 || minutes == 60 || minutes == 120;
    }

    public static String getAppTheme(Context context) {
        String string = prefs(context).getString(KEY_APP_THEME, WidgetOptions.THEME_SYSTEM);
        return (WidgetOptions.THEME_DARK.equals(string) || WidgetOptions.THEME_LIGHT.equals(string)) ? string : WidgetOptions.THEME_SYSTEM;
    }

    public static void setAppTheme(Context context, String theme) {
        if (!WidgetOptions.THEME_DARK.equals(theme) && !WidgetOptions.THEME_LIGHT.equals(theme)) {
            theme = WidgetOptions.THEME_SYSTEM;
        }
        prefs(context).edit().putString(KEY_APP_THEME, theme).commit();
    }

    public static boolean isMaterialYouEnabled(Context context) {
        return prefs(context).getBoolean(KEY_MATERIAL_YOU, false);
    }

    public static void setMaterialYouEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_MATERIAL_YOU, enabled).commit();
    }

    public static String getDesign(Context context) {
        SharedPreferences prefs = prefs(context);
        String saved = prefs.getString(KEY_APP_DESIGN, null);
        String design = DesignIds.normalize(saved, prefs.getBoolean(KEY_ONE_UI_9_DESIGN, false),
                isOneUi95Available());
        if (saved != null && !saved.equals(design) && DesignIds.isLiquidGlass(saved)) {
            SharedPreferences.Editor edit = prefs.edit().putString(KEY_APP_DESIGN, design);
            if (DesignIds.LIQUID_GLASS_IOS_27.equals(saved) && !prefs.contains(KEY_GLASS_IOS_VERSION)) {
                edit.putString(KEY_GLASS_IOS_VERSION, dev.bennett.codexmeter.glass.GlassLook.IOS_27);
            }
            edit.apply();
        }
        return design;
    }

    public static void setDesign(Context context, String design) {
        design = DesignIds.forSave(design, isOneUi95Available());
        prefs(context).edit()
                .putString(KEY_APP_DESIGN, design)
                .putBoolean(KEY_ONE_UI_9_DESIGN, DesignIds.isOneUi9Family(design))
                .commit();
    }

    public static boolean isOneUi9Design(Context context) {
        return DesignIds.isOneUi9Family(getDesign(context));
    }

    public static boolean isOneUi95Available() {
        return BuildConfig.ONE_UI_9_5_AVAILABLE;
    }

    public static boolean isOneUi95Design(Context context) {
        return DESIGN_ONE_UI_9_5.equals(getDesign(context));
    }

    public static void setOneUi9Design(Context context, boolean enabled) {
        setDesign(context, enabled ? DESIGN_ONE_UI_9 : DESIGN_CLASSIC);
    }

    public static boolean isLiquidGlassDesign(Context context) {
        return DesignIds.isLiquidGlass(getDesign(context));
    }

    public static boolean isMaterialExpressiveDesign(Context context) {
        return DesignIds.isMaterialExpressive(getDesign(context));
    }

    static String applyFirstRunDesignSuggestion(Context context) {
        SharedPreferences prefs = prefs(context);
        if (prefs.contains(KEY_DESIGN_SUGGESTED) || prefs.contains(KEY_APP_DESIGN)
                || prefs.contains(KEY_ONE_UI_9_DESIGN) || isOnboardingComplete(context)
                || getOnboardingStep(context) > OnboardingFlow.STEP_WELCOME) {
            return null;
        }
        String suggested = DesignIds.suggestFor(android.os.Build.MANUFACTURER,
                android.os.Build.BRAND, oneUiVersion(), isOneUi95Available());
        prefs.edit().putString(KEY_DESIGN_SUGGESTED, suggested == null ? "" : suggested).commit();
        if (suggested != null && !suggested.equals(getDesign(context))) {
            setDesign(context, suggested);
            return suggested;
        }
        return null;
    }

    static String firstRunSuggestedDesign(Context context) {
        String suggested = prefs(context).getString(KEY_DESIGN_SUGGESTED, "");
        return suggested.isEmpty() || !suggested.equals(getDesign(context)) ? null : suggested;
    }

    private static int oneUiVersion() {
        try {
            Class<?> props = Class.forName("android.os.SystemProperties");
            Object value = props.getMethod("get", String.class, String.class)
                    .invoke(null, "ro.build.version.oneui", "");
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Throwable e) {
            return 0;
        }
    }

    public static int getGlassTintLevel(Context context) {
        return Math.max(0, Math.min(100, prefs(context).getInt(KEY_GLASS_TINT, 25)));
    }

    public static void setGlassTintLevel(Context context, int level) {
        prefs(context).edit().putInt(KEY_GLASS_TINT, Math.max(0, Math.min(100, level))).apply();
    }

    public static String getHaptics(Context context) {
        return AppHaptics.normalize(prefs(context).getString(KEY_HAPTICS, AppHaptics.LIGHT));
    }

    public static void setHaptics(Context context, String level) {
        prefs(context).edit().putString(KEY_HAPTICS, AppHaptics.normalize(level)).apply();
    }

    public static String getGlassDuoMode(Context context) {
        SharedPreferences prefs = prefs(context);
        String mode = prefs.getString(KEY_GLASS_DUO_MODE, null);
        if ("off".equals(mode) || "wide".equals(mode) || "always".equals(mode)) {
            return mode;
        }
        return prefs.getBoolean(KEY_GLASS_DUO_LAYOUT, true) ? "wide" : "off";
    }

    /** Liquid Glass's iOS look: "ios26.4" (the default) or "ios27" */
    public static String getGlassIosVersion(Context context) {
        return dev.bennett.codexmeter.glass.GlassLook.version(
                prefs(context).getString(KEY_GLASS_IOS_VERSION, null));
    }

    public static void setGlassIosVersion(Context context, String version) {
        prefs(context).edit().putString(KEY_GLASS_IOS_VERSION,
                dev.bennett.codexmeter.glass.GlassLook.version(version)).apply();
    }

    public static void setGlassDuoMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_GLASS_DUO_MODE, mode).apply();
    }

    public static String getAppStyle(Context context) {
        return WidgetOptions.SURFACE_ONE_UI;
    }

    public static void setAppStyle(Context context, String style) {
        prefs(context).edit().putString(KEY_APP_STYLE, WidgetOptions.SURFACE_ONE_UI).apply();
    }

    public static WidgetOptions loadDefaultWidgetOptions(Context context) {
        SharedPreferences settings = prefs(context);
        return normalizeLoaded(new WidgetOptions(
                settings.getString("default_style", WidgetOptions.STYLE_AUTO),
                settings.getString("default_density", "auto"),
                settings.getString("default_surface_style", WidgetOptions.SURFACE_ONE_UI),
                settings.getString("default_graphic_scale", "auto"),
                settings.getString("default_theme", WidgetOptions.THEME_SYSTEM),
                settings.getString("default_accent", WidgetOptions.ACCENT_BLUE),
                settings.getInt("default_opacity", 88),
                settings.getString("default_reset_mode", WidgetOptions.RESET_ABSOLUTE),
                settings.getString("default_display_mode", WidgetOptions.DISPLAY_REMAINING),
                settings.getString("default_metric_mode", WidgetOptions.METRIC_BOTH),
                false,
                settings.getBoolean("default_show_plan", false),
                settings.getBoolean("default_show_updated", false),
                settings.getBoolean("default_show_refresh", true),
                settings.getBoolean("default_show_reset_credits", false),
                settings.getBoolean("default_show_reset_action", false))
                .withPercentSymbol(settings.getBoolean(
                        "default_show_percent_symbol", true))
                .withVisibleMeters(settings.getString("default_visible_meters", "")));
    }

    public static void saveDefaultWidgetOptions(Context context, WidgetOptions widgetOptions) {
        prefs(context).edit()
                .putString("default_style", widgetOptions.layout)
                .putString("default_layout", widgetOptions.layout)
                .putString("default_density", widgetOptions.density)
                .putString("default_surface_style", widgetOptions.surfaceStyle)
                .putString("default_graphic_scale", widgetOptions.graphicScale)
                .putString("default_theme", widgetOptions.theme)
                .putString("default_accent", widgetOptions.accent)
                .putInt("default_opacity", widgetOptions.opacity)
                .putString("default_reset_mode", widgetOptions.resetMode)
                .putString("default_display_mode", widgetOptions.displayMode)
                .putString("default_metric_mode", widgetOptions.metricMode)
                .putString("default_visible_meters", widgetOptions.visibleMeters)
                .putBoolean("default_show_title", widgetOptions.showTitle)
                .putBoolean("default_show_plan", widgetOptions.showPlan)
                .putBoolean("default_show_updated", widgetOptions.showUpdated)
                .putBoolean("default_show_refresh", widgetOptions.showRefresh)
                .putBoolean("default_show_reset_credits", widgetOptions.showResetCredits)
                .putBoolean("default_show_reset_action", widgetOptions.showResetAction)
                .putBoolean("default_show_percent_symbol", widgetOptions.showPercentSymbol)
                .apply();
    }

    public static WidgetOptions loadWidgetOptions(Context context, int widgetId) {
        if (widgetId == 0) {
            return loadDefaultWidgetOptions(context);
        }
        SharedPreferences settings = prefs(context);
        WidgetOptions widgetOptionsLoadDefaultWidgetOptions = loadDefaultWidgetOptions(context);
        String prefix = "widget_" + widgetId + "_";
        return normalizeLoaded(new WidgetOptions(
                settings.getString(prefix + "style",
                        widgetOptionsLoadDefaultWidgetOptions.layout),
                settings.getString(prefix + "density",
                        widgetOptionsLoadDefaultWidgetOptions.density),
                settings.getString(prefix + "surface_style",
                        widgetOptionsLoadDefaultWidgetOptions.surfaceStyle),
                settings.getString(prefix + "graphic_scale",
                        widgetOptionsLoadDefaultWidgetOptions.graphicScale),
                settings.getString(prefix + "theme",
                        widgetOptionsLoadDefaultWidgetOptions.theme),
                settings.getString(prefix + "accent",
                        widgetOptionsLoadDefaultWidgetOptions.accent),
                settings.getInt(prefix + "opacity",
                        widgetOptionsLoadDefaultWidgetOptions.opacity),
                settings.getString(prefix + "reset_mode",
                        widgetOptionsLoadDefaultWidgetOptions.resetMode),
                settings.getString(prefix + "display_mode",
                        widgetOptionsLoadDefaultWidgetOptions.displayMode),
                settings.getString(prefix + "metric_mode",
                        widgetOptionsLoadDefaultWidgetOptions.metricMode),
                false,
                settings.getBoolean(prefix + "show_plan",
                        widgetOptionsLoadDefaultWidgetOptions.showPlan),
                settings.getBoolean(prefix + "show_updated",
                        widgetOptionsLoadDefaultWidgetOptions.showUpdated),
                settings.getBoolean(prefix + "show_refresh",
                        widgetOptionsLoadDefaultWidgetOptions.showRefresh),
                settings.getBoolean(prefix + "show_reset_credits",
                        widgetOptionsLoadDefaultWidgetOptions.showResetCredits),
                settings.getBoolean(prefix + "show_reset_action",
                        widgetOptionsLoadDefaultWidgetOptions.showResetAction))
                .withPercentSymbol(settings.getBoolean(prefix + "show_percent_symbol",
                        widgetOptionsLoadDefaultWidgetOptions.showPercentSymbol))
                .withVisibleMeters(settings.getString(prefix + "visible_meters",
                        widgetOptionsLoadDefaultWidgetOptions.visibleMeters)))
                .withTwoToneBars(settings.getBoolean(prefix + "two_tone_bars", false))
                .withAccounts(settings.getString(prefix + "accounts", ""));
    }

    public static String getWidgetTapAction(Context context, int appWidgetId) {
        if (appWidgetId == 0) {
            return WidgetOptions.TAP_OPEN_APP;
        }
        return WidgetOptions.normalizeTapAction(
                prefs(context).getString("widget_" + appWidgetId + "_tap_action",
                        WidgetOptions.TAP_OPEN_APP));
    }

    public static void saveWidgetTapAction(Context context, int appWidgetId, String action) {
        if (appWidgetId != 0) {
            prefs(context).edit().putString("widget_" + appWidgetId + "_tap_action",
                    WidgetOptions.normalizeTapAction(action)).apply();
        }
    }

    private static WidgetOptions normalizeLoaded(WidgetOptions options) {
        return new WidgetOptions(options.layout, WidgetOptions.DENSITY_AUTO,
                WidgetOptions.SURFACE_ONE_UI, "auto", options.theme, options.accent,
                options.opacity, WidgetOptions.RESET_HIDDEN, options.displayMode, options.metricMode,
                false, false, false, false, false, false)
                .withPercentSymbol(options.showPercentSymbol)
                .withVisibleMeters(options.visibleMeters);
    }

    public static void saveWidgetOptions(Context context, int widgetId, WidgetOptions widgetOptions) {
        String prefix = "widget_" + widgetId + "_";
        String metricMode = metricModeFromVisible(widgetOptions.effectiveVisibleMeters());
        prefs(context).edit()
                .putString(prefix + "style", widgetOptions.layout)
                .putString(prefix + "layout", widgetOptions.layout)
                .putString(prefix + "density", widgetOptions.density)
                .putString(prefix + "surface_style", widgetOptions.surfaceStyle)
                .putString(prefix + "graphic_scale", widgetOptions.graphicScale)
                .putString(prefix + "theme", widgetOptions.theme)
                .putString(prefix + "accent", widgetOptions.accent)
                .putInt(prefix + "opacity", widgetOptions.opacity)
                .putString(prefix + "reset_mode", widgetOptions.resetMode)
                .putString(prefix + "display_mode", widgetOptions.displayMode)
                .putString(prefix + "metric_mode", metricMode)
                .putString(prefix + "visible_meters", widgetOptions.visibleMeters)
                .putBoolean(prefix + "show_title", widgetOptions.showTitle)
                .putBoolean(prefix + "show_plan", widgetOptions.showPlan)
                .putBoolean(prefix + "show_updated", widgetOptions.showUpdated)
                .putBoolean(prefix + "show_refresh", widgetOptions.showRefresh)
                .putBoolean(prefix + "show_reset_credits", widgetOptions.showResetCredits)
                .putBoolean(prefix + "show_reset_action", widgetOptions.showResetAction)
                .putBoolean(prefix + "show_percent_symbol", widgetOptions.showPercentSymbol)
                .putBoolean(prefix + "two_tone_bars", widgetOptions.twoToneBars)
                .putString(prefix + "accounts", widgetOptions.accounts)
                .apply();
    }

    private static String metricModeFromVisible(String visibleCsv) {
        java.util.List<String> keys = WidgetMeters.parse(visibleCsv);
        boolean five = WidgetMeters.contains(keys, WidgetMeters.FIVE_HOUR);
        boolean weekly = WidgetMeters.contains(keys, WidgetMeters.WEEKLY);
        if (five && !weekly) {
            return WidgetOptions.METRIC_FIVE_HOUR;
        }
        if (weekly && !five) {
            return WidgetOptions.METRIC_WEEKLY;
        }
        return WidgetOptions.METRIC_BOTH;
    }

    public static void deleteWidgetOptions(Context context, int widgetId) {
        String prefix = "widget_" + widgetId + "_";
        SharedPreferences.Editor editor = prefs(context).edit();
        for (String key : new String[]{"style", "layout", "density", "surface_style",
                "graphic_scale", "theme", "accent", "opacity", "reset_mode", "display_mode",
                "metric_mode", "visible_meters", "show_title", "show_plan", "show_updated",
                "show_refresh", "show_reset_credits", "show_reset_action", "show_percent_symbol",
                "tap_action", "two_tone_bars", "accounts"}) {
            editor.remove(prefix + key);
        }
        editor.apply();
    }

    public static LockWidgetOptions loadLockWidgetOptions(Context context, int widgetId) {
        if (widgetId == 0) {
            return LockWidgetOptions.defaults();
        }
        SharedPreferences settings = prefs(context);
        String prefix = "lock_widget_" + widgetId + "_";
        return new LockWidgetOptions(
                settings.getString(prefix + "metric_mode", "both"),
                settings.getBoolean(prefix + "show_reset_credits", false),
                settings.getBoolean(prefix + "show_reset_action", false),
                settings.getBoolean(prefix + "show_countdown", true),
                settings.getString(prefix + "visible_meters", ""))
                .withAccounts(settings.getString(prefix + "accounts", ""));
    }

    public static void saveLockWidgetOptions(Context context, int widgetId, LockWidgetOptions lockWidgetOptions) {
        if (widgetId != 0 && lockWidgetOptions != null) {
            String prefix = "lock_widget_" + widgetId + "_";
            prefs(context).edit()
                    .putString(prefix + "metric_mode", lockWidgetOptions.metricMode)
                    .putBoolean(prefix + "show_reset_credits", lockWidgetOptions.showResetCredits)
                    .putBoolean(prefix + "show_reset_action", lockWidgetOptions.showResetAction)
                    .putBoolean(prefix + "show_countdown", lockWidgetOptions.showCountdown)
                    .putString(prefix + "visible_meters", lockWidgetOptions.visibleMeters)
                    .putString(prefix + "accounts", lockWidgetOptions.accounts)
                    .apply();
        }
    }

    public static void deleteLockWidgetOptions(Context context, int widgetId) {
        String prefix = "lock_widget_" + widgetId + "_";
        prefs(context).edit()
                .remove(prefix + "metric_mode")
                .remove(prefix + "show_reset_credits")
                .remove(prefix + "show_reset_action")
                .remove(prefix + "show_countdown")
                .remove(prefix + "visible_meters")
                .remove(prefix + "accounts")
                .apply();
    }

    public static void setOAuthPending(Context context, boolean pending, String url) {
        SharedPreferences.Editor editor = prefs(context).edit()
                .putBoolean(KEY_OAUTH_PENDING, pending)
                .putString(KEY_OAUTH_URL, url == null ? "" : url);
        if (pending) {
            editor.putLong(KEY_OAUTH_STARTED_AT, System.currentTimeMillis());
        } else {
            editor.remove(KEY_OAUTH_STARTED_AT);
        }
        editor.apply();
    }

    public static boolean isOAuthPending(Context context) {
        SharedPreferences settings = prefs(context);
        if (!settings.getBoolean(KEY_OAUTH_PENDING, false)) {
            return false;
        }
        long startedAt = settings.getLong(KEY_OAUTH_STARTED_AT, 0L);
        if (startedAt <= 0 || System.currentTimeMillis() - startedAt > OAUTH_STALE_AFTER_MS) {
            setOAuthPending(context, false, "");
            return false;
        }
        return true;
    }

    public static String getOAuthUrl(Context context) {
        return isOAuthPending(context) ? prefs(context).getString(KEY_OAUTH_URL, "") : "";
    }

    public static boolean isOnboardingComplete(Context context) {
        return prefs(context).getBoolean(KEY_ONBOARDING_COMPLETE, false);
    }

    public static int getOnboardingStep(Context context) {
        return prefs(context).getInt(KEY_ONBOARDING_STEP, OnboardingFlow.STEP_WELCOME);
    }

    public static void setOnboardingStep(Context context, int step) {
        prefs(context).edit().putInt(KEY_ONBOARDING_STEP, step).apply();
    }

    public static java.util.List<UsageProvider> getOnboardingProviders(Context context) {
        java.util.List<UsageProvider> chosen = new java.util.ArrayList<>();
        String saved = prefs(context).getString(KEY_ONBOARDING_PROVIDERS, "");
        for (UsageProvider provider : UsageProvider.values()) {
            for (String id : saved.split(",")) {
                if (provider.id.equals(id.trim())) {
                    chosen.add(provider);
                    break;
                }
            }
        }
        return chosen;
    }

    public static void setOnboardingProviders(Context context,
            java.util.List<UsageProvider> providers) {
        StringBuilder ids = new StringBuilder();
        for (UsageProvider provider : providers) {
            if (ids.length() > 0) ids.append(',');
            ids.append(provider.id);
        }
        prefs(context).edit().putString(KEY_ONBOARDING_PROVIDERS, ids.toString()).apply();
    }

    public static void completeOnboarding(Context context) {
        prefs(context).edit()
                .putBoolean(KEY_ONBOARDING_COMPLETE, true)
                .remove(KEY_ONBOARDING_STEP)
                .remove(KEY_ONBOARDING_PROVIDERS)
                .apply();
    }

    public static String getWhatsNewSeen(Context context) {
        return prefs(context).getString(KEY_WHATS_NEW_SEEN, null);
    }

    public static void markWhatsNewSeen(Context context) {
        prefs(context).edit().putString(KEY_WHATS_NEW_SEEN, WhatsNew.RELEASE).apply();
    }
}
