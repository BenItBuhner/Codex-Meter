package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import dev.bennett.codexmeter.wear.PhoneWearSync;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;

/**
 * Which provider tab is selected, plus cached usage for providers other than Codex.
 *
 * <p>Codex keeps reading and writing {@link AppPreferences} so widgets, Now Bar, Wear,
 * alerts, and history stay exactly as before. Other providers store their state here under
 * keys prefixed with the provider id.
 */
@SuppressLint("ApplySharedPref")
public final class ProviderPreferences {
    private static final String PREFS = "codex_meter_providers_v1";
    private static final String KEY_SELECTED = "selected_provider";
    private static final String KEY_ENABLED = "enabled_providers";
    private static final String KEY_ORDER = "provider_order";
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

    /** The selected tab, moved to the first enabled provider if its own tab was turned off. */
    public static UsageProvider getSelected(Context context) {
        return UsageProvider.visibleSelection(
                UsageProvider.fromId(prefs(context).getString(KEY_SELECTED, null)),
                getEnabled(context));
    }

    /**
     * Providers shown as dashboard tabs (Settings → Providers), in tab order. Setup saves the
     * user's choice; an install that never chose gets {@link UsageProvider#migrationDefault}.
     */
    public static List<UsageProvider> getEnabled(Context context) {
        String saved = prefs(context).getString(KEY_ENABLED, null);
        if (saved == null || saved.trim().isEmpty()) {
            // Decided once and saved, so the tabs don't shift when a sign-in changes later.
            List<UsageProvider> signedIn = new ArrayList<>();
            for (UsageProvider provider : UsageProvider.values()) {
                if (SecureTokenStore.isSignedIn(context, provider)) signedIn.add(provider);
            }
            List<UsageProvider> initial = UsageProvider.migrationDefault(signedIn);
            prefs(context).edit().putString(KEY_ENABLED, ids(initial)).apply();
            return UsageProvider.inOrder(initial, getOrder(context));
        }
        return UsageProvider.inOrder(UsageProvider.enabledFromIds(
                new ArrayList<>(Arrays.asList(saved.split(","))),
                UsageProvider.migrationDefault(null)), getOrder(context));
    }

    /** Saves the providers picked during setup (at least one). */
    public static void setEnabledProviders(Context context, List<UsageProvider> providers) {
        if (providers == null || providers.isEmpty()) return;
        prefs(context).edit().putString(KEY_ENABLED, ids(providers)).apply();
        PhoneWearSync.pushProviders(context);
    }

    /** Every provider in the user's tab order (Settings → Providers). Enum order by default. */
    public static List<UsageProvider> getOrder(Context context) {
        String saved = prefs(context).getString(KEY_ORDER, null);
        return UsageProvider.orderFromIds(saved == null ? null
                : new ArrayList<>(Arrays.asList(saved.split(","))));
    }

    public static void setOrder(Context context, List<UsageProvider> order) {
        prefs(context).edit().putString(KEY_ORDER, ids(order)).apply();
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

    /**
     * Turns a provider's tab on or off. Returns false, changing nothing, when that would turn
     * off the last provider.
     */
    public static boolean setEnabled(Context context, UsageProvider provider, boolean on) {
        List<UsageProvider> current = getEnabled(context);
        List<UsageProvider> updated = UsageProvider.withEnabled(current, provider, on);
        if (updated.contains(provider) != on) {
            return false;
        }
        prefs(context).edit().putString(KEY_ENABLED, ids(updated)).apply();
        PhoneWearSync.pushProviders(context);
        return true;
    }

    /**
     * Saved card order for one provider's dashboard (Edit dashboard). Codex keeps its original
     * keys in {@link AppPreferences}; every other provider has its own, so layouts never mix.
     */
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

    /** Whether a card is switched on in one provider's Edit dashboard. */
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

    /** The provider whose browser sign-in is in flight, so only its tab says "Continue". */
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
                    // Badges saved before Anthropic's October 2026 rename read "Max 5x"/"Max 20x".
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
        // Codex reaches the live monitor through UsageApi.
        if (saved) NowBarManager.onProviderUsageUpdated(context, provider, snapshot);
        if (saved) ResetNotificationManager.onProviderUsageUpdated(context, provider, snapshot);
        if (saved) UsageRefillAlerts.onUsageSaved(context, provider, snapshot);
        if (saved) ProviderAlerts.onUsageSaved(context, provider, previous, snapshot);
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

    /** Saved usage-limit resets (Claude Code); null when none were reported. */
    /**
     * A provider's banked resets as one shape: Codex reset credits or Claude Code saved resets.
     * Null for providers without resets, or before the first check.
     */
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

    /** Scopes the provider granted at sign-in; empty when signed in before this was saved. */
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

    /**
     * The last grant or window an automatic-use rule ({@code rule} = "expiry" / "low_usage")
     * tried, so each one gets a single attempt.
     */
    public static String getSavedResetAttempt(Context context, UsageProvider provider,
            String rule) {
        return prefs(context).getString(provider.id + SUFFIX_SAVED_RESET_ATTEMPT + rule, "");
    }

    public static void setSavedResetAttempt(Context context, UsageProvider provider, String rule,
            String key) {
        prefs(context).edit().putString(provider.id + SUFFIX_SAVED_RESET_ATTEMPT + rule,
                key == null ? "" : key).apply();
    }

    /** When the provider last answered HTTP 429, so background refresh can back off. */
    public static long getRateLimitedAt(Context context, UsageProvider provider) {
        return prefs(context).getLong(provider.id + SUFFIX_RATE_LIMITED_AT, 0L);
    }

    public static void setRateLimitedAt(Context context, UsageProvider provider, long at) {
        prefs(context).edit().putLong(provider.id + SUFFIX_RATE_LIMITED_AT, at).apply();
    }

    /** First provider a widget shows; see {@link #getWidgetProviders}. */
    public static UsageProvider getWidgetProvider(Context context, int appWidgetId) {
        return getWidgetProviders(context, appWidgetId).get(0);
    }

    /**
     * Providers a home or lock-screen widget shows, in order; never empty. A widget that never
     * saved a choice shows {@link WidgetProviders#fallback}, which keeps older widgets on Codex.
     */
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

    /** Whether a widget has saved its own provider choice. */
    public static boolean hasSavedWidgetProviders(Context context, int appWidgetId) {
        return !WidgetProviders.parse(prefs(context).getString(KEY_WIDGET_PROVIDER + appWidgetId,
                null)).isEmpty();
    }

    /**
     * Providers a lock-screen widget shows, at most {@code max}. One UI rarely opens a lock
     * widget's own settings, so an unsaved widget shows the signed-in providers in tab order,
     * the same ones the home widgets and dashboard tabs show.
     */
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

    /** Moves a restored widget's saved providers to its new id. */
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

    /** Whether any widget has saved this provider among the ones it shows. */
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

    /**
     * Forgets a provider's last reading and account email but keeps its history: for a new
     * sign-in that may or may not be the same account. Codex keeps its reading in
     * {@link AppPreferences}, so that is where its reading goes.
     */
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

    /** What {@link #clearProvider} forgets: the saves that belong to the signed-in account. */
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

    /**
     * The signed-in account's numbers, history, email and errors as JSON, so another account can
     * take its place and this one come back later ({@link ProviderAccountSlots}).
     */
    static org.json.JSONObject exportAccount(Context context, UsageProvider provider) {
        org.json.JSONObject out = new org.json.JSONObject();
        try {
            out.put("provider", copy(prefs(context), accountKeys(provider)));
            if (provider == UsageProvider.CODEX) {
                out.put("codex", copy(AppPreferences.accountPrefs(context),
                        java.util.Arrays.asList(AppPreferences.ACCOUNT_KEYS)));
            }
        } catch (org.json.JSONException impossible) {
            // Only strings and numbers go in.
        }
        return out;
    }

    /** Puts back what {@link #exportAccount} saved, in place of the account showing now. */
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

    // Commits on purpose: the account being switched in must be on disk before refreshes resume.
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

    /**
     * Removes cached usage, history, errors, and identity for one provider. Codex keeps its
     * usage, reset credits and history in {@link AppPreferences}; those go too, so a new sign-in
     * with another ChatGPT account never shows the old account's plan or history.
     */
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
