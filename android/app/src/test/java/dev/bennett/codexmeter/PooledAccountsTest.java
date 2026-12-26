package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class PooledAccountsTest {
    private static final UsageProvider CLAUDE = UsageProvider.CLAUDE_CODE;
    private static final long FIVE_HOURS = 18_000L;
    private Application app;
    private ProviderAccountSlots.Sealer keystore;
    private ProviderAccountSlots.Fetcher network;
    private java.util.function.LongSupplier wallClock;
    private long now;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        keystore = ProviderAccountSlots.sealer;
        network = ProviderAccountSlots.fetcher;
        wallClock = ProviderAccountSlots.clock;
        now = System.currentTimeMillis();
        ProviderAccountSlots.clock = () -> now;
        ProviderAccountSlots.sealer = new ProviderAccountSlots.Sealer() {
            @Override
            public String seal(String plain) {
                return new StringBuilder(plain).reverse().toString();
            }

            @Override
            public String open(String sealed) {
                return new StringBuilder(sealed).reverse().toString();
            }
        };
        ProviderAccountSlots.forgetAll(app);
        ProviderPreferences.clearProvider(app, CLAUDE);
        ProviderPreferences.setFamilyViewAll(app, CLAUDE, false);
    }

    @After
    public void tearDown() {
        ProviderAccountSlots.sealer = keystore;
        ProviderAccountSlots.fetcher = network;
        ProviderAccountSlots.clock = wallClock;
    }

    private static AuthTokens tokens(String email) {
        return new AuthTokens("access-" + email, "refresh-" + email, "", Long.MAX_VALUE, "", email);
    }

    private UsageSnapshot snapshot(int used) {
        return new UsageSnapshot("Pro", true, false,
                new UsageWindow(used, FIVE_HOURS, 0L, (now + 3_600_000L) / 1000L), null,
                Collections.emptyList(), null, -1, now);
    }

    private void park(String email, String next, int used) {
        ProviderPreferences.setEmail(app, CLAUDE, email);
        ProviderPreferences.saveSnapshot(app, CLAUDE, snapshot(used));
        SecureTokenStore.forgetPreviousAccount(app, CLAUDE, tokens(email), tokens(next));
    }

    private ProviderAccountSlots.Account parked(String email) {
        for (ProviderAccountSlots.Account account : ProviderAccountSlots.roster(app, CLAUDE)) {
            if (account.label.equals(email)) return account;
        }
        return null;
    }

    @Test
    public void allNeedsTwoAccountsAndFallsBackWhenOneIsLeft() {
        park("work@example.com", "home@example.com", 20);
        ProviderPreferences.setFamilyViewAll(app, CLAUDE, true);
        assertFalse(PooledAccounts.isAll(app, CLAUDE));
        assertNull(PooledAccounts.widgetChoice(app, CLAUDE, ""));

        park("home@example.com", "third@example.com", 60);
        assertTrue(PooledAccounts.offersAll(app, CLAUDE));
        assertTrue(PooledAccounts.isAll(app, CLAUDE));
        PooledAccounts.WidgetChoice choice = PooledAccounts.widgetChoice(app, CLAUDE, "");
        assertEquals("Same as app", choice.labels.get(0));
        assertEquals("All", choice.labels.get(1));
        assertEquals(4, choice.labels.size());
        assertEquals(0, choice.selected);

        ProviderAccountSlots.remove(app, CLAUDE, "email:work@example.com");
        assertFalse(PooledAccounts.isAll(app, CLAUDE));
        assertTrue(ProviderPreferences.isFamilyViewAll(app, CLAUDE));
    }

    @Test
    public void parkedAccountsCarryTheirOwnNumbersIntoThePool() {
        park("work@example.com", "home@example.com", 20);
        park("home@example.com", "third@example.com", 60);

        PooledUsage.Pool pool = PooledAccounts.pool(app, CLAUDE);
        PooledUsage.Meter five = pool.meter(DashboardSections.FIVE_HOUR);
        assertEquals(2, five.reporting);
        assertEquals(60, five.remainingPercent);
        assertEquals(1, PooledAccounts.visibleMeters(app, CLAUDE, pool).size());

        ProviderPreferences.setDashboardSectionVisible(app, CLAUDE, DashboardSections.FIVE_HOUR,
                false);
        assertTrue(PooledAccounts.visibleMeters(app, CLAUDE, pool).isEmpty());
        ProviderPreferences.setDashboardSectionVisible(app, CLAUDE, DashboardSections.FIVE_HOUR,
                true);
    }

    @Test
    public void refreshFetchesEachParkedAccountWithItsOwnTokensAndKeepsRotatedOnes() {
        park("work@example.com", "home@example.com", 20);
        park("home@example.com", "third@example.com", 60);
        List<String> seen = new ArrayList<>();
        ProviderAccountSlots.fetcher = (context, provider, tokens, previous) -> {
            seen.add(tokens.accessToken);
            assertNotNull(previous);
            return new ProviderAccountSlots.Fetched(new AuthTokens("rotated-" + tokens.email,
                    tokens.refreshToken, "", Long.MAX_VALUE, "", tokens.email), snapshot(90), "");
        };

        assertEquals(2, ProviderAccountSlots.refreshParked(app, CLAUDE));
        assertEquals(java.util.Arrays.asList("access-work@example.com", "access-home@example.com"),
                seen);
        assertEquals(10, parked("work@example.com").snapshot.fiveHour.remainingPercent());
        assertEquals(10, PooledAccounts.pool(app, CLAUDE).meter(DashboardSections.FIVE_HOUR)
                .remainingPercent);

        seen.clear();
        assertEquals(0, ProviderAccountSlots.refreshParked(app, CLAUDE));
        assertTrue(seen.isEmpty());

        now += ProviderAccountSlots.MIN_PARKED_GAP_MILLIS;
        assertEquals(2, ProviderAccountSlots.refreshParked(app, CLAUDE));
        assertEquals(java.util.Arrays.asList("rotated-work@example.com",
                "rotated-home@example.com"), seen);
    }

    @Test
    public void aFailedFetchKeepsTheLastGoodNumbersAndBacksOff() {
        park("work@example.com", "home@example.com", 20);
        park("home@example.com", "third@example.com", 60);
        int[] calls = {0};
        ProviderAccountSlots.fetcher = (context, provider, tokens, previous) -> {
            calls[0]++;
            throw new java.io.IOException("offline");
        };

        assertEquals(0, ProviderAccountSlots.refreshParked(app, CLAUDE));
        assertEquals(2, calls[0]);
        assertEquals(80, parked("work@example.com").snapshot.fiveHour.remainingPercent());
        assertFalse(parked("work@example.com").needsSignIn);

        now += ProviderAccountSlots.MIN_PARKED_GAP_MILLIS;
        ProviderAccountSlots.refreshParked(app, CLAUDE);
        assertEquals(2, calls[0]);

        now += StatusPollPolicy.MAX_BACKOFF_MS * 2;
        ProviderAccountSlots.refreshParked(app, CLAUDE);
        assertEquals(4, calls[0]);
    }

    @Test
    public void aRejectedAccountIsMarkedAndKept() {
        park("work@example.com", "home@example.com", 20);
        park("home@example.com", "third@example.com", 60);
        ProviderAccountSlots.fetcher = (context, provider, tokens, previous) -> {
            if (tokens.email.startsWith("work")) {
                throw new ProviderClient.Unauthorized("rejected");
            }
            return new ProviderAccountSlots.Fetched(tokens, snapshot(50), "");
        };

        assertEquals(1, ProviderAccountSlots.refreshParked(app, CLAUDE));
        ProviderAccountSlots.Account work = parked("work@example.com");
        assertTrue(work.needsSignIn);
        assertEquals(80, work.snapshot.fiveHour.remainingPercent());
        assertFalse(parked("home@example.com").needsSignIn);
        assertEquals(2, ProviderAccountSlots.count(app, CLAUDE));
        for (PooledUsage.Member member : PooledAccounts.members(app, CLAUDE)) {
            assertEquals(member.label.startsWith("work"), member.needsSignIn);
        }

        ProviderAccountSlots.fetcher = (context, provider, tokens, previous) ->
                new ProviderAccountSlots.Fetched(tokens, snapshot(30), "");
        now += StatusPollPolicy.MAX_BACKOFF_MS * 2;
        ProviderAccountSlots.refreshParked(app, CLAUDE);
        assertFalse(parked("work@example.com").needsSignIn);
    }

    @Test
    public void aRefreshedParkedAccountComesBackWithItsNewNumbers() {
        park("work@example.com", "home@example.com", 20);
        park("home@example.com", "third@example.com", 60);
        ProviderAccountSlots.fetcher = (context, provider, tokens, previous) ->
                new ProviderAccountSlots.Fetched(tokens, snapshot(95), "");
        ProviderAccountSlots.refreshParked(app, CLAUDE);

        SecureTokenStore.forgetPreviousAccount(app, CLAUDE, tokens("third@example.com"),
                tokens("work@example.com"));

        assertEquals(5, ProviderPreferences.loadSnapshot(app, CLAUDE).fiveHour.remainingPercent());
        assertEquals("work@example.com", ProviderPreferences.getEmail(app, CLAUDE));
    }

    @Test
    public void aWidgetShowsItsChosenAccountOrThePool() {
        park("work@example.com", "home@example.com", 20);
        park("home@example.com", "third@example.com", 60);
        String family = ProviderFamily.id(CLAUDE);
        String work = WidgetAccounts.memberId(CLAUDE.id, "email:work@example.com");

        assertNull(PooledAccounts.widgetSnapshot(app, CLAUDE, ""));
        assertEquals(60, PooledAccounts.widgetSnapshot(app, CLAUDE,
                WidgetAccounts.with("", family, WidgetAccounts.ALL)).fiveHour.remainingPercent());
        assertEquals(80, PooledAccounts.widgetSnapshot(app, CLAUDE,
                WidgetAccounts.with("", family, work)).fiveHour.remainingPercent());
        assertEquals("work@example.com", PooledAccounts.choiceLabel(app, CLAUDE,
                WidgetAccounts.with("", family, work)));

        ProviderPreferences.setFamilyViewAll(app, CLAUDE, true);
        assertEquals(60, PooledAccounts.widgetSnapshot(app, CLAUDE, "").fiveHour
                .remainingPercent());
        assertEquals(80, PooledAccounts.widgetSnapshot(app, CLAUDE,
                WidgetAccounts.with("", family, work)).fiveHour.remainingPercent());
        String gone = WidgetAccounts.with("", family,
                WidgetAccounts.memberId(CLAUDE.id, "email:gone@example.com"));
        assertEquals(60, PooledAccounts.widgetSnapshot(app, CLAUDE, gone).fiveHour
                .remainingPercent());
        assertEquals("Same as app", PooledAccounts.choiceLabel(app, CLAUDE, gone));
    }

    @Test
    public void widgetOptionsKeepTheAccountChoice() {
        String stored = WidgetAccounts.with("", "codex", WidgetAccounts.ALL);
        AppPreferences.saveWidgetOptions(app, 7, WidgetOptions.defaults().withAccounts(stored));
        assertEquals(stored, AppPreferences.loadWidgetOptions(app, 7).accounts);
        assertEquals(stored, AppPreferences.loadWidgetOptions(app, 7)
                .withPercentSymbol(false).withTwoToneBars(true).accounts);
        assertEquals("", AppPreferences.loadWidgetOptions(app, 8).accounts);

        AppPreferences.saveLockWidgetOptions(app, 9, LockWidgetOptions.defaults()
                .withAccounts(stored));
        assertEquals(stored, AppPreferences.loadLockWidgetOptions(app, 9).accounts);
        assertEquals(stored, AppPreferences.loadLockWidgetOptions(app, 9)
                .withVisibleMeters("weekly").accounts);
        assertEquals("", AppPreferences.loadLockWidgetOptions(app, 10).accounts);
    }
}
