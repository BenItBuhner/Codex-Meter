package dev.bennett.codexmeter;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

final class UsageRefillAlerts {
    private UsageRefillAlerts() {}

    static final String ACTION = "dev.bennett.codexmeter.action.USAGE_REFILL";
    private static final String CHANNEL = "usage_back";
    private static final String PREFS = "codex_meter_usage_refill_v1";
    private static final String KEY_ASKED_PERMISSION = "asked_permission";
    private static final String EXTRA_PROVIDER = "provider";
    private static final String EXTRA_WINDOW = "window";
    private static final String EXTRA_RESET_AT = "reset_at";
    private static final long DELIVERY_GRACE_MS = 3000L;
    private static final int ID_BASE = 75100;
    static final int PERMISSION_REQUEST = 8604;

    private static final String[] WINDOWS = {"five_hour", "weekly", "monthly"};

    static void onUsageSaved(Context context, UsageProvider provider, UsageSnapshot snapshot) {
        if (context == null || provider == null || snapshot == null) return;
        if (!ProviderPreferences.isEnabled(context, provider)) {
            clear(context, provider);
            return;
        }
        Context app = app(context);
        try {
            long now = System.currentTimeMillis();
            for (int i = 0; i < WINDOWS.length; i++) {
                UsageWindow w = window(snapshot, i);
                String key = key(provider, i);
                long armed = state(app).getLong(key, 0L);
                if (w != null && RefillGuard.blockedByLonger(snapshot, w)) {
                    if (armed != 0L) {
                        forget(app, provider, i, armed);
                        DiagnosticLog.decision(app, "usage_back_ignored", "provider", provider.id,
                                "window", WINDOWS[i], "reason", "longer_limit_used_up",
                                "left", w.remainingPercent());
                    }
                    continue;
                }
                UsageRefill.Decision d = UsageRefill.decide(armed, w, snapshot.fetchedAtMillis, now);
                if (d.action != UsageRefill.Action.NONE) {
                    DiagnosticLog.decision(app, d.action == UsageRefill.Action.ARM ? "usage_back_armed"
                            : "usage_back_posted", "provider", provider.id, "window", WINDOWS[i],
                            "left", w == null ? -1 : w.remainingPercent(), "reset_at", d.resetAt,
                            "weekly_left", snapshot.weekly == null ? -1 : snapshot.weekly.remainingPercent());
                }
                if (d.action == UsageRefill.Action.ARM) {
                    state(app).edit().putLong(key, d.resetAt)
                            .putString(key + ".label", label(provider, snapshot, i)).apply();
                    schedule(app, provider, i, d.resetAt);
                } else if (d.action == UsageRefill.Action.BACK) {
                    String label = state(app).getString(key + ".label", label(provider, snapshot, i));
                    forget(app, provider, i, armed);
                    post(app, provider, i, label, d.left);
                }
            }
        } catch (RuntimeException e) {
            DiagnosticLog.error(app, "notifications", "usage_refill_failed", e);
        }
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (context == null || intent == null || !ACTION.equals(intent.getAction())) return;
            Context app = app(context);
            UsageProvider provider = UsageProvider.fromId(intent.getStringExtra(EXTRA_PROVIDER));
            int index = intent.getIntExtra(EXTRA_WINDOW, -1);
            long resetAt = intent.getLongExtra(EXTRA_RESET_AT, 0L);
            if (provider == null || index < 0 || index >= WINDOWS.length) return;
            String key = key(provider, index);
            long armed = state(app).getLong(key, 0L);
            if (!UsageRefill.alarmStillDue(armed, resetAt) || !SecureTokenStore.isSignedIn(app, provider)) {
                return;
            }
            String label = state(app).getString(key + ".label", "");
            forget(app, provider, index, armed);
            post(app, provider, index, label, -1);
            RefreshScheduler.scheduleImmediate(app);
            WidgetRenderer.updateAll(app);
        }
    }

    static boolean coversCodex(Context context, String metric, long resetAt) {
        int index = "weekly".equals(metric) ? 1 : "monthly".equals(metric) ? 2 : 0;
        String key = key(UsageProvider.CODEX, index);
        SharedPreferences s = state(app(context));
        return UsageRefill.alarmStillDue(s.getLong(key, 0L), resetAt)
                || UsageRefill.alarmStillDue(s.getLong(key + ".announced", 0L), resetAt);
    }

    static void rescheduleAll(Context context) {
        if (context == null) return;
        Context app = app(context);
        for (UsageProvider p : UsageProvider.values()) {
            for (int i = 0; i < WINDOWS.length; i++) {
                long armed = state(app).getLong(key(p, i), 0L);
                if (armed > 0L) {
                    schedule(app, p, i, armed);
                }
            }
        }
    }

    static void clear(Context context, UsageProvider provider) {
        if (context == null || provider == null) return;
        Context app = app(context);
        for (int i = 0; i < WINDOWS.length; i++) {
            long armed = state(app).getLong(key(provider, i), 0L);
            forget(app, provider, i, armed);
            state(app).edit().remove(key(provider, i) + ".announced").apply();
        }
    }

    static void askForPermissionIfNeeded(Activity activity) {
        if (activity == null || Build.VERSION.SDK_INT < 33) return;
        if (activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences s = state(activity.getApplicationContext());
        if (s.getBoolean(KEY_ASKED_PERMISSION, false) || !anyWaiting(s)) return;
        s.edit().putBoolean(KEY_ASKED_PERMISSION, true).apply();
        activity.requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"},
                PERMISSION_REQUEST);
    }

    private static boolean anyWaiting(SharedPreferences s) {
        for (UsageProvider p : UsageProvider.values()) {
            for (int i = 0; i < WINDOWS.length; i++) {
                if (s.getLong(key(p, i), 0L) != 0L) return true;
            }
        }
        return false;
    }

    static boolean post(Context context, UsageProvider provider, int index, String label, int left) {
        if (!ProviderPreferences.isEnabled(context, provider)) return false;
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return false;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Usage is back",
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("When a limit you used up resets");
        manager.createNotificationChannel(channel);
        if (!manager.areNotificationsEnabled() || (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED)) {
            return false;
        }
        int id = ID_BASE + provider.ordinal() * WINDOWS.length + index;
        PendingIntent open = PendingIntent.getActivity(context, id,
                new Intent(context, MainActivity.class)
                        .putExtra(MainActivity.EXTRA_PROVIDER, provider.id)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = UsageRefill.text(provider.displayName, label, left);
        Notification n = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reset_notification)
                .setContentTitle(UsageRefill.title(provider.displayName))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(true)
                .build();
        manager.notify(id, n);
        return true;
    }

    private static void forget(Context app, UsageProvider provider, int index, long armed) {
        String key = key(provider, index);
        SharedPreferences.Editor e = state(app).edit().remove(key).remove(key + ".label");
        if (armed > 0L) e.putLong(key + ".announced", armed);
        e.apply();
        AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(pending(app, provider, index, 0L));
    }

    private static void schedule(Context app, UsageProvider provider, int index, long resetAt) {
        AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        PendingIntent pi = pending(app, provider, index, resetAt);
        if (resetAt <= 0L) {
            alarms.cancel(pi);
            return;
        }
        long at = resetAt + DELIVERY_GRACE_MS;
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static PendingIntent pending(Context app, UsageProvider provider, int index, long resetAt) {
        Intent intent = new Intent(app, Receiver.class).setAction(ACTION)
                .putExtra(EXTRA_PROVIDER, provider.id)
                .putExtra(EXTRA_WINDOW, index)
                .putExtra(EXTRA_RESET_AT, resetAt);
        return PendingIntent.getBroadcast(app, ID_BASE + provider.ordinal() * WINDOWS.length + index,
                intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static UsageWindow window(UsageSnapshot s, int index) {
        return index == 0 ? s.fiveHour : index == 1 ? s.weekly : s.monthly;
    }

    private static String label(UsageProvider provider, UsageSnapshot s, int index) {
        if (index == 0) {
            return provider == UsageProvider.CODEX || s.fiveHour == null ? "5-hour"
                    : MainActivity.cadenceLabel(s.fiveHour);
        }
        return index == 1 ? "Weekly" : "Monthly";
    }

    private static String key(UsageProvider provider, int index) {
        return provider.id + "." + WINDOWS[index];
    }

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Context app(Context context) {
        Context a = context.getApplicationContext();
        return a != null ? a : context;
    }
}
