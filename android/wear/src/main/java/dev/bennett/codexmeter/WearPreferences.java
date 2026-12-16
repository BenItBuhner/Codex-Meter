package dev.bennett.codexmeter;

import android.content.Context;
import android.content.SharedPreferences;
import dev.bennett.codexmeter.wear.WearMonitorState;
import dev.bennett.codexmeter.wear.WearProvidersState;
import dev.bennett.codexmeter.wear.WearSettingsState;
import dev.bennett.codexmeter.wear.WearSurfaceMode;
import dev.bennett.codexmeter.wear.WearSyncStatus;
import dev.bennett.codexmeter.wear.WearUsageState;
import org.json.JSONException;
import org.json.JSONObject;

public final class WearPreferences {
    private static final String KEY_AUTO_START = "auto_start";
    private static final String KEY_ACCELERATED_START = "accelerated_start";
    private static final String KEY_CONNECTED = "connected";
    private static final String KEY_DISPLAY_MODE = "display_mode";
    private static final String KEY_LAST_APPLIED_MONITOR_AT = "last_applied_monitor_at";
    private static final String KEY_LAST_APPLIED_SETTINGS_AT = "last_applied_settings_at";
    private static final String KEY_LAST_APPLIED_USAGE_AT = "last_applied_usage_at";
    private static final String KEY_LAST_USAGE_PUSH_AT = "last_usage_push_at";
    private static final String KEY_LAST_APPLIED_STATUS_AT = "last_applied_status_at";
    private static final String KEY_LAST_LOCAL_SETTINGS_AT = "last_local_settings_at";
    private static final String KEY_METRIC = "metric";
    private static final String KEY_MONITOR_ACTIVE = "monitor_active";
    private static final String KEY_MONITOR_DESIRED = "monitor_desired";
    private static final String KEY_MONITOR_FOCUS = "monitor_focus";
    private static final String KEY_MONITOR_POSTED_MODE = "monitor_posted_mode";
    private static final String KEY_MONITOR_PREVIEW = "monitor_preview";
    private static final String KEY_MONITOR_UNTIL = "monitor_until";
    private static final String KEY_PERCENT_MODE = "percent_mode";
    private static final String KEY_PROVIDERS_JSON = "providers_json";
    private static final String KEY_LAST_APPLIED_PROVIDERS_AT = "last_applied_providers_at";
    private static final String KEY_WATCH_PROVIDER = "watch_provider";
    static final String CODEX_ID = "codex";
    private static final String KEY_PHONE_VERSION = "phone_version";
    private static final String KEY_REFRESH_IN_PROGRESS = "refresh_in_progress";
    private static final String KEY_REFRESH_MINUTES = "refresh_minutes";
    private static final String KEY_SIGNED_IN = "signed_in";
    private static final String KEY_SNAPSHOT_JSON = "snapshot_json";
    private static final String KEY_STATUS_ERROR = "status_error";
    private static final String KEY_STATUS_LAST_SUCCESS = "status_last_success";
    private static final String KEY_SYNCED = "synced";
    private static final String KEY_THRESHOLD = "threshold";
    private static final String KEY_USAGE_PACE_ENABLED = "usage_pace_enabled";
    private static final String KEY_USAGE_PACE_SENSITIVITY = "usage_pace_sensitivity";
    private static final String PREFS = "codex_meter_wear_v1";

    private WearPreferences() {
    }

    public static UsageSnapshot loadSnapshot(Context context) {
        WearProvidersState.Entry selected = selectedProvider(context);
        if (selected == null || CODEX_ID.equals(selected.id)) {
            UsageSnapshot codex = loadCodexSnapshot(context);
            return codex != null || selected == null ? codex : selected.snapshot;
        }
        return selected.snapshot;
    }

    public static WearProvidersState providersState(Context context) {
        String json = prefs(context).getString(KEY_PROVIDERS_JSON, null);
        if (json == null || json.isEmpty()) return null;
        try {
            return WearProvidersState.fromJson(new JSONObject(json));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean applyRemoteProviders(Context context, WearProvidersState state) {
        if (state == null) return false;
        SharedPreferences prefs = prefs(context);
        if (state.updatedAtMillis < prefs.getLong(KEY_LAST_APPLIED_PROVIDERS_AT, 0L)) {
            return false;
        }
        try {
            prefs.edit()
                    .putString(KEY_PROVIDERS_JSON, state.toJson().toString())
                    .putLong(KEY_LAST_APPLIED_PROVIDERS_AT, state.updatedAtMillis)
                    .putBoolean(KEY_SYNCED, true)
                    .putBoolean(KEY_CONNECTED, true)
                    .apply();
        } catch (Exception ignored) {
            return false;
        }
        WearSurfaceUpdater.requestAll(context);
        return true;
    }

    public static WearProvidersState.Entry selectedProvider(Context context) {
        WearProvidersState state = providersState(context);
        return state == null ? null
                : state.resolve(prefs(context).getString(KEY_WATCH_PROVIDER, ""));
    }

    public static String selectedProviderId(Context context) {
        WearProvidersState.Entry selected = selectedProvider(context);
        return selected == null ? CODEX_ID : selected.id;
    }

    public static String selectedProviderName(Context context) {
        WearProvidersState.Entry selected = selectedProvider(context);
        return selected == null ? "ChatGPT" : selected.displayName;
    }

    public static void setWatchProvider(Context context, String providerId) {
        prefs(context).edit()
                .putString(KEY_WATCH_PROVIDER, WearProvidersState.normalizeId(providerId))
                .apply();
        WearSurfaceUpdater.requestAll(context);
    }

    public static boolean isSelectedSignedIn(Context context) {
        WearProvidersState.Entry selected = selectedProvider(context);
        if (selected != null && !CODEX_ID.equals(selected.id)) return selected.signedIn;
        WearSyncStatus status = syncStatus(context);
        if (status.updatedAtMillis > 0L) return status.signedIn;
        return selected == null || selected.signedIn;
    }

    public static String selectedError(Context context) {
        WearProvidersState.Entry selected = selectedProvider(context);
        if (selected != null && !CODEX_ID.equals(selected.id)) return selected.lastError;
        return syncStatus(context).lastError;
    }

    public static UsageSnapshot loadCodexSnapshot(Context context) {
        String json = prefs(context).getString(KEY_SNAPSHOT_JSON, null);
        if (json == null || json.isEmpty()) return null;
        try {
            return UsageSnapshot.fromJson(new JSONObject(json));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void saveSnapshot(Context context, UsageSnapshot snapshot, long updatedAtMillis) {
        if (snapshot == null) return;
        try {
            SharedPreferences prefs = prefs(context);
            prefs.edit()
                    .putString(KEY_SNAPSHOT_JSON, snapshot.toJson().toString())
                    .putLong(KEY_LAST_USAGE_PUSH_AT, Math.max(
                            prefs.getLong(KEY_LAST_USAGE_PUSH_AT, 0L), updatedAtMillis))
                    .putLong(KEY_LAST_APPLIED_USAGE_AT, Math.max(0L,
                            snapshot.fetchedAtMillis > 0L
                                    ? snapshot.fetchedAtMillis : updatedAtMillis))
                    .putBoolean(KEY_SYNCED, true)
                    .putBoolean(KEY_CONNECTED, true)
                    .apply();
            WearSurfaceUpdater.requestAll(context);
        } catch (JSONException | RuntimeException error) {
            android.util.Log.w("CodexMeterWear", "Could not save the synced snapshot", error);
        }
    }

    public static boolean isOlderThanShownUsage(Context context, WearUsageState state) {
        return state.updatedAtMillis < prefs(context).getLong(KEY_LAST_USAGE_PUSH_AT, 0L);
    }

    public static void clearSnapshot(Context context, long updatedAtMillis) {
        clearSnapshot(context, updatedAtMillis, true);
    }

    public static void clearSnapshot(Context context, long updatedAtMillis,
            boolean stopMonitor) {
        SharedPreferences prefs = prefs(context);
        prefs.edit()
                .remove(KEY_SNAPSHOT_JSON)
                .putLong(KEY_LAST_APPLIED_USAGE_AT, Math.max(0L, updatedAtMillis))
                .putLong(KEY_LAST_USAGE_PUSH_AT, Math.max(
                        prefs.getLong(KEY_LAST_USAGE_PUSH_AT, 0L), updatedAtMillis))
                .putBoolean(KEY_SYNCED, true)
                .putBoolean(KEY_CONNECTED, true)
                .apply();
        if (stopMonitor) {
            WearOngoingMonitor.stop(context, false);
        }
        WearSurfaceUpdater.requestAll(context);
    }

    public static WearSettingsState settingsState(Context context, long updatedAtMillis,
            String sourceNode) {
        SharedPreferences prefs = prefs(context);
        return new WearSettingsState(
                prefs.getString(KEY_DISPLAY_MODE, NowBarDisplayMode.AUTO),
                prefs.getString(KEY_PERCENT_MODE, NowBarPercentMode.AUTO),
                prefs.getBoolean(KEY_AUTO_START, false),
                prefs.getString(KEY_METRIC, NowBarAutoStart.METRIC_BOTH),
                prefs.getInt(KEY_THRESHOLD, 25),
                isMonitorDesired(context),
                prefs.getInt(KEY_REFRESH_MINUTES, 30),
                updatedAtMillis,
                sourceNode,
                context.getPackageName(),
                prefs.getBoolean(KEY_USAGE_PACE_ENABLED, true),
                prefs.getString(KEY_USAGE_PACE_SENSITIVITY, UsagePace.BALANCED),
                prefs.getBoolean(KEY_ACCELERATED_START, false));
    }

    public static boolean applyRemoteSettings(Context context, WearSettingsState remote) {
        if (remote == null || WearSettingsState.SOURCE_WEAR.equals(remote.sourceNode)) {
            return false;
        }
        SharedPreferences prefs = prefs(context);
        long localStamp = Math.max(prefs.getLong(KEY_LAST_LOCAL_SETTINGS_AT, 0L),
                prefs.getLong(KEY_LAST_APPLIED_SETTINGS_AT, 0L));
        if (remote.updatedAtMillis <= localStamp) {
            return false;
        }
        saveSettings(context, remote, false);
        prefs.edit()
                .putLong(KEY_LAST_APPLIED_SETTINGS_AT, remote.updatedAtMillis)
                .putBoolean(KEY_CONNECTED, true)
                .apply();
        return true;
    }

    public static boolean applyRemoteStatus(Context context, WearSyncStatus status) {
        if (status == null) return false;
        SharedPreferences prefs = prefs(context);
        if (status.updatedAtMillis < prefs.getLong(KEY_LAST_APPLIED_STATUS_AT, 0L)) {
            return false;
        }
        prefs.edit()
                .putBoolean(KEY_SIGNED_IN, status.signedIn)
                .putBoolean(KEY_REFRESH_IN_PROGRESS, status.refreshInProgress)
                .putLong(KEY_STATUS_LAST_SUCCESS, status.lastSuccessAtMillis)
                .putString(KEY_STATUS_ERROR, status.lastError)
                .putString(KEY_PHONE_VERSION, status.phoneVersion)
                .putLong(KEY_LAST_APPLIED_STATUS_AT, status.updatedAtMillis)
                .putBoolean(KEY_CONNECTED, true)
                .apply();
        if (!status.signedIn) {
            clearSnapshot(context, status.updatedAtMillis,
                    CODEX_ID.equals(selectedProviderId(context)));
        } else {
            WearSurfaceUpdater.requestAll(context);
        }
        return true;
    }

    public static WearSyncStatus syncStatus(Context context) {
        SharedPreferences prefs = prefs(context);
        return new WearSyncStatus(
                prefs.getBoolean(KEY_SIGNED_IN, false),
                prefs.getBoolean(KEY_REFRESH_IN_PROGRESS, false),
                prefs.getLong(KEY_STATUS_LAST_SUCCESS, 0L),
                prefs.getString(KEY_STATUS_ERROR, ""),
                prefs.getString(KEY_PHONE_VERSION, ""),
                prefs.getLong(KEY_LAST_APPLIED_STATUS_AT, 0L));
    }

    public static void saveLocalSettings(Context context, WearSettingsState state) {
        saveSettings(context, state, true);
    }

    public static void setMonitorActive(Context context, boolean active) {
        setMonitorActive(context, active, true);
    }

    public static void setMonitorActive(Context context, boolean active, boolean localChange) {
        setMonitorDesired(context, active, localChange);
        if (!active) {
            clearMonitorPosted(context);
        }
    }

    public static void setMonitorDesired(Context context, boolean desired, boolean localChange) {
        long now = System.currentTimeMillis();
        SharedPreferences.Editor editor = prefs(context).edit()
                .putBoolean(KEY_MONITOR_DESIRED, desired);
        if (localChange) {
            editor.putLong(KEY_LAST_LOCAL_SETTINGS_AT, now);
        }
        editor.apply();
        WearSurfaceUpdater.requestAll(context);
    }

    public static void markMonitorPosted(Context context, long untilMillis) {
        prefs(context).edit()
                .putBoolean(KEY_MONITOR_DESIRED, true)
                .putBoolean(KEY_MONITOR_ACTIVE, true)
                .putLong(KEY_MONITOR_UNTIL, Math.max(0L, untilMillis))
                .apply();
        WearSurfaceUpdater.requestAll(context);
    }

    public static void clearMonitorPosted(Context context) {
        prefs(context).edit()
                .putBoolean(KEY_MONITOR_ACTIVE, false)
                .putLong(KEY_MONITOR_UNTIL, 0L)
                .apply();
    }

    public static void applyRemoteMonitor(Context context, WearMonitorState state) {
        if (state == null) return;
        SharedPreferences prefs = prefs(context);
        if (state.updatedAtMillis <= prefs.getLong(KEY_LAST_APPLIED_MONITOR_AT, 0L)) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit()
                .putBoolean(KEY_MONITOR_DESIRED, state.active)
                .putBoolean(KEY_MONITOR_PREVIEW, state.preview)
                .putString(KEY_MONITOR_POSTED_MODE, state.postedMode)
                .putLong(KEY_LAST_APPLIED_MONITOR_AT, state.updatedAtMillis)
                .putBoolean(KEY_CONNECTED, true);
        if (!state.active) {
            editor.putBoolean(KEY_MONITOR_ACTIVE, false).putLong(KEY_MONITOR_UNTIL, 0L);
        }
        if (state.focusMetric == null) {
            editor.remove(KEY_MONITOR_FOCUS);
        } else {
            editor.putString(KEY_MONITOR_FOCUS, state.focusMetric);
        }
        editor.apply();
        WearSurfaceUpdater.requestAll(context);
    }

    public static WearMonitorState monitorState(Context context, long updatedAtMillis) {
        SharedPreferences prefs = prefs(context);
        return new WearMonitorState(
                isMonitorActive(context),
                prefs.getBoolean(KEY_MONITOR_PREVIEW, false),
                prefs.getLong(KEY_MONITOR_UNTIL, 0L),
                prefs.getString(KEY_MONITOR_FOCUS, null),
                prefs.getString(KEY_MONITOR_POSTED_MODE, NowBarDisplayMode.AUTO),
                updatedAtMillis);
    }

    public static boolean isMonitorDesired(Context context) {
        SharedPreferences prefs = prefs(context);
        if (prefs.contains(KEY_MONITOR_DESIRED)) {
            return prefs.getBoolean(KEY_MONITOR_DESIRED, false);
        }
        return prefs.getBoolean(KEY_MONITOR_ACTIVE, false);
    }

    public static boolean isMonitorActive(Context context) {
        return prefs(context).getBoolean(KEY_MONITOR_ACTIVE, false)
                && prefs(context).getLong(KEY_MONITOR_UNTIL, 0L)
                > System.currentTimeMillis();
    }

    public static void markConnected(Context context, boolean connected) {
        prefs(context).edit().putBoolean(KEY_CONNECTED, connected).apply();
    }

    public static boolean isConnected(Context context) {
        return prefs(context).getBoolean(KEY_CONNECTED, false);
    }

    public static boolean hasSyncedUsage(Context context) {
        return prefs(context).getBoolean(KEY_SYNCED, false);
    }

    public static long lastUsageAt(Context context) {
        WearProvidersState.Entry selected = selectedProvider(context);
        if (selected != null && !CODEX_ID.equals(selected.id)) {
            return selected.snapshot == null ? 0L : selected.snapshot.fetchedAtMillis;
        }
        return prefs(context).getLong(KEY_LAST_APPLIED_USAGE_AT, 0L);
    }

    public static WearSurfaceMode surfaceMode(Context context) {
        return WearSurfaceMode.resolve(settingsState(context, 0L,
                WearSettingsState.SOURCE_WEAR).displayMode,
                android.os.Build.VERSION.SDK_INT,
                WearOngoingMonitor.canUseLocalLiveUpdates(context));
    }

    private static void saveSettings(Context context, WearSettingsState state, boolean local) {
        long stamp = state.updatedAtMillis > 0L ? state.updatedAtMillis : System.currentTimeMillis();
        SharedPreferences.Editor editor = prefs(context).edit()
                .putString(KEY_DISPLAY_MODE, state.displayMode)
                .putString(KEY_PERCENT_MODE, state.percentMode)
                .putBoolean(KEY_AUTO_START, state.autoStartEnabled)
                .putBoolean(KEY_ACCELERATED_START, state.acceleratedStartEnabled)
                .putString(KEY_METRIC, state.metric)
                .putInt(KEY_THRESHOLD, state.threshold)
                .putBoolean(KEY_MONITOR_DESIRED, state.monitorActive)
                .putInt(KEY_REFRESH_MINUTES, state.refreshMinutes)
                .putBoolean(KEY_USAGE_PACE_ENABLED, state.usagePaceEnabled)
                .putString(KEY_USAGE_PACE_SENSITIVITY, state.usagePaceSensitivity)
                .putLong(local ? KEY_LAST_LOCAL_SETTINGS_AT : KEY_LAST_APPLIED_SETTINGS_AT, stamp);
        if (!state.monitorActive) {
            editor.putBoolean(KEY_MONITOR_ACTIVE, false).putLong(KEY_MONITOR_UNTIL, 0L);
        }
        editor.apply();
        WearSurfaceUpdater.requestAll(context);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
