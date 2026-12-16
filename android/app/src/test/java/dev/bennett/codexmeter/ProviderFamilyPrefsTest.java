package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class ProviderFamilyPrefsTest {
    private static final UsageProvider CODEX = UsageProvider.CODEX;
    private static final UsageProvider CLAUDE = UsageProvider.CLAUDE_CODE;
    private static final UsageProvider BUILD = UsageProvider.GROK_BUILD;
    private static final UsageProvider GROK = UsageProvider.GROK;
    private static final UsageProvider GO = UsageProvider.OPENCODE_GO;
    private static final UsageProvider FREE = UsageProvider.OPENCODE_FREE;

    private Application app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        ProviderPreferences.setGrokLogo(app, null);
    }

    private SharedPreferences stored() {
        return app.getSharedPreferences("codex_meter_providers_v1", Context.MODE_PRIVATE);
    }

    private void upgradeFrom(String enabled, String order, String selected) {
        SharedPreferences.Editor editor = stored().edit().putString("enabled_providers", enabled);
        if (order != null) editor.putString("provider_order", order);
        if (selected != null) editor.putString("selected_provider", selected);
        editor.commit();
    }

    @Test
    public void tabsSavedWithBothMembersShowEachFamilyOnce() {
        upgradeFrom("codex,claude_code,cursor,grok,opencode_go,opencode_free",
                "claude_code,grok,codex,opencode_free,cursor,opencode_go", null);

        assertEquals(Arrays.asList(CLAUDE, BUILD, CODEX, GO), ProviderPreferences.getEnabled(app));
        assertEquals(Arrays.asList(CLAUDE, BUILD, CODEX, GO),
                ProviderPreferences.getOrder(app).subList(0, 4));
        assertEquals("the stored list is left as it was",
                "codex,claude_code,cursor,grok,opencode_go,opencode_free",
                stored().getString("enabled_providers", null));
    }

    @Test
    public void readingTwiceGivesTheSameTabs() {
        upgradeFrom("codex,grok,opencode_free", "grok,opencode_free,codex", "grok");
        List<UsageProvider> first = ProviderPreferences.getEnabled(app);
        ProviderPreferences.setOrder(app, ProviderPreferences.getOrder(app));
        ProviderPreferences.setEnabledProviders(app, first);

        assertEquals(first, ProviderPreferences.getEnabled(app));
        assertEquals(Arrays.asList(BUILD, GO, CODEX), first);
    }

    @Test
    public void aFamilyIsOnWhenOnlyItsOtherMemberWasSaved() {
        upgradeFrom("codex,grok,opencode_free", null, null);

        assertTrue(ProviderPreferences.isEnabled(app, BUILD));
        assertTrue(ProviderPreferences.isEnabled(app, GROK));
        assertTrue(ProviderPreferences.isEnabled(app, GO));
        assertFalse(ProviderPreferences.isEnabled(app, CLAUDE));
        assertEquals(Arrays.asList(CODEX, BUILD, GO), ProviderPreferences.getEnabled(app));
    }

    @Test
    public void theTabSavedForEitherMemberOpensTheFamilyTab() {
        upgradeFrom("codex,cursor,grok,opencode_free", null, "grok");
        assertEquals(BUILD, ProviderPreferences.getSelected(app));

        ProviderPreferences.setSelected(app, FREE);
        assertEquals(GO, ProviderPreferences.getSelected(app));
        assertEquals(GO, ProviderPreferences.shown(app, FREE));
    }

    @Test
    public void pickingTheOtherGrokAccountKindIsRemembered() {
        upgradeFrom("codex,cursor,grok", "codex,cursor,grok", "cursor");

        ProviderPreferences.setShown(app, GROK);

        assertEquals(GROK, ProviderPreferences.shown(app, BUILD));
        assertEquals(Arrays.asList(CODEX, GROK), ProviderPreferences.getEnabled(app));
        assertEquals("the open tab follows the pick", GROK, ProviderPreferences.getSelected(app));
        assertEquals(Arrays.asList(CODEX, GROK), ProviderPreferences.getOrder(app).subList(0, 2));
    }

    @Test
    public void turningAFamilyOffAndOnKeepsOneTab() {
        upgradeFrom("codex,cursor,grok,opencode_go,opencode_free", null, null);

        assertTrue(ProviderPreferences.setEnabled(app, GROK, false));
        assertEquals(Arrays.asList(CODEX, GO), ProviderPreferences.getEnabled(app));
        assertFalse(ProviderPreferences.isEnabled(app, BUILD));

        assertTrue(ProviderPreferences.setEnabled(app, BUILD, true));
        assertEquals(Arrays.asList(CODEX, BUILD, GO), ProviderPreferences.getEnabled(app));
    }

    @Test
    public void theLastTabCannotBeTurnedOffThroughEitherMember() {
        upgradeFrom("cursor,grok", null, null);

        assertFalse(ProviderPreferences.setEnabled(app, GROK, false));
        assertEquals(Arrays.asList(BUILD), ProviderPreferences.getEnabled(app));
    }

    @Test
    public void reorderingKeepsEveryBackendStored() {
        upgradeFrom("codex,cursor,grok,opencode_free", "codex,cursor,grok,opencode_go,opencode_free", null);
        List<UsageProvider> rows = new ArrayList<>(ProviderPreferences.getOrder(app));
        rows.add(0, rows.remove(rows.indexOf(GO)));

        ProviderPreferences.setOrder(app, rows);

        assertEquals(rows, ProviderPreferences.getOrder(app));
        assertEquals(Arrays.asList(GO, CODEX, BUILD), ProviderPreferences.getEnabled(app));
        List<String> saved = Arrays.asList(stored().getString("provider_order", "").split(","));
        assertEquals(UsageProvider.values().length, saved.size());
        assertEquals(saved.indexOf("opencode_go") + 1, saved.indexOf("opencode_free"));
        assertEquals(saved.indexOf("cursor") + 1, saved.indexOf("grok"));
    }

    @Test
    public void widgetsKeepTheMemberTheyWereSavedWith() {
        stored().edit().putString("widget_provider_7", "grok,codex")
                .putString("widget_provider_8", "cursor,grok,opencode_free,opencode_go").commit();

        assertEquals(Arrays.asList(GROK, CODEX), ProviderPreferences.getWidgetProviders(app, 7));
        assertEquals(GROK, ProviderPreferences.getWidgetProvider(app, 7));
        assertEquals(Arrays.asList(BUILD, GO), ProviderPreferences.getWidgetProviders(app, 8));
        assertEquals(Arrays.asList(BUILD, GO), ProviderPreferences.getLockWidgetProviders(app, 8, 2));
        assertTrue(ProviderPreferences.hasWidgetFor(app, GROK));

        ProviderPreferences.setWidgetProviders(app, 7, ProviderPreferences.getWidgetProviders(app, 7));
        assertEquals("grok,codex", stored().getString("widget_provider_7", null));
    }

    @Test
    public void perMemberSettingsStayUnderTheirOwnIds() {
        ProviderPreferences.setDashboardSectionVisible(app, BUILD, DashboardSections.WEEKLY, false);
        ProviderPreferences.setDashboardOrder(app, GROK, Arrays.asList(DashboardSections.USAGE_HISTORY));

        assertFalse(ProviderPreferences.isDashboardSectionVisible(app, BUILD, DashboardSections.WEEKLY));
        assertTrue(ProviderPreferences.isDashboardSectionVisible(app, GROK, DashboardSections.WEEKLY));
        assertEquals(DashboardSections.USAGE_HISTORY, ProviderPreferences.getDashboardOrder(app, GROK));
        assertEquals("", ProviderPreferences.getDashboardOrder(app, BUILD));
    }

    @Test
    public void theFreeLimitCardShowsUntilItIsHidden() {
        assertTrue(GO.hasFreeLimit());
        assertFalse(FREE.hasFreeLimit());
        assertTrue(ProviderPreferences.isDashboardSectionVisible(app, GO, DashboardSections.FREE_LIMIT));

        ProviderPreferences.setDashboardSectionVisible(app, GO, DashboardSections.FREE_LIMIT, false);
        assertFalse(ProviderPreferences.isDashboardSectionVisible(app, GO, DashboardSections.FREE_LIMIT));

        ProviderPreferences.setDashboardSectionVisible(app, GO, DashboardSections.FREE_LIMIT, true);
        assertTrue(ProviderPreferences.isDashboardSectionVisible(app, GO, DashboardSections.FREE_LIMIT));
    }

    @Test
    public void theFreeLimitCardCanBeMovedInTheEditor() {
        List<String> sections = new ArrayList<>(DashboardSections.providerSections(null,
                GO.usualDashboardSections()));
        sections.add(DashboardSections.FREE_LIMIT);
        assertEquals("it starts at the bottom", DashboardSections.FREE_LIMIT,
                DashboardSections.resolveOrder(ProviderPreferences.getDashboardOrder(app, GO), sections)
                        .get(sections.size() - 1));

        ProviderPreferences.setDashboardOrder(app, GO,
                Arrays.asList(DashboardSections.FREE_LIMIT, DashboardSections.USAGE_HISTORY));
        assertEquals(DashboardSections.FREE_LIMIT, DashboardSections.resolveOrder(
                ProviderPreferences.getDashboardOrder(app, GO), sections).get(0));
    }

    @Test
    public void grokDrawsTheGrokBuildLogoUntilTheOtherIsChosen() {
        assertEquals(ProviderFamily.LOGO_GROK_BUILD, ProviderPreferences.getGrokLogo(app));
        assertEquals(R.drawable.ic_provider_cursor, ProvidersActivity.iconRes(BUILD));
        assertEquals(R.drawable.ic_provider_cursor, ProvidersActivity.iconRes(GROK));

        ProviderPreferences.setGrokLogo(app, ProviderFamily.LOGO_GROK);

        assertEquals(ProviderFamily.LOGO_GROK, ProviderPreferences.getGrokLogo(app));
        assertEquals(R.drawable.ic_provider_grok, ProvidersActivity.iconRes(BUILD));
        assertEquals(R.drawable.ic_provider_grok, ProvidersActivity.iconRes(GROK));
        assertEquals(R.drawable.ic_provider_opencode_go, ProvidersActivity.iconRes(FREE));
    }

    @Test
    public void theAccountMenuListsBothGrokBackendsTogether() {
        List<List<ProviderAccountSlots.Account>> perKind = new ArrayList<>();
        perKind.add(Arrays.asList(
                new ProviderAccountSlots.Account("b1", "work@example.com", "Pro", true),
                new ProviderAccountSlots.Account("b2", "old@example.com", "", false)));
        perKind.add(Arrays.asList(
                new ProviderAccountSlots.Account("g1", "me@example.com", "SuperGrok", true)));

        List<ProviderAccountSlots.Account> menu =
                AccountSwitcher.merged(Arrays.asList(BUILD, GROK), perKind, GROK);

        assertEquals(3, menu.size());
        assertEquals("work@example.com · Grok Build · Pro", menu.get(0).summary());
        assertEquals("Grok Build", menu.get(1).detail());
        assertEquals("Grok · SuperGrok", menu.get(2).detail());
        assertFalse("the other backend's signed-in account is not the one showing", menu.get(0).active);
        assertFalse("but it needs no slot switch", menu.get(0).parked);
        assertTrue(menu.get(1).parked);
        assertTrue(menu.get(2).active);
        assertEquals(BUILD, menu.get(0).provider);
        assertEquals(GROK, menu.get(2).provider);
    }

    @Test
    public void pickingTheOtherBackendsSignedInAccountSwitchesTheShownMember() throws Exception {
        upgradeFrom("codex,cursor,grok", null, "cursor");
        ProviderAccountSlots.Account other = new ProviderAccountSlots.Account(
                "g1", "me@example.com", "SuperGrok", true).shownAs(GROK, "Grok", false);

        assertTrue(AccountSwitcher.activate(app, other, BUILD));

        assertEquals(GROK, ProviderPreferences.shown(app, BUILD));
        assertEquals(GROK, ProviderPreferences.getSelected(app));
    }

    @Test
    public void aSingleProvidersAccountsHaveNoKindLine() {
        ProviderAccountSlots.Account plain =
                new ProviderAccountSlots.Account("k", "me@example.com", "Max", true);
        assertEquals("Max", plain.detail());
        assertEquals("me@example.com · Max", plain.summary());
        assertEquals("me@example.com", new ProviderAccountSlots.Account("k", "me@example.com", "", true)
                .summary());
    }
}
