package dev.bennett.codexmeter;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ThreadLocalRandom;
import org.json.JSONObject;

public final class ProviderStatusStore {
    private static final String PREFS = "provider_status";
    private static final int TIMEOUT_MS = 10_000;
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private ProviderStatusStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static ProviderStatus load(Context context, UsageProvider provider) {
        return loadSource(context, ProviderStatusSources.forProvider(provider));
    }

    static ProviderStatus loadSource(Context context, ProviderStatusSources.Source source) {
        if (source == null) {
            return null;
        }
        String raw = prefs(context).getString("status_" + source.id, null);
        if (raw == null) {
            return null;
        }
        try {
            return ParsedCache.get("status/" + source.id, raw,
                    text -> ProviderStatus.fromJson(new JSONObject(text)));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean refreshIfDue(Context context, UsageProvider provider, boolean foreground) {
        return refreshSource(context, ProviderStatusSources.forProvider(provider), foreground);
    }

    static boolean refreshSource(Context context, ProviderStatusSources.Source source, boolean foreground) {
        if (source == null) {
            return false;
        }
        SharedPreferences p = prefs(context);
        String key = StatusPollPolicy.feedKey(source.feedUrl);
        long now = System.currentTimeMillis();
        long last = p.getLong(key + "_attempt", 0L);
        int failures = p.getInt(key + "_failures", 0);
        long retryAfter = p.getLong(key + "_retry_after", 0L);
        if (!StatusPollPolicy.shouldFetch(now, last, failures, retryAfter, foreground,
                ThreadLocalRandom.current().nextDouble())) {
            return reparse(context, source, p.getString(key + "_body", null),
                    p.getLong(key + "_fetched", now));
        }
        p.edit().putLong(key + "_attempt", now).apply();
        String body = null;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(source.feedUrl).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", source.format == ProviderStatusSources.Format.RSS
                    ? "application/rss+xml, application/xml" : "application/json");
            connection.setRequestProperty("User-Agent", AppConstants.userAgent());
            String etag = p.getString(key + "_etag", null);
            String cached = p.getString(key + "_body", null);
            if (etag != null && cached != null) {
                connection.setRequestProperty("If-None-Match", etag);
            }
            int status = connection.getResponseCode();
            long until = StatusPollPolicy.retryAfterUntil(connection.getHeaderField("Retry-After"), now);
            SharedPreferences.Editor edit = p.edit().putLong(key + "_retry_after", until);
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                body = cached;
                edit.putInt(key + "_failures", 0).putLong(key + "_fetched", now);
            } else if (status >= 200 && status < 300) {
                body = read(connection.getInputStream());
                edit.putInt(key + "_failures", 0).putString(key + "_body", body)
                        .putLong(key + "_fetched", now);
                String newEtag = connection.getHeaderField("ETag");
                if (newEtag != null) {
                    edit.putString(key + "_etag", newEtag);
                } else {
                    edit.remove(key + "_etag");
                }
            } else {
                edit.putInt(key + "_failures", failures + 1);
            }
            edit.apply();
            DiagnosticLog.info(context, "status", "feed_finished", "url",
                    DiagnosticSanitizer.safeUrl(source.feedUrl), "status", status);
        } catch (Exception e) {
            p.edit().putInt(key + "_failures", failures + 1).apply();
            DiagnosticLog.warn(context, "status", "feed_failed", "url",
                    DiagnosticSanitizer.safeUrl(source.feedUrl), "error", e.getClass().getSimpleName());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
        if (body == null) {
            ProviderStatus previous = loadSource(context, source);
            if (previous != null && now - previous.checkedAtMillis < StatusPollPolicy.MAX_BACKOFF_MS) {
                return false;
            }
            return store(context, source, ProviderStatus.unknown(source.id, source.pageUrl, now));
        }
        return reparse(context, source, body, now);
    }

    private static boolean reparse(Context context, ProviderStatusSources.Source source, String body, long checkedAt) {
        if (body == null) {
            return false;
        }
        ProviderStatus status = ProviderStatusSources.parseSource(source, body, checkedAt);
        return status != null && store(context, source, status);
    }

    private static boolean store(Context context, ProviderStatusSources.Source source, ProviderStatus status) {
        ProviderStatus previous = loadSource(context, source);
        prefs(context).edit().putString("status_" + source.id, status.toJson().toString()).apply();
        return previous == null || previous.state != status.state
                || !previous.headline(source.displayName).equals(status.headline(source.displayName))
                || !previous.detail().equals(status.detail());
    }

    static String statusSummary(Context context, ProviderStatusSources.Source source) {
        if (!ProviderPreferences.watchesStatus(context, source)) {
            return "Outage status only. No sign-in required.";
        }
        ProviderStatus status = loadSource(context, source);
        if (status == null || status.state == ProviderStatus.State.UNKNOWN) {
            return "Status unknown";
        }
        // Never present an old successful check as a current all-clear.
        long maxAge = status.state == ProviderStatus.State.OPERATIONAL
                ? java.util.concurrent.TimeUnit.MINUTES.toMillis(3) : StatusPollPolicy.MAX_BACKOFF_MS;
        if (System.currentTimeMillis() - status.checkedAtMillis > maxAge) {
            return "Status unknown";
        }
        String label = status.headline(source.displayName);
        return status.detail().isEmpty() ? label : label + " - " + status.detail();
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int n;
            while ((n = input.read(buffer)) != -1) {
                total += n;
                if (total > MAX_BYTES) {
                    throw new java.io.IOException("status feed too large");
                }
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
