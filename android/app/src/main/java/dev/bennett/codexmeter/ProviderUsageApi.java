package dev.bennett.codexmeter;

import android.content.Context;
import android.os.SystemClock;

public final class ProviderUsageApi {
    public static final long STALE_AFTER_MILLIS = 5L * 60L * 1000L;
    public static final long BACKGROUND_INTERVAL_MILLIS = 15L * 60L * 1000L;
    private static final long REFRESH_MARGIN_MILLIS = 5L * 60L * 1000L;
    static final Object LOCK = new Object();

    private ProviderUsageApi() {
    }

    public static boolean handles(UsageProvider provider) {
        return ProviderClients.get(provider) != null;
    }

    public static boolean isStale(Context context, UsageProvider provider) {
        UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(context, provider);
        return snapshot == null
                || System.currentTimeMillis() - snapshot.fetchedAtMillis > STALE_AFTER_MILLIS;
    }

    public static void refreshAllInBackgroundIfDue(Context context, boolean userRequested) {
        for (UsageProvider provider : UsageProvider.values()) {
            if (!handles(provider)) continue;
            try {
                if (!SecureTokenStore.isSignedIn(context, provider)
                        || !ProviderPreferences.isEnabled(context, provider)) continue;
                UsageSnapshot cached = ProviderPreferences.loadSnapshot(context, provider);
                if (!GrokBuildApi.isRefreshDue(System.currentTimeMillis(),
                        cached == null ? 0L : cached.fetchedAtMillis,
                        userRequested ? STALE_AFTER_MILLIS : BACKGROUND_INTERVAL_MILLIS)) {
                    continue;
                }
                refreshAndCache(context, provider);
            } catch (Exception exception) {
                DiagnosticLog.warn(context, "scheduler", "provider_background_refresh_failed",
                        "provider", provider.id, "error", exception.getClass().getSimpleName());
            }
        }
    }

    public static UsageSnapshot refreshAndCache(Context context, UsageProvider provider)
            throws Exception {
        if (DemoMode.isOn(context, provider)) return DemoMode.refresh(context, provider);
        try {
            return refreshActive(context, provider);
        } finally {
            ParkedAccountRefresh.request(context, provider);
        }
    }

    static ProviderAccountSlots.Fetched fetchFor(Context context, UsageProvider provider,
            AuthTokens tokens, UsageSnapshot previous) throws Exception {
        ProviderClient client = ProviderClients.get(provider);
        if (client == null) throw new IllegalArgumentException(provider.id);
        String activeEmail = ProviderPreferences.getEmail(context, provider);
        AuthTokens current = tokens;
        UsageSnapshot snapshot;
        String email;
        try {
            if (client.canRefresh(current) && current.expiresAtMillis > 0L
                    && current.expiresAtMillis <= System.currentTimeMillis()) {
                current = client.refresh(context, current);
            }
            try {
                snapshot = client.fetch(context, current);
            } catch (ProviderClient.Unauthorized rejected) {
                if (!client.canRefresh(current)) throw rejected;
                current = client.refresh(context, current);
                snapshot = client.fetch(context, current);
            }
        } finally {
            email = ProviderPreferences.getEmail(context, provider);
            ProviderPreferences.restoreEmail(context, provider, activeEmail);
        }
        if (email.equals(activeEmail)) email = current.email;
        if (snapshot.planType.isEmpty() && previous != null && !previous.planType.isEmpty()) {
            snapshot = withPlan(snapshot, previous.planType);
        }
        return new ProviderAccountSlots.Fetched(current, snapshot, email);
    }

    private static UsageSnapshot refreshActive(Context context, UsageProvider provider)
            throws Exception {
        ProviderClient client = ProviderClients.get(provider);
        if (client == null) throw new IllegalArgumentException(provider.id);
        long started = SystemClock.elapsedRealtime();
        DiagnosticLog.info(context, "refresh", "provider_usage_refresh_started",
                "provider", provider.id);
        try {
            synchronized (LOCK) {
                AuthTokens tokens = usableTokens(context, client);
                UsageSnapshot snapshot;
                try {
                    snapshot = client.fetch(context, tokens);
                } catch (ProviderClient.Unauthorized rejected) {
                    if (!client.canRefresh(tokens)) {
                        throw new Exception(rejected.getMessage() + " Sign in again from "
                                + "Settings → Providers.");
                    }
                    DiagnosticLog.warn(context, "auth", "provider_token_rejected_refreshing",
                            "provider", provider.id);
                    tokens = client.refresh(context, tokens);
                    SecureTokenStore.save(context, provider, tokens);
                    snapshot = client.fetch(context, tokens);
                }
                if (snapshot.planType.isEmpty()) {
                    UsageSnapshot previous = ProviderPreferences.loadSnapshot(context, provider);
                    if (previous != null && !previous.planType.isEmpty()) {
                        snapshot = withPlan(snapshot, previous.planType);
                    }
                }
                if (!tokens.email.isEmpty()
                        && ProviderPreferences.getEmail(context, provider).isEmpty()) {
                    ProviderPreferences.setEmail(context, provider, tokens.email);
                }
                UsageSnapshot saved = ProviderPreferences.loadSnapshot(context, provider);
                if (RefillHold.shouldHold(context, provider, saved, snapshot)) {
                    return saved;
                }
                if (!ProviderPreferences.saveSnapshot(context, provider, snapshot)) {
                    throw new Exception("Usage was received, but it could not be saved on this "
                            + "device.");
                }
                UsageHistoryRecorder.record(context, provider, snapshot);
                DiagnosticLog.info(context, "refresh", "provider_usage_refresh_succeeded",
                        "provider", provider.id,
                        "duration_ms", SystemClock.elapsedRealtime() - started,
                        "short_window", snapshot.fiveHour != null,
                        "weekly", snapshot.weekly != null,
                        "monthly", snapshot.monthly != null,
                        "additional_limits", snapshot.additionalLimits.size());
                return snapshot;
            }
        } catch (Exception exception) {
            DiagnosticLog.error(context, "refresh", "provider_usage_refresh_failed", exception,
                    "provider", provider.id,
                    "duration_ms", SystemClock.elapsedRealtime() - started);
            ProviderPreferences.setLastError(context, provider,
                    MainActivity.safeMessage(exception));
            throw exception;
        }
    }

    private static AuthTokens usableTokens(Context context, ProviderClient client)
            throws Exception {
        DemoMode.requireRealAccount(context, client.provider);
        AuthTokens tokens = SecureTokenStore.load(context, client.provider);
        if (tokens == null) {
            throw new Exception("Connect " + client.provider.backendName
                    + " from Settings → Providers first.");
        }
        if (client.canRefresh(tokens) && tokens.expiresAtMillis > 0L
                && tokens.expiresAtMillis <= System.currentTimeMillis() + REFRESH_MARGIN_MILLIS) {
            DiagnosticLog.info(context, "auth", "provider_token_refresh_due",
                    "provider", client.provider.id);
            try {
                tokens = client.refresh(context, tokens);
                SecureTokenStore.save(context, client.provider, tokens);
            } catch (Exception refreshError) {
                if (tokens.expiresAtMillis <= System.currentTimeMillis()) throw refreshError;
                DiagnosticLog.warn(context, "auth", "provider_early_refresh_failed",
                        "provider", client.provider.id,
                        "error", refreshError.getClass().getSimpleName());
            }
        }
        return tokens;
    }

    private static UsageSnapshot withPlan(UsageSnapshot snapshot, String plan) {
        return snapshot.withPlanType(plan);
    }
}
