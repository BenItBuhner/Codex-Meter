package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowNotificationManager;

@RunWith(RobolectricTestRunner.class)
public final class LowAllowanceAlertsTest {
    private Application app;
    private ShadowNotificationManager notifications;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS");
        notifications = Shadows.shadowOf(
                (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE));
        ResetAlertPreferences.save(app, ResetAlertPreferences.STYLE_NOTIFICATION,
                ResetAlertPreferences.METRIC_BOTH, 25);
        ProviderPreferences.setEnabledProviders(app,
                java.util.Arrays.asList(UsageProvider.CODEX, UsageProvider.GROK_BUILD));
    }

    private static UsageSnapshot monthly(int usedPercent) {
        return monthly(usedPercent, 0L);
    }

    private static UsageSnapshot monthly(int usedPercent, long laterMillis) {
        long now = System.currentTimeMillis() + laterMillis;
        UsageWindow month = new UsageWindow(usedPercent, TimeUnit.DAYS.toSeconds(30), 0L,
                (now + TimeUnit.DAYS.toMillis(12)) / 1000L);
        return new UsageSnapshot("Pro", true, false, null, null, month,
                Collections.emptyList(), null, -1, now);
    }

    @Test
    public void aLowGrokBuildMonthAlertsOnceNamingGrokBuild() {
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(80));
        assertTrue("one low reading is held until a second confirms it",
                notifications.getAllNotifications().isEmpty());
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(82, 60_000L));
        assertEquals(1, notifications.size());
        Notification posted = notifications.getAllNotifications().get(0);
        assertEquals("Monthly Grok Build usage is low",
                posted.extras.getString(Notification.EXTRA_TITLE));
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(85, 120_000L));
        assertEquals("the same window alerts once", 1, notifications.size());
    }

    @Test
    public void aOneOffZeroReadingBetweenNormalOnesNeverAlerts() {
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(30));
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(100, 60_000L));
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(30, 120_000L));
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(100, 180_000L));
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(30, 240_000L));
        for (Notification posted : notifications.getAllNotifications()) {
            String title = posted.extras.getString(Notification.EXTRA_TITLE);
            assertTrue(title, title == null || !title.contains("usage is low"));
        }
    }

    @Test
    public void aResetTimeThatDriftsDoesNotRepeatTheAlert() {
        long day = TimeUnit.DAYS.toMillis(1);
        for (int i = 0; i < 6; i++) {
            long now = System.currentTimeMillis() + i * 60_000L;
            UsageWindow month = new UsageWindow(100, TimeUnit.DAYS.toSeconds(30), 0L,
                    (now + 12 * day + i * TimeUnit.HOURS.toMillis(2)) / 1000L);
            ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, new UsageSnapshot("Pro", false, true,
                    null, null, month, Collections.emptyList(), null, -1, now));
        }
        assertEquals(1, notifications.size());
    }

    @Test
    public void aGrokBuildMonthAboveTheLevelStaysQuiet() {
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(40));
        assertTrue(notifications.getAllNotifications().isEmpty());
    }

    @Test
    public void theFiveHourOnlyChoiceSkipsMonthlyPlans() {
        ResetAlertPreferences.save(app, ResetAlertPreferences.STYLE_NOTIFICATION,
                ResetAlertPreferences.METRIC_FIVE_HOUR, 25);
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(90));
        assertTrue(notifications.getAllNotifications().isEmpty());
    }

    @Test
    public void aProviderTurnedOffInProvidersNeverAlerts() {
        ProviderPreferences.setEnabledProviders(app, Collections.singletonList(UsageProvider.CODEX));
        ProviderPreferences.saveSnapshot(app, UsageProvider.GROK_BUILD, monthly(95));
        assertTrue(notifications.getAllNotifications().isEmpty());
        assertTrue(!UsageRefillAlerts.post(app, UsageProvider.GROK_BUILD, 0, "Monthly", 100));
        assertTrue(notifications.getAllNotifications().isEmpty());
    }
}
