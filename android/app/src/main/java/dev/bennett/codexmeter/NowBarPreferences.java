package dev.bennett.codexmeter;

import android.content.Context;
import android.content.SharedPreferences;
import dev.bennett.codexmeter.wear.PhoneWearSync;

public final class NowBarPreferences {
    public static final String KEEP_ALWAYS = "always";
    public static final String KEEP_RESET = "reset";
    public static final String KEEP_WEEKLY = "weekly";
    private static final String KEY_AUTO_ENABLED = "auto_enabled";
    private static final String KEY_ACCELERATED_ENABLED = "accelerated_enabled";
    private static final String KEY_DISPLAY_MODE = "display_mode";
    private static final String KEY_KEEP = "keep_mode";
    private static final String KEY_METRIC = "metric";
    private static final String KEY_PERCENT_MODE = "percent_mode";
    private static final String KEY_SUPPRESS_UNTIL = "suppress_until";
    private static final String KEY_THRESHOLD = "threshold";
    private static final String PREFS = "codex_meter_now_bar_prefs_v1";

    private NowBarPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String normalizeKeepMode(String mode) {
        if (KEEP_WEEKLY.equals(mode) || KEEP_ALWAYS.equals(mode)) return mode;
        return KEEP_RESET;
    }

    public static String getKeepMode(Context context) {
        return normalizeKeepMode(prefs(context).getString(KEY_KEEP, KEEP_RESET));
    }

    public static void setKeepMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_KEEP, normalizeKeepMode(mode)).apply();
        PhoneWearSync.pushSettings(context);
    }

    public static boolean isAutoStartEnabled(Context context) {
        return prefs(context).getBoolean(KEY_AUTO_ENABLED, false);
    }

    public static boolean isAcceleratedStartEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ACCELERATED_ENABLED, false);
    }

    public static void setAcceleratedStartEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ACCELERATED_ENABLED, enabled).apply();
        PhoneWearSync.pushSettings(context);
    }

    public static String getDisplayMode(Context context) {
        return NowBarDisplayMode.normalize(prefs(context).getString(KEY_DISPLAY_MODE,
                NowBarDisplayMode.AUTO));
    }

    public static void setDisplayMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_DISPLAY_MODE,
                NowBarDisplayMode.normalize(mode)).apply();
        PhoneWearSync.pushSettings(context);
    }

    public static String getPercentMode(Context context) {
        return NowBarPercentMode.normalize(prefs(context).getString(KEY_PERCENT_MODE,
                NowBarPercentMode.AUTO));
    }

    public static void setPercentMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_PERCENT_MODE,
                NowBarPercentMode.normalize(mode)).apply();
        PhoneWearSync.pushSettings(context);
    }

    public static String getMetric(Context context) {
        return NowBarAutoStart.normalizeMetric(ResetAlertPreferences.getMetric(context));
    }

    public static int getThreshold(Context context) {
        return NowBarAutoStart.normalizeThreshold(ResetAlertPreferences.getThreshold(context));
    }

    public static void save(Context context, boolean autoEnabled, String metric, int threshold) {
        prefs(context).edit()
                .putBoolean(KEY_AUTO_ENABLED, autoEnabled)
                .remove(KEY_METRIC)
                .remove(KEY_THRESHOLD)
                .apply();
        ResetAlertPreferences.saveLowAllowance(context, metric, threshold);
        PhoneWearSync.pushSettings(context);
    }

    public static void setAutoStartEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUTO_ENABLED, enabled).apply();
        PhoneWearSync.pushSettings(context);
    }

    public static boolean meetsThreshold(Context context, UsageSnapshot snapshot) {
        if (snapshot == null) return false;
        long now = System.currentTimeMillis();
        return NowBarAutoStart.shouldStart(isAutoStartEnabled(context), getMetric(context),
                getThreshold(context),
                UsageSnapshot.currentWindow(snapshot.fiveHour, snapshot.fetchedAtMillis, now),
                UsageSnapshot.currentWindow(snapshot.longWindow(), snapshot.fetchedAtMillis,
                        now));
    }

    public static boolean isSuppressed(Context context) {
        return prefs(context).getLong(KEY_SUPPRESS_UNTIL, 0L) > System.currentTimeMillis();
    }

    public static void markSuppressedUntil(Context context, long untilMillis) {
        if (untilMillis <= System.currentTimeMillis()) {
            clearSuppression(context);
            return;
        }
        prefs(context).edit().putLong(KEY_SUPPRESS_UNTIL, untilMillis).apply();
    }

    public static void clearSuppression(Context context) {
        prefs(context).edit().remove(KEY_SUPPRESS_UNTIL).apply();
    }
}
