package dev.bennett.codexmeter;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class StatusPollPolicy {
    public static final long FOREGROUND_INTERVAL_MS = TimeUnit.MINUTES.toMillis(5);
    public static final long BACKGROUND_INTERVAL_MS = TimeUnit.MINUTES.toMillis(30);
    public static final long MAX_BACKOFF_MS = TimeUnit.HOURS.toMillis(2);
    public static final double JITTER_FRACTION = 0.2;

    private StatusPollPolicy() {}

    public static long nextAllowedAt(long lastAttemptMillis, int consecutiveFailures,
            long retryAfterUntilMillis, boolean foreground, double random01) {
        if (lastAttemptMillis <= 0L) {
            return Math.max(0L, retryAfterUntilMillis);
        }
        long base = foreground ? FOREGROUND_INTERVAL_MS : BACKGROUND_INTERVAL_MS;
        long interval = base;
        if (consecutiveFailures > 0) {
            int shift = Math.min(consecutiveFailures, 6);
            interval = Math.min(MAX_BACKOFF_MS, Math.max(base, FOREGROUND_INTERVAL_MS << shift));
        }
        double r = random01 < 0 ? 0 : Math.min(random01, 0.999999);
        long jitter = (long) (interval * JITTER_FRACTION * r);
        return Math.max(lastAttemptMillis + interval + jitter, retryAfterUntilMillis);
    }

    public static boolean shouldFetch(long now, long lastAttemptMillis, int consecutiveFailures,
            long retryAfterUntilMillis, boolean foreground, double random01) {
        return now >= nextAllowedAt(lastAttemptMillis, consecutiveFailures, retryAfterUntilMillis,
                foreground, random01);
    }

    public static long retryAfterUntil(String header, long now) {
        if (header == null) {
            return 0L;
        }
        String value = header.trim();
        if (value.isEmpty()) {
            return 0L;
        }
        long until = 0L;
        try {
            long seconds = Long.parseLong(value);
            until = now + TimeUnit.SECONDS.toMillis(Math.max(0L, seconds));
        } catch (NumberFormatException notSeconds) {
            long at = ProviderStatus.parseRfc1123(value);
            if (at > 0L) {
                until = at;
            }
        }
        if (until <= 0L) {
            return 0L;
        }
        return Math.min(until, now + MAX_BACKOFF_MS);
    }

    public static String feedKey(String url) {
        return url == null ? "" : url.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }
}
