package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.content.Context;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class WidgetBarTimingTest {
    private static final long NOW = 1_800_000_000_000L;

    @Test
    public void countdownChangesAtHourAndDayBoundaries() {
        Context context = RuntimeEnvironment.getApplication();
        String mode = WidgetOptions.RESET_BAR_COUNTDOWN;
        assertEquals("59m", WidgetBarTiming.detail(context, mode, NOW + TimeUnit.MINUTES.toMillis(59), NOW, 260));
        assertEquals("1h", WidgetBarTiming.detail(context, mode, NOW + TimeUnit.HOURS.toMillis(1), NOW, 260));
        assertFalse(WidgetBarTiming.detail(context, mode, NOW + TimeUnit.DAYS.toMillis(1), NOW, 260).isEmpty());
    }

    @Test
    public void hiddenAndExpiredTimingLeaveTheValueAlone() {
        Context context = RuntimeEnvironment.getApplication();
        assertEquals("", WidgetBarTiming.detail(context, WidgetOptions.RESET_HIDDEN, NOW + 1000, NOW, 260));
        assertEquals("", WidgetBarTiming.detail(context, WidgetOptions.RESET_BAR_DATE, NOW, NOW, 260));
    }
}
