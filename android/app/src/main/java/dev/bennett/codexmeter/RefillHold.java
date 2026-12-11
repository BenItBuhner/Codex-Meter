package dev.bennett.codexmeter;

import android.content.Context;
import android.content.SharedPreferences;

final class RefillHold {
    private RefillHold() {}

    private static final String PREFS = "codex_meter_refill_hold_v1";
    private static final String SUFFIX_SINCE = ".held_since";
    private static final String SUFFIX_SKIP_UNTIL = ".skip_until";
    private static final long USER_RESET_SKIP_MS = 15L * 60L * 1000L;

    static boolean shouldHold(Context context, UsageProvider provider, UsageSnapshot previous,
            UsageSnapshot current) {
        if (context == null || provider == null || previous == null || current == null) return false;
        Context app = app(context);
        long now = System.currentTimeMillis();
        SharedPreferences s = state(app);
        String since = provider.id + SUFFIX_SINCE;
        long heldSince = s.getLong(since, 0L);
        if (s.getLong(provider.id + SUFFIX_SKIP_UNTIL, 0L) > now || !RefillGuard.suspect(previous, current)) {
            if (heldSince > 0L) {
                s.edit().remove(since).apply();
                DiagnosticLog.info(app, "refresh", "refill_hold_dropped", "provider", provider.id,
                        "held_ms", now - heldSince);
            }
            return false;
        }
        if (RefillGuard.confirms(heldSince, now)) {
            s.edit().remove(since).apply();
            DiagnosticLog.decision(app, "refill_confirmed", "provider", provider.id,
                    "held_ms", now - heldSince, "before", RefillGuard.describe(previous),
                    "after", RefillGuard.describe(current));
            return false;
        }
        if (heldSince <= 0L || heldSince > now || now - heldSince > RefillGuard.HOLD_EXPIRES_MS) {
            s.edit().putLong(since, now).apply();
        }
        DiagnosticLog.decision(app, "refill_held", "provider", provider.id,
                "before", RefillGuard.describe(previous), "after", RefillGuard.describe(current));
        RefreshScheduler.scheduleRefillCheck(app);
        return true;
    }

    static boolean isHeld(Context context, UsageProvider provider) {
        if (context == null || provider == null) return false;
        return state(app(context)).getLong(provider.id + SUFFIX_SINCE, 0L) > 0L;
    }

    static void recheckHeld(Context context) {
        Context app = app(context);
        for (UsageProvider provider : UsageProvider.values()) {
            if (provider == UsageProvider.CODEX || !isHeld(app, provider)) continue;
            try {
                if (!SecureTokenStore.isSignedIn(app, provider)
                        || !ProviderPreferences.isEnabled(app, provider)) {
                    clear(app, provider);
                } else if (provider == UsageProvider.CLAUDE_CODE) {
                    ClaudeUsageApi.refreshAndCache(app);
                } else if (provider == UsageProvider.GROK_BUILD) {
                    GrokBuildUsageApi.refreshAndCache(app);
                } else if (ProviderUsageApi.handles(provider)) {
                    ProviderUsageApi.refreshAndCache(app, provider);
                }
            } catch (Exception e) {
                DiagnosticLog.warn(app, "refresh", "refill_recheck_failed", "provider", provider.id,
                        "error", e.getClass().getSimpleName());
            }
        }
    }

    static void skipForUserReset(Context context, UsageProvider provider) {
        if (context == null || provider == null) return;
        state(app(context)).edit().putLong(provider.id + SUFFIX_SKIP_UNTIL,
                System.currentTimeMillis() + USER_RESET_SKIP_MS).remove(provider.id + SUFFIX_SINCE).apply();
    }

    static void clear(Context context, UsageProvider provider) {
        if (context == null || provider == null) return;
        state(app(context)).edit().remove(provider.id + SUFFIX_SINCE)
                .remove(provider.id + SUFFIX_SKIP_UNTIL).apply();
    }

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Context app(Context context) {
        Context a = context.getApplicationContext();
        return a != null ? a : context;
    }
}
