package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * Several accounts per provider: signing in to another account sets the first aside with its
 * numbers and history, and signing back in to it brings them back. (Switching itself goes through
 * the Android Keystore, which Robolectric lacks; the CI emulator gallery's accounts scene runs it.)
 */
@RunWith(RobolectricTestRunner.class)
public final class ProviderAccountSlotsTest {
    private Application app;
    private ProviderAccountSlots.Sealer keystore;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        keystore = ProviderAccountSlots.sealer;
        // No Keystore under Robolectric: "encrypt" by reversing, so a mix-up still shows.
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
    }

    @After
    public void tearDown() {
        ProviderAccountSlots.sealer = keystore;
    }

    private static AuthTokens tokens(String accountId, String email) {
        return new AuthTokens("access-" + email, "refresh", "", 0L, accountId, email);
    }

    @Test
    public void anotherSignInSetsTheFirstAccountAsideWithItsNumbers() {
        DemoMode.seed(app, UsageProvider.GROK_BUILD, System.currentTimeMillis());
        ProviderPreferences.setEmail(app, UsageProvider.GROK_BUILD, "first@example.com");
        String plan = ProviderPreferences.loadSnapshot(app, UsageProvider.GROK_BUILD).planType;

        SecureTokenStore.forgetPreviousAccount(app, UsageProvider.GROK_BUILD,
                tokens("", "first@example.com"), tokens("", "second@example.com"));

        // The new account starts clean...
        assertNull(ProviderPreferences.loadSnapshot(app, UsageProvider.GROK_BUILD));
        // ...and the first one is listed, with its email and plan.
        List<ProviderAccountSlots.Account> accounts = ProviderAccountSlots.accounts(app, UsageProvider.GROK_BUILD);
        assertEquals(1, accounts.size());
        assertEquals("first@example.com", accounts.get(0).label);
        assertEquals(plan, accounts.get(0).plan);
        assertFalse(accounts.get(0).active);
        assertTrue(ProviderAccountSlots.hasOthers(app, UsageProvider.GROK_BUILD));
    }

    @Test
    public void signingBackInBringsTheFirstAccountsHistoryBack() {
        DemoMode.seed(app, UsageProvider.GROK_BUILD, System.currentTimeMillis());
        ProviderPreferences.setEmail(app, UsageProvider.GROK_BUILD, "first@example.com");
        int samples = ProviderPreferences.loadUsageHistory(app, UsageProvider.GROK_BUILD,
                UsageHistory.MONTHLY).samples.size();
        assertTrue(samples > 0);

        SecureTokenStore.forgetPreviousAccount(app, UsageProvider.GROK_BUILD,
                tokens("", "first@example.com"), tokens("", "second@example.com"));
        ProviderPreferences.setEmail(app, UsageProvider.GROK_BUILD, "second@example.com");
        SecureTokenStore.forgetPreviousAccount(app, UsageProvider.GROK_BUILD,
                tokens("", "second@example.com"), tokens("", "first@example.com"));

        assertNotNull(ProviderPreferences.loadSnapshot(app, UsageProvider.GROK_BUILD));
        assertEquals(samples, ProviderPreferences.loadUsageHistory(app, UsageProvider.GROK_BUILD,
                UsageHistory.MONTHLY).samples.size());
        assertEquals("first@example.com", ProviderPreferences.getEmail(app, UsageProvider.GROK_BUILD));
        // Only the second account is set aside now.
        List<ProviderAccountSlots.Account> accounts = ProviderAccountSlots.accounts(app, UsageProvider.GROK_BUILD);
        assertEquals(1, accounts.size());
        assertEquals("second@example.com", accounts.get(0).label);
    }

    @Test
    public void codexKeepsItsOwnReadingAndResetCreditsPerAccount() {
        DemoMode.seed(app, UsageProvider.CODEX, System.currentTimeMillis());
        assertNotNull(AppPreferences.loadResetCredits(app));
        SecureTokenStore.forgetPreviousAccount(app, UsageProvider.CODEX,
                tokens("acct-1", "first@example.com"), tokens("acct-2", "second@example.com"));
        assertNull(AppPreferences.loadResetCredits(app));
        SecureTokenStore.forgetPreviousAccount(app, UsageProvider.CODEX,
                tokens("acct-2", "second@example.com"), tokens("acct-1", "first@example.com"));
        assertNotNull(AppPreferences.loadResetCredits(app));
        assertEquals("plus", ProviderPreferences.loadSnapshot(app, UsageProvider.CODEX).planType);
    }

    @Test
    public void theSameAccountAgainChangesNothing() {
        DemoMode.seed(app, UsageProvider.GROK_BUILD, System.currentTimeMillis());
        SecureTokenStore.forgetPreviousAccount(app, UsageProvider.GROK_BUILD,
                tokens("", "first@example.com"), tokens("", "First@Example.com"));
        assertTrue(ProviderAccountSlots.accounts(app, UsageProvider.GROK_BUILD).isEmpty());
        assertNotNull(ProviderPreferences.loadSnapshot(app, UsageProvider.GROK_BUILD));
    }

    @Test
    public void accountsAreToldApartByIdThenEmailThenKey() {
        assertEquals("id:a", SignInAccount.key(tokens("a", "x@example.com")));
        assertEquals("email:x@example.com", SignInAccount.key(tokens("", "X@Example.com ")));
        AuthTokens keyOne = new AuthTokens("sk-one-1111", "sk-one-1111", "", 0L, "api_key", "");
        AuthTokens keyTwo = new AuthTokens("sk-two-2222", "sk-two-2222", "", 0L, "api_key", "");
        assertTrue(SignInAccount.key(keyOne).startsWith("key:"));
        assertFalse(SignInAccount.key(keyOne).contains("sk-one"));
        assertEquals(SignInAccount.Change.DIFFERENT, SignInAccount.compare(keyOne, keyTwo));
        assertEquals(SignInAccount.Change.SAME, SignInAccount.compare(keyOne, keyOne));
        assertEquals("API key ending 2222", ProviderAccountSlots.labelFor(keyTwo, ""));
    }
}
