package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
public final class PriorityMetersTest {
    private static final List<UsageProvider> BOTH = Arrays.asList(UsageProvider.CODEX, UsageProvider.CLAUDE_CODE);
    private Context app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        AppPreferences.setDesign(app, AppPreferences.DESIGN_ONE_UI_9);
        long now = System.currentTimeMillis();
        DemoMode.seed(app, UsageProvider.CODEX, now);
        DemoMode.seed(app, UsageProvider.CLAUDE_CODE, now);
    }

    private static List<String> ids(List<PriorityPage.MeterChoice> choices) {
        List<String> out = new ArrayList<>();
        for (PriorityPage.MeterChoice c : choices) {
            out.add(c.id);
        }
        return out;
    }

    private static List<String> titles(List<PriorityPage.Limit> limits) {
        List<String> out = new ArrayList<>();
        for (PriorityPage.Limit l : limits) {
            out.add(l.title());
        }
        return out;
    }

    private PriorityPage page(UsageProvider... signedIn) {
        PriorityPage page = new PriorityPage();
        page.providers.addAll(Arrays.asList(signedIn));
        page.addPinnedMeters(app);
        return page;
    }

    @Test
    public void nothingIsPinnedUntilTheUserAddsAMeter() {
        assertTrue(PriorityPrefs.meters(app).isEmpty());
        PriorityPage page = page(UsageProvider.CODEX, UsageProvider.CLAUDE_CODE);
        assertTrue(page.meters.isEmpty());
        assertTrue("an empty Meters section does not keep Priority from reading all clear", page.allClear());
        assertEquals("Meters comes first by default", PriorityMeters.SECTION, PriorityPrefs.sectionOrder(app).get(0));
    }

    @Test
    public void thePickerOffersTheMetersSignedInProvidersReport() {
        List<PriorityPage.MeterChoice> choices = PriorityPage.meterChoices(app, BOTH);
        assertEquals(Arrays.asList("codex:five_hour", "codex:weekly", "claude_code:five_hour", "claude_code:weekly"),
                ids(choices));
        assertEquals("Claude · Weekly", choices.get(3).title);
        assertEquals("66% left", choices.get(3).summary);
        assertFalse(choices.get(3).pinned);
    }

    @Test
    public void pinnedMetersShowInTheirSavedOrderWithTheProviderName() {
        PriorityPage.setMeterPinned(app, "claude_code:weekly", true, null);
        PriorityPage.setMeterPinned(app, "codex:five_hour", true, null);
        PriorityPage page = page(UsageProvider.CODEX, UsageProvider.CLAUDE_CODE);
        assertEquals(Arrays.asList("Claude · Weekly", "ChatGPT · 5-hour"), titles(page.meters));
        assertEquals(66, page.meters.get(0).left);
        assertFalse(page.allClear());
        assertEquals("pinned meters lead the picker",
                Arrays.asList("claude_code:weekly", "codex:five_hour", "codex:weekly", "claude_code:five_hour"),
                ids(PriorityPage.meterChoices(app, BOTH)));
    }

    @Test
    public void aSignedOutProvidersMeterIsSkippedButStaysSaved() {
        PriorityPage.setMeterPinned(app, "claude_code:weekly", true, null);
        PriorityPage.setMeterPinned(app, "codex:weekly", true, null);
        PriorityPage page = page(UsageProvider.CODEX);
        assertEquals(Collections.singletonList("ChatGPT · Weekly"), titles(page.meters));
        assertEquals(Arrays.asList("claude_code:weekly", "codex:weekly"), PriorityPrefs.meters(app));
    }

    @Test
    public void pinningFromThePickerKeepsTheOrderItShows() {
        List<String> shown = Arrays.asList("codex:five_hour", "codex:weekly", "claude_code:five_hour",
                "claude_code:weekly");
        PriorityPage.setMeterPinned(app, "claude_code:weekly", true, shown);
        PriorityPage.setMeterPinned(app, "codex:weekly", true, shown);
        assertEquals(Arrays.asList("codex:weekly", "claude_code:weekly"), PriorityPrefs.meters(app));
        PriorityPage.setMeterOrder(app, Arrays.asList("claude_code:weekly", "codex:five_hour", "codex:weekly"));
        assertEquals(Arrays.asList("claude_code:weekly", "codex:weekly"), PriorityPrefs.meters(app));
        PriorityPage.setMeterPinned(app, "codex:weekly", false, shown);
        assertEquals(Collections.singletonList("claude_code:weekly"), PriorityPrefs.meters(app));
    }

    @Test
    public void theOneUiPickerOpensEmptyWhenNoProviderIsSignedIn() {
        ActivityController<DashboardReorderActivity> controller = ActivityController.of(
                new DashboardReorderActivity(), DashboardReorderActivity.meters(app)).setup();
        View root = controller.get().getWindow().getDecorView();
        assertEquals(0, find(root, RecyclerView.class).getAdapter().getItemCount());
        List<String> texts = new ArrayList<>();
        collect(root, texts);
        assertTrue(texts.toString(), texts.contains(PriorityPage.NO_METERS));
        assertTrue(texts.toString(), texts.contains(PriorityMeters.TITLE));
    }

    private static void collect(View root, List<String> out) {
        if (root instanceof TextView) {
            out.add(((TextView) root).getText().toString());
        } else if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out);
            }
        }
    }

    private static <T extends View> T find(View root, Class<T> type) {
        if (type.isInstance(root)) {
            return type.cast(root);
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Priority's Add meter opens the meter picker, never the Settings root (2.9.0-alpha.52 bug). */
    @Test
    public void addMeterOpensTheMeterPickerNotSettings() {
        assertTrue(GlassApp.isGlassPage(GlassScreens.PRIORITY_METERS));
        assertTrue(GlassApp.isGlassPage(GlassScreens.PREFIX + "provider:claude_code"));
        assertFalse(GlassApp.isGlassPage(SettingsActivity.normalizePage(GlassScreens.PRIORITY_METERS)));
    }
}
