package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class T3StatusTest {
    @Test
    public void watchingConnectDoesNotAddAnAccountOrSelectAMeter() {
        Context app = RuntimeEnvironment.getApplication();
        ProviderStatusSources.Source source = ProviderStatusSources.T3_CONNECT;
        List<UsageProvider> before = ProviderPreferences.getEnabled(app);
        UsageProvider selected = ProviderPreferences.getSelected(app);
        assertFalse(ProviderPreferences.watchesStatus(app, source));
        ProviderPreferences.setWatchStatus(app, source, true);
        assertTrue(ProviderPreferences.watchesStatus(app, source));
        assertEquals(before, ProviderPreferences.getEnabled(app));
        assertEquals(selected, ProviderPreferences.getSelected(app));
        assertEquals("Status unknown", ProviderStatusStore.statusSummary(app, source));

        ProviderStatus outage = new ProviderStatus(source.id, ProviderStatus.State.MAJOR_OUTAGE,
                null, source.pageUrl, System.currentTimeMillis());
        app.getSharedPreferences("provider_status", Context.MODE_PRIVATE).edit()
                .putString("status_" + source.id, outage.toJson().toString()).apply();
        assertEquals("T3 Connect: major outage", ProviderStatusStore.statusSummary(app, source));
        ProviderPreferences.setWatchStatus(app, source, false);
        assertFalse(ProviderPreferences.watchesStatus(app, source));
        assertEquals("Outage status only. No sign-in required.", ProviderStatusStore.statusSummary(app, source));
    }
}
