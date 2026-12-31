package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class LiveMonitorKeepTest {
    private static final long NOW = 1_900_000_000_000L;
    private Application app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
    }

    private static UsageSnapshot snapshot(long fiveHourReset, long weeklyReset) {
        return new UsageSnapshot("plus", true, false,
                new UsageWindow(37, TimeUnit.HOURS.toSeconds(5), 0L, fiveHourReset / 1000L),
                new UsageWindow(61, TimeUnit.DAYS.toSeconds(7), 0L, weeklyReset / 1000L),
                NOW);
    }

    @Test
    public void keepModeDefaultsToTheNextReset() {
        assertEquals(NowBarPreferences.KEEP_RESET, NowBarPreferences.getKeepMode(app));
    }

    @Test
    public void keepModeNormalizesUnknownValues() {
        NowBarPreferences.setKeepMode(app, "weekly");
        assertEquals(NowBarPreferences.KEEP_WEEKLY, NowBarPreferences.getKeepMode(app));
        NowBarPreferences.setKeepMode(app, "always");
        assertEquals(NowBarPreferences.KEEP_ALWAYS, NowBarPreferences.getKeepMode(app));
        NowBarPreferences.setKeepMode(app, "something else");
        assertEquals(NowBarPreferences.KEEP_RESET, NowBarPreferences.getKeepMode(app));
    }

    @Test
    public void nextResetEndsAtTheFiveHourReset() {
        long fiveHour = NOW + TimeUnit.HOURS.toMillis(2);
        long weekly = NOW + TimeUnit.DAYS.toMillis(5);
        assertEquals(fiveHour, NowBarManager.keepUntil(NowBarPreferences.KEEP_RESET,
                snapshot(fiveHour, weekly), NOW));
    }

    @Test
    public void weeklyKeepsShowingPastTheFiveHourReset() {
        long fiveHour = NOW + TimeUnit.HOURS.toMillis(2);
        long weekly = NOW + TimeUnit.DAYS.toMillis(5);
        assertEquals(weekly, NowBarManager.keepUntil(NowBarPreferences.KEEP_WEEKLY,
                snapshot(fiveHour, weekly), NOW));
    }

    @Test
    public void weeklyUsesTheMonthlyResetWhenThereIsNoWeeklyWindow() {
        long monthly = NOW + TimeUnit.DAYS.toMillis(11);
        UsageSnapshot grok = new UsageSnapshot("Pro", true, false, null, null,
                new UsageWindow(27, TimeUnit.DAYS.toSeconds(30), 0L, monthly / 1000L),
                Collections.emptyList(), null, 0, NOW);
        assertEquals(monthly, NowBarManager.keepUntil(NowBarPreferences.KEEP_WEEKLY, grok, NOW));
    }

    @Test
    public void weeklyFallsBackToTheNextResetWithoutALongWindow() {
        long fiveHour = NOW + TimeUnit.HOURS.toMillis(2);
        UsageSnapshot onlyFiveHour = new UsageSnapshot("plus", true, false,
                new UsageWindow(37, TimeUnit.HOURS.toSeconds(5), 0L, fiveHour / 1000L),
                null, NOW);
        assertEquals(fiveHour, NowBarManager.keepUntil(NowBarPreferences.KEEP_WEEKLY,
                onlyFiveHour, NOW));
    }

    @Test
    public void alwaysStaysOnForYears() {
        long until = NowBarManager.keepUntil(NowBarPreferences.KEEP_ALWAYS,
                snapshot(NOW + TimeUnit.HOURS.toMillis(2), NOW + TimeUnit.DAYS.toMillis(5)), NOW);
        assertTrue(until > NOW + TimeUnit.DAYS.toMillis(365));
    }
}
