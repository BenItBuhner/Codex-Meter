package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import dev.bennett.codexmeter.wear.PhoneWearSync;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;

@SuppressLint("ApplySharedPref")
public final class ProviderPreferences {
    private static final String PREFS = "codex_meter_providers_v1";
    private static final String KEY_SELECTED = "selected_provider";
    private static final String KEY_ENABLED = "enabled_providers";
    private static final String KEY_ORDER = "provider_order";
    private static final String KEY_FAMILY_SHOWN = "family_shown_";
    private static final String KEY_FAMILY_VIEW = "family_view_";
    private static final String KEY_GROK_LOGO = "grok_logo";
    private static volatile String grokLogo;
    private static final String KEY_PENDING_SIGN_IN = "pending_sign_in_provider";
    private static final String SUFFIX_SNAPSHOT = "_snapshot";
    private static final String SUFFIX_ERROR = "_error";
    private static final String SUFFIX_ERROR_AT = "_error_at";
    private static final String SUFFIX_EMAIL = "_email";
    private static final String SUFFIX_HISTORY = "_history_";
    private static final String SUFFIX_RATE_LIMITED_AT = "_rate_limited_at";
    private static final String SUFFIX_SAVED_RESETS = "_saved_resets";
    private static final String SUFFIX_ORGANIZATION = "_organization";
    private static final String SUFFIX_GRANTED_SCOPE = "_granted_scope";
    private static final String SUFFIX_SCOPE_UPGRADE_AT = "_scope_upgrade_at";
    private static final String SUFFIX_SAVED_RESET_ATTEMPT = "_saved_reset_attempt_";
    private static final String KEY_WIDGET_PROVIDER = "widget_provider_";
    private static final String SUFFIX_DASHBOARD_ORDER = "_dashboard_order";
    private static final String SUFFIX_DASHBOARD_HIDDEN = "_dashboard_hidden";

    private ProviderPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean watchesStatus(Context context, ProviderStatusSources.Source source) {
        return prefs(context).getBoolean("watch_status_" + source.id, false);
    }

    static void setWatchStatus(Context context, ProviderStatusSources.Source source, boolean enabled) {
        prefs(context).edit().putBoolean("watch_status_" + source.id, enabled).apply();
    }

    public static UsageProvider getSelected(Context context) {
        return UsageProvider.visibleSelection(
                shown(context, UsageProvider.fromId(prefs(context).getString(KEY_SELECTED, null))),
                getEnabled(context));
    }

    public static boolean isEnabled(Context context, UsageProvider provider) {
        return ProviderFamily.containsFamily(storedEnabled(context), provider);
    }

    public static List<UsageProvider> getEnabled(Context context) {
        return ProviderFamily.shown(storedEnabled(context), member -> shown(context, member));
    }

    public static UsageProvider shown(Context context, UsageProvider provider) {
        if (provider == null || !ProviderFamily.isMerged(provider)) return provider;
        if (!ProviderFamily.choosesAccountKind(provider)) return ProviderFamily.primary(provider);
        List<UsageProvider> signedIn = new ArrayList<>();
        for (UsageProvider member : ProviderFamily.family(provider)) {
            if (SecureTokenStore.isSignedIn(context, member)) signedIn.add(member);
        }
        return ProviderFamily.shownMember(provider,
                prefs(context).getString(KEY_FAMILY_SHOWN + ProviderFamily.id(provider), null),
                signedIn, storedOrder(context));
    }

    public static void setShown(Context context, UsageProvider member) {
        if (member == null || !ProviderFamily.isMerged(member)) return;
        boolean selected = ProviderFamily.same(member,
                UsageProvider.fromId(prefs(context).getString(KEY_SELECTED, null)));
        SharedPreferences.Editor editor = prefs(context).edit()
                .putString(KEY_FAMILY_SHOWN + ProviderFamily.id(member), member.id);
        if (selected) editor.putString(KEY_SELECTED, member.id);
        editor.commit();
        SecureTokenStore.CHANGES.incrementAndGet();
        PhoneWearSync.pushProviders(context);
    }

    public static boolean isFamilyViewAll(Context context, UsageProvider provider) {
        return provider != null && "all".equals(prefs(context).getString(
                KEY_FAMILY_VIEW + ProviderFamily.id(provider), null));
    }

    public static void setFamilyViewAll(Context context, UsageProvider provider, boolean all) {
        SharedPreferences.Editor editor = prefs(context).edit();
        if (all) {
            editor.putString(KEY_FAMILY_VIEW + ProviderFamily.id(provider), "all");
        } else {
            editor.remove(KEY_FAMILY_VIEW + ProviderFamily.id(provider));
        }
        editor.commit();
    }

    public static UsageProvider usable(Context context, UsageProvider provider) {
        if (provider == null || SecureTokenStore.isSignedIn(context, provider)) return provider;
        for (UsageProvider member : ProviderFamily.family(provider)) {
            if (SecureTokenStore.isSignedIn(context, member)) return member;
        }
        return provider;
    }

    public static boolean isAvailable(Context context, UsageProvider provider) {
        if (provider == null) return false;
        for (UsageProvider member : ProviderFamily.family(provider)) {
            if (SecureTokenStore.isSignedIn(context, member)) return true;
        }
        return false;
    }

    public static String getGrokLogo(Context context) {
        String logo = ProviderFamily.logo(prefs(context).getString(KEY_GROK_LOGO, null));
        grokLogo = logo;
        return logo;
    }

    public static void setGrokLogo(Context context, String logo) {
        String value = ProviderFamily.logo(logo);
        grokLogo = value;
        prefs(context).edit().putString(KEY_GROK_LOGO, value).commit();
    }

    static String cachedGrokLogo() {
        return ProviderFamily.logo(grokLogo);
    }

    private static List<UsageProvider> storedEnabled(Context context) {
        String saved = prefs(context).getString(KEY_ENABLED, null);
        if (saved == null || saved.trim().isEmpty()) {
            List<UsageProvider> signedIn = new ArrayList<>();
            for (UsageProvider provider : UsageProvider.values()) {
                if (SecureTokenStore.isSignedIn(context, provider)) signedIn.add(provider);
            }
            List<UsageProvider> initial = UsageProvider.migrationDefault(signedIn);
            prefs(context).edit().putString(KEY_ENABLED, ids(initial)).apply();
            return UsageProvider.inOrder(initial, storedOrder(context));
        }
        return UsageProvider.inOrder(UsageProvider.enabledFromIds(
                new ArrayList<>(Arrays.asList(saved.split(","))),
                UsageProvider.migrationDefault(null)), storedOrder(context));
    }

    public static void setEnabledProviders(Context context, List<UsageProvider> providers) {
        if (providers == null || providers.isEmpty()) return;
        prefs(context).edit().putString(KEY_ENABLED, ids(providers)).apply();
        PhoneWearSync.pushProviders(context);
    }

    public static List<UsageProvider> getOrder(Context context) {
        return ProviderFamily.shown(storedOrder(context), member -> shown(context, member));
    }

    private static List<UsageProvider> storedOrder(Context context) {
        String saved = prefs(context).getString(KEY_ORDER, null);
        return UsageProvider.orderFromIds(saved == null ? null
                : new ArrayList<>(Arrays.asList(saved.split(","))));
    }

    public static void setOrder(Context context, List<UsageProvider> order) {
        prefs(context).edit().putString(KEY_ORDER, ids(ProviderFamily.expanded(order))).apply();
        PhoneWearSync.pushProviders(context);
    }

    private static String ids(List<UsageProvider> providers) {
        StringBuilder ids = new StringBuilder();
        for (UsageProvider provider : providers) {
            if (ids.length() > 0) ids.append(',');
            ids.append(provider.id);
        }
        return ids.toString();
    }

    public static boolean setEnabled(Context context, UsageProvider provider, boolean on) {
        List<UsageProvider> updated = ProviderFamily.withEnabled(storedEnabled(context),
                provider, on);
        if (updated.isEmpty() || ProviderFamily.containsFamily(updated, provider) != on) {
            return false;
        }
        prefs(context).edit().putString(KEY_ENABLED, ids(updated)).apply();
        PhoneWearSync.pushProviders(context);
        return true;
    }

    public static String getDashboardOrder(Context context, UsageProvider provider) {
        if (provider == UsageProvider.CODEX) return AppPreferences.getDashboardOrder(context);
        return prefs(context).getString(provider.id + SUFFIX_DASHBOARD_ORDER, "");
    }

    public static void setDashboardOrder(Context context, UsageProvider provider,
            List<String> order) {
        if (provider == UsageProvider.CODEX) {
            AppPreferences.setDashboardOrder(context, order);
            return;
        }
        prefs(context).edit().putString(provider.id + SUFFIX_DASHBOARD_ORDER,
                DashboardSections.serialize(order)).apply();
    }

    public static boolean isDashboardSectionVisible(Context context, UsageProvider provider,
            String key) {
        if (provider != UsageProvider.CODEX) {
            return !DashboardSections.isHidden(
                    prefs(context).getString(provider.id + SUFFIX_DASHBOARD_HIDDEN, ""), key);
        }
        if (DashboardSections.FIVE_HOUR.equals(key)) return AppPreferences.showDashboardFiveHour(context);
        if (DashboardSections.WEEKLY.equals(key)) return AppPreferences.showDashboardWeekly(context);
        if (DashboardSections.MONTHLY.equals(key)) return AppPreferences.showDashboardMonthly(context);
        if (DashboardSections.SPEND_CONTROL.equals(key)) {
            return AppPreferences.showDashboardSpendControl(context);
        }
        if (DashboardSections.USAGE_CREDITS.equals(key)) {
            return AppPreferences.showDashboardUsageCredits(context);
        }
        if (DashboardSections.USAGE_HISTORY.equals(key)) {
            return AppPreferences.showDashboardUsageHistory(context);
        }
        if (DashboardSections.RESET_CREDITS.equals(key)) {
            return AppPreferences.showDashboardResetCredits(context);
        }
        return !AppPreferences.isDashboardSectionHidden(context, key);
    }

    public static void setDashboardSectionVisible(Context context, UsageProvider provider,
            String key, boolean visible) {
        if (provider != UsageProvider.CODEX) {
            String hidden = prefs(context).getString(provider.id + SUFFIX_DASHBOARD_HIDDEN, "");
            prefs(context).edit().putString(provider.id + SUFFIX_DASHBOARD_HIDDEN,
                    DashboardSections.setHidden(hidden, key, !visible)).apply();
            return;
        }
        if (DashboardSections.FIVE_HOUR.equals(key)) {
            AppPreferences.setShowDashboardFiveHour(context, visible);
        } else if (DashboardSections.WEEKLY.equals(key)) {
            AppPreferences.setShowDashboardWeekly(context, visible);
        } else if (DashboardSections.MONTHLY.equals(key)) {
            AppPreferences.setShowDashboardMonthly(context, visible);
        } else if (DashboardSections.SPEND_CONTROL.equals(key)) {
            AppPreferences.setShowDashboardSpendControl(context, visible);
        } else if (DashboardSections.USAGE_CREDITS.equals(key)) {
            AppPreferences.setShowDashboardUsageCredits(context, visible);
        } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
            AppPreferences.setShowDashboardUsageHistory(context, visible);
        } else if (DashboardSections.RESET_CREDITS.equals(key)) {
            AppPreferences.setShowDashboardResetCredits(context, visible);
        } else {
            AppPreferences.setDashboardSectionHidden(context, key, !visible);
        }
    }

    public static void setSelected(Context context, UsageProvider provider) {
        prefs(context).edit().putString(KEY_SELECTED, provider.id).apply();
    }

    public static UsageProvider getPendingSignIn(Context context) {
        return UsageProvider.fromId(prefs(context).getString(KEY_PENDING_SIGN_IN, null));
    }

    public static void setPendingSignIn(Context context, UsageProvider provider) {
        prefs(context).edit().putString(KEY_PENDING_SIGN_IN, provider.id).apply();
    }

    public static boolean isSignInPending(Context context, UsageProvider provider) {
        return AppPreferences.isOAuthPending(context) && getPendingSignIn(context) == provider;
    }

    public static UsageSnapshot loadSnapshot(Context context, UsageProvider provider) {
        if (provider == UsageProvider.CODEX) {
            return AppPreferences.loadSnapshot(context);
        }
        String json = prefs(context).getString(provider.id + SUFFIX_SNAPSHOT, null);
        if (json == null || json.isEmpty()) return null;
        try {
            return ParsedCache.get("snapshot/" + provider.id, json, raw -> {
                UsageSnapshot snapshot = UsageSnapshot.fromJson(new JSONObject(raw));
                if (provider == UsageProvider.CLAUDE_CODE) {
                    String renamed = ClaudeUsageParser.currentPlanName(snapshot.planType);
                    if (!renamed.equals(snapshot.planType)) {
                        snapshot = snapshot.withPlanType(renamed);
                    }
                }
                return snapshot;
            });
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean saveSnapshot(Context context, UsageProvider provider,
            UsageSnapshot snapshot) {
        if (provider == UsageProvider.CODEX) {
            return AppPreferences.saveSnapshot(context, snapshot);
        }
        boolean saved;
        UsageSnapshot previous = loadSnapshot(context, provider);
        try {
            saved = prefs(context).edit()
                    .putString(provider.id + SUFFIX_SNAPSHOT, snapshot.toJson().toString())
                    .remove(provider.id + SUFFIX_ERROR)
                    .remove(provider.id + SUFFIX_ERROR_AT)
                    .commit();
        } catch (Exception ignored) {
            return false;
        }
        if (saved) NowBarManager.onProviderUsageUpdated(context, provider, snapshot);
        if (saved) ResetNotificationManager.onProviderUsageUpdated(context, provider, snapshot);
        if (saved) UsageRefillAlerts.onUsageSaved(context, provider, snapshot);
        if (saved) ProviderAlerts.onUsageSaved(context, provider, previous, snapshot);
        if (saved) ConnectClient.usageChanged(context);
        if (saved) PhoneWearSync.pushProviders(context);
        return saved;
    }

    public static String getLastError(Context context, UsageProvider provider) {
        if (provider == UsageProvider.CODEX) {
            return AppPreferences.getLastError(context);
        }
        return prefs(context).getString(provider.id + SUFFIX_ERROR, "");
    }

    public static void setLastError(Context context, UsageProvider provider, String message) {
        if (provider == UsageProvider.CODEX) {
            AppPreferences.setLastError(context, message);
            return;
        }
        prefs(context).edit()
                .putString(provider.id + SUFFIX_ERROR, message == null ? "" : message)
                .putLong(provider.id + SUFFIX_ERROR_AT, System.currentTimeMillis())
                .apply();
        PhoneWearSync.pushProviders(context);
    }

    public static String getEmail(Context context, UsageProvider provider) {
        return prefs(context).getString(provider.id + SUFFIX_EMAIL, "");
    }

    public static void setEmail(Context context, UsageProvider provider, String email) {
        if (email == null || email.isEmpty()) return;
        prefs(context).edit().putString(provider.id + SUFFIX_EMAIL, email).apply();
    }

    @SuppressLint("ApplySharedPref")
    static void restoreEmail(Context context, UsageProvider provider, String email) {
        SharedPreferences.Editor editor = prefs(context).edit();
        if (email == null || email.isEmpty()) {
            editor.remove(provider.id + SUFFIX_EMAIL);
        } else {
            editor.putString(provider.id + SUFFIX_EMAIL, email);
        }
        editor.commit();
    }

    public static ResetCreditsSnapshot loadResetCredits(Context context, UsageProvider provider,
            long nowMillis) {
        if (provider == UsageProvider.CODEX) {
            return AppPreferences.loadResetCredits(context);
        }
        if (provider == UsageProvider.CLAUDE_CODE) {
            ClaudeSavedResets saved = loadSavedResets(context, provider);
            return saved == null ? null : saved.toResetCreditsSnapshot(nowMillis);
        }
        return null;
    }

    public static ClaudeSavedResets loadSavedResets(Context context, UsageProvider provider) {
        String json = prefs(context).getString(provider.id + SUFFIX_SAVED_RESETS, null);
        if (json == null || json.isEmpty()) return null;
        try {
            return ClaudeSavedResets.fromJson(new JSONObject(json));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void saveSavedResets(Context context, UsageProvider provider,
            ClaudeSavedResets resets) {
        ProviderAlerts.onSavedResetsChanging(context, provider, loadSavedResets(context, provider), resets);
        SharedPreferences.Editor editor = prefs(context).edit();
        try {
            if (resets == null) {
                editor.remove(provider.id + SUFFIX_SAVED_RESETS);
            } else {
                editor.putString(provider.id + SUFFIX_SAVED_RESETS, resets.toJson().toString());
            }
        } catch (Exception ignored) {
            editor.remove(provider.id + SUFFIX_SAVED_RESETS);
        }
        editor.apply();
    }

    public static String getGrantedScope(Context context, UsageProvider provider) {
        return prefs(context).getString(provider.id + SUFFIX_GRANTED_SCOPE, "");
    }

    public static void setGrantedScope(Context context, UsageProvider provider, String scope) {
        if (scope == null || scope.trim().isEmpty()) return;
        prefs(context).edit().putString(provider.id + SUFFIX_GRANTED_SCOPE, scope.trim())
                .apply();
    }

    public static long getScopeUpgradeTriedAt(Context context, UsageProvider provider) {
        return prefs(context).getLong(provider.id + SUFFIX_SCOPE_UPGRADE_AT, 0L);
    }

    public static void setScopeUpgradeTriedAt(Context context, UsageProvider provider, long at) {
        prefs(context).edit().putLong(provider.id + SUFFIX_SCOPE_UPGRADE_AT, at).apply();
    }

    public static String getOrganization(Context context, UsageProvider provider) {
        return prefs(context).getString(provider.id + SUFFIX_ORGANIZATION, "");
    }

    public static void setOrganization(Context context, UsageProvider provider, String uuid) {
        if (uuid == null || uuid.isEmpty()) return;
        prefs(context).edit().putString(provider.id + SUFFIX_ORGANIZATION, uuid).apply();
    }

    public static String getSavedResetAttempt(Context context, UsageProvider provider,
            String rule) {
        return prefs(context).getString(provider.id + SUFFIX_SAVED_RESET_ATTEMPT + rule, "");
    }

    public static void setSavedResetAttempt(Context context, UsageProvider provider, String rule,
            String key) {
        prefs(context).edit().putString(provider.id + SUFFIX_SAVED_RESET_ATTEMPT + rule,
                key == null ? "" : key).apply();
    }

    public static long getRateLimitedAt(Context context, UsageProvider provider) {
        return prefs(context).getLong(provider.id + SUFFIX_RATE_LIMITED_AT, 0L);
    }

    public static void setRateLimitedAt(Context context, UsageProvider provider, long at) {
        prefs(context).edit().putLong(provider.id + SUFFIX_RATE_LIMITED_AT, at).apply();
    }

    public static UsageProvider getWidgetProvider(Context context, int appWidgetId) {
        return getWidgetProviders(context, appWidgetId).get(0);
    }

    public static List<UsageProvider> getWidgetProviders(Context context, int appWidgetId) {
        List<UsageProvider> saved = WidgetProviders.parse(
                prefs(context).getString(KEY_WIDGET_PROVIDER + appWidgetId, null));
        if (!saved.isEmpty()) {
            return saved;
        }
        List<UsageProvider> signedIn = new ArrayList<>();
        for (UsageProvider provider : UsageProvider.values()) {
            if (SecureTokenStore.isSignedIn(context, provider)) signedIn.add(provider);
        }
        List<UsageProvider> fallback = new ArrayList<>();
        fallback.add(WidgetProviders.fallback(getOrder(context), signedIn));
        return fallback;
    }

    public static boolean hasSavedWidgetProviders(Context context, int appWidgetId) {
        return !WidgetProviders.parse(prefs(context).getString(KEY_WIDGET_PROVIDER + appWidgetId,
                null)).isEmpty();
    }

    public static List<UsageProvider> getLockWidgetProviders(Context context, int appWidgetId,
            int max) {
        List<UsageProvider> saved = WidgetProviders.parse(
                prefs(context).getString(KEY_WIDGET_PROVIDER + appWidgetId, null));
        if (!saved.isEmpty()) {
            return saved.size() > max ? new ArrayList<>(saved.subList(0, max)) : saved;
        }
        List<UsageProvider> signedIn = new ArrayList<>();
        for (UsageProvider provider : UsageProvider.values()) {
            if (SecureTokenStore.isSignedIn(context, provider)) signedIn.add(provider);
        }
        return WidgetProviders.lockDefault(getEnabled(context), signedIn, max);
    }

    public static void setWidgetProvider(Context context, int appWidgetId,
            UsageProvider provider) {
        prefs(context).edit().putString(KEY_WIDGET_PROVIDER + appWidgetId, provider.id).apply();
    }

    public static void setWidgetProviders(Context context, int appWidgetId,
            List<UsageProvider> providers) {
        String csv = WidgetProviders.serialize(providers);
        if (csv.isEmpty()) return;
        prefs(context).edit().putString(KEY_WIDGET_PROVIDER + appWidgetId, csv).apply();
    }

    public static void moveWidgetProviders(Context context, int oldId, int newId) {
        String saved = prefs(context).getString(KEY_WIDGET_PROVIDER + oldId, null);
        SharedPreferences.Editor editor = prefs(context).edit()
                .remove(KEY_WIDGET_PROVIDER + oldId);
        if (saved != null && !saved.isEmpty()) {
            editor.putString(KEY_WIDGET_PROVIDER + newId, saved);
        }
        editor.apply();
    }

    public static void clearWidgetProvider(Context context, int appWidgetId) {
        prefs(context).edit().remove(KEY_WIDGET_PROVIDER + appWidgetId).apply();
    }

    public static boolean hasWidgetFor(Context context, UsageProvider provider) {
        for (java.util.Map.Entry<String, ?> entry : prefs(context).getAll().entrySet()) {
            if (entry.getKey().startsWith(KEY_WIDGET_PROVIDER)
                    && entry.getValue() instanceof String
                    && WidgetProviders.parse((String) entry.getValue()).contains(provider)) {
                return true;
            }
        }
        return false;
    }

    public static UsageHistory loadUsageHistory(Context context, UsageProvider provider,
            String kind) {
        if (provider == UsageProvider.CODEX) {
            return AppPreferences.loadUsageHistory(context, kind);
        }
        String stored = prefs(context).getString(provider.id + SUFFIX_HISTORY + kind, null);
        if (stored == null || stored.isEmpty()) return UsageHistory.empty(kind);
        try {
            return ParsedCache.get("history/" + provider.id + "/" + kind, stored,
                    raw -> UsageHistory.fromJson(new JSONObject(raw), kind));
        } catch (Exception ignored) {
            return UsageHistory.empty(kind);
        }
    }

    public static boolean saveUsageHistory(Context context, UsageProvider provider,
            UsageHistory history) {
        if (history == null) return false;
        if (provider == UsageProvider.CODEX) {
            return AppPreferences.saveUsageHistory(context, history);
        }
        try {
            return prefs(context).edit()
                    .putString(provider.id + SUFFIX_HISTORY + history.kind,
                            history.toJson().toString())
                    .commit();
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void clearUsageHistory(Context context, UsageProvider provider) {
        if (provider == UsageProvider.CODEX) {
            AppPreferences.clearUsageHistory(context);
            return;
        }
        prefs(context).edit()
                .remove(provider.id + SUFFIX_HISTORY + UsageHistory.FIVE_HOUR)
                .remove(provider.id + SUFFIX_HISTORY + UsageHistory.WEEKLY)
                .remove(provider.id + SUFFIX_HISTORY + UsageHistory.MONTHLY)
                .apply();
    }

    public static void clearReading(Context context, UsageProvider provider) {
        if (provider == UsageProvider.CODEX) {
            AppPreferences.clearReading(context);
            prefs(context).edit().remove(provider.id + SUFFIX_EMAIL).apply();
            PhoneWearSync.pushUsage(context, null);
            return;
        }
        prefs(context).edit()
                .remove(provider.id + SUFFIX_SNAPSHOT)
                .remove(provider.id + SUFFIX_ERROR)
                .remove(provider.id + SUFFIX_ERROR_AT)
                .remove(provider.id + SUFFIX_EMAIL)
                .commit();
    }

    static java.util.List<String> accountKeys(UsageProvider provider) {
        java.util.List<String> keys = new java.util.ArrayList<>();
        for (String suffix : new String[] {SUFFIX_HISTORY + UsageHistory.FIVE_HOUR,
                SUFFIX_HISTORY + UsageHistory.WEEKLY, SUFFIX_HISTORY + UsageHistory.MONTHLY,
                SUFFIX_SNAPSHOT, SUFFIX_ERROR, SUFFIX_ERROR_AT, SUFFIX_EMAIL,
                SUFFIX_RATE_LIMITED_AT, SUFFIX_SAVED_RESETS, SUFFIX_ORGANIZATION,
                SUFFIX_GRANTED_SCOPE, SUFFIX_SCOPE_UPGRADE_AT,
                SUFFIX_SAVED_RESET_ATTEMPT + "expiry", SUFFIX_SAVED_RESET_ATTEMPT + "low_usage"}) {
            keys.add(provider.id + suffix);
        }
        return keys;
    }

    private static org.json.JSONObject snapshotHolder(org.json.JSONObject state,
            UsageProvider provider, boolean create) throws org.json.JSONException {
        String group = provider == UsageProvider.CODEX ? "codex" : "provider";
        org.json.JSONObject holder = state == null ? null : state.optJSONObject(group);
        if (holder == null && create && state != null) {
            holder = new org.json.JSONObject();
            state.put(group, holder);
        }
        return holder;
    }

    private static String snapshotKey(UsageProvider provider) {
        return provider == UsageProvider.CODEX ? AppPreferences.KEY_SNAPSHOT
                : provider.id + SUFFIX_SNAPSHOT;
    }

    static UsageSnapshot accountSnapshot(org.json.JSONObject state, UsageProvider provider) {
        try {
            org.json.JSONObject holder = snapshotHolder(state, provider, false);
            org.json.JSONObject value = holder == null ? null
                    : holder.optJSONObject(snapshotKey(provider));
            String raw = value == null ? "" : value.optString("s", "");
            return raw.isEmpty() ? null : UsageSnapshot.fromJson(new org.json.JSONObject(raw));
        } catch (org.json.JSONException broken) {
            return null;
        }
    }

    static void putAccountSnapshot(org.json.JSONObject state, UsageProvider provider,
            UsageSnapshot snapshot) throws org.json.JSONException {
        org.json.JSONObject holder = snapshotHolder(state, provider, true);
        holder.put(snapshotKey(provider),
                new org.json.JSONObject().put("s", snapshot.toJson().toString()));
        if (provider != UsageProvider.CODEX) {
            holder.remove(provider.id + SUFFIX_ERROR);
            holder.remove(provider.id + SUFFIX_ERROR_AT);
        }
    }

    static void putAccountEmail(org.json.JSONObject state, UsageProvider provider, String email)
            throws org.json.JSONException {
        if (provider == UsageProvider.CODEX || email == null || email.isEmpty()) return;
        org.json.JSONObject holder = snapshotHolder(state, provider, true);
        holder.put(provider.id + SUFFIX_EMAIL, new org.json.JSONObject().put("s", email));
    }

    static org.json.JSONObject exportAccount(Context context, UsageProvider provider) {
        org.json.JSONObject out = new org.json.JSONObject();
        try {
            out.put("provider", copy(prefs(context), accountKeys(provider)));
            if (provider == UsageProvider.CODEX) {
                out.put("codex", copy(AppPreferences.accountPrefs(context),
                        java.util.Arrays.asList(AppPreferences.ACCOUNT_KEYS)));
            }
        } catch (org.json.JSONException impossible) {
        }
        return out;
    }

    static void restoreAccount(Context context, UsageProvider provider, org.json.JSONObject saved) {
        org.json.JSONObject state = saved == null ? new org.json.JSONObject() : saved;
        paste(prefs(context), accountKeys(provider), state.optJSONObject("provider"));
        if (provider == UsageProvider.CODEX) {
            paste(AppPreferences.accountPrefs(context),
                    java.util.Arrays.asList(AppPreferences.ACCOUNT_KEYS), state.optJSONObject("codex"));
        }
        PhoneWearSync.pushProviders(context);
    }

    private static org.json.JSONObject copy(SharedPreferences from, java.util.List<String> keys)
            throws org.json.JSONException {
        org.json.JSONObject out = new org.json.JSONObject();
        java.util.Map<String, ?> all = from.getAll();
        for (String key : keys) {
            Object value = all.get(key);
            if (value instanceof String) {
                out.put(key, new org.json.JSONObject().put("s", value));
            } else if (value instanceof Long) {
                out.put(key, new org.json.JSONObject().put("l", value));
            } else if (value instanceof Integer) {
                out.put(key, new org.json.JSONObject().put("i", value));
            } else if (value instanceof Boolean) {
                out.put(key, new org.json.JSONObject().put("b", value));
            }
        }
        return out;
    }

    @SuppressLint("ApplySharedPref")
    private static void paste(SharedPreferences to, java.util.List<String> keys,
            org.json.JSONObject values) {
        SharedPreferences.Editor edit = to.edit();
        for (String key : keys) {
            org.json.JSONObject value = values == null ? null : values.optJSONObject(key);
            if (value == null) {
                edit.remove(key);
            } else if (value.has("s")) {
                edit.putString(key, value.optString("s"));
            } else if (value.has("l")) {
                edit.putLong(key, value.optLong("l"));
            } else if (value.has("i")) {
                edit.putInt(key, value.optInt("i"));
            } else if (value.has("b")) {
                edit.putBoolean(key, value.optBoolean("b"));
            } else {
                edit.remove(key);
            }
        }
        edit.commit();
    }

    public static void clearProvider(Context context, UsageProvider provider) {
        if (provider == UsageProvider.CODEX) AppPreferences.clearSnapshot(context);
        prefs(context).edit()
                .remove(provider.id + SUFFIX_HISTORY + UsageHistory.FIVE_HOUR)
                .remove(provider.id + SUFFIX_HISTORY + UsageHistory.WEEKLY)
                .remove(provider.id + SUFFIX_HISTORY + UsageHistory.MONTHLY)
                .remove(provider.id + SUFFIX_SNAPSHOT)
                .remove(provider.id + SUFFIX_ERROR)
                .remove(provider.id + SUFFIX_ERROR_AT)
                .remove(provider.id + SUFFIX_EMAIL)
                .remove(provider.id + SUFFIX_RATE_LIMITED_AT)
                .remove(provider.id + SUFFIX_SAVED_RESETS)
                .remove(provider.id + SUFFIX_ORGANIZATION)
                .remove(provider.id + SUFFIX_GRANTED_SCOPE)
                .remove(provider.id + SUFFIX_SCOPE_UPGRADE_AT)
                .remove(provider.id + SUFFIX_SAVED_RESET_ATTEMPT + "expiry")
                .remove(provider.id + SUFFIX_SAVED_RESET_ATTEMPT + "low_usage")
                .commit();
        ResetAlertPreferences.clearRefillWait(context, provider);
        PhoneWearSync.pushProviders(context);
    }
}
