package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public final class ProviderCatalog {
    public enum SignIn {
        BROWSER,
        LOOPBACK,
        DEVICE_CODE,
        CODE_PASTE,
        API_KEY,
        NONE
    }

    public static final class Entry {
        public final UsageProvider provider;
        public final SignIn signIn;
        public final String meters;
        public final String signInSummary;
        public final String keyUrl;
        public final boolean acceptsApiKey;
        public final boolean inferred;

        Entry(UsageProvider provider, SignIn signIn, String meters, String signInSummary,
                String keyUrl, boolean acceptsApiKey, boolean inferred) {
            this.provider = provider;
            this.signIn = signIn;
            this.meters = meters;
            this.signInSummary = signInSummary;
            this.keyUrl = keyUrl == null ? "" : keyUrl;
            this.acceptsApiKey = acceptsApiKey;
            this.inferred = inferred;
        }

        public String pickerSummary() {
            return meters + " · " + signInSummary;
        }

        public boolean usesSignInScreen() {
            return signIn != SignIn.BROWSER;
        }
    }

    private static final Entry[] ENTRIES = {
            new Entry(UsageProvider.CODEX, SignIn.BROWSER,
                    "5-hour and weekly limits, reset credits", "ChatGPT sign-in", "", false, false),
            new Entry(UsageProvider.CLAUDE_CODE, SignIn.BROWSER,
                    "5-hour and weekly limits", "Claude sign-in", "", false, false),
            new Entry(UsageProvider.GROK_BUILD, SignIn.BROWSER,
                    "Included usage and extra spend", "Grok Build sign-in (formerly Cursor)", "", false, false),
            new Entry(UsageProvider.COPILOT, SignIn.DEVICE_CODE,
                    "Monthly premium requests and chat", "GitHub sign-in", "", false, false),
            new Entry(UsageProvider.KIMI, SignIn.DEVICE_CODE,
                    "5-hour and weekly limits", "Kimi sign-in",
                    "https://www.kimi.com/code/console", true, false),
            new Entry(UsageProvider.FACTORY, SignIn.DEVICE_CODE,
                    "5-hour, weekly and monthly limits", "Factory sign-in", "", false, false),
            new Entry(UsageProvider.GROK, SignIn.DEVICE_CODE,
                    "SuperGrok credits for the billing period", "xAI sign-in", "", false, false),
            new Entry(UsageProvider.ANTIGRAVITY, SignIn.LOOPBACK,
                    "Gemini and Claude model limits, 5-hour and weekly", "Google sign-in", "",
                    false, false),
            new Entry(UsageProvider.DEVIN, SignIn.CODE_PASTE,
                    "Daily and weekly quota", "Devin session", "", false, false),
            new Entry(UsageProvider.WINDSURF, SignIn.CODE_PASTE,
                    "Daily and weekly quota", "Windsurf token", "", false, false),
            new Entry(UsageProvider.AUGMENT, SignIn.CODE_PASTE,
                    "Monthly credits", "Augment sign-in", "", false, false),
            new Entry(UsageProvider.CLINE, SignIn.DEVICE_CODE,
                    "5-hour, weekly and monthly limits", "Cline sign-in", "", false, false),
            new Entry(UsageProvider.OPENCODE_GO, SignIn.DEVICE_CODE,
                    "5-hour, weekly and monthly limits", "OpenCode sign-in",
                    "https://opencode.ai/auth", true, false),
            new Entry(UsageProvider.OPENCODE_FREE, SignIn.NONE,
                    "Daily free limit reset", "No sign-in", "", false, false),
            new Entry(UsageProvider.MINIMAX, SignIn.DEVICE_CODE,
                    "Coding plan prompts per window", "MiniMax sign-in",
                    "https://platform.minimax.io/user-center/basic-information/interface-key",
                    true, false),
            new Entry(UsageProvider.ZAI, SignIn.API_KEY,
                    "5-hour and weekly limits", "API key",
                    "https://z.ai/manage-apikey/apikey-list", true, false),
            new Entry(UsageProvider.KIRO, SignIn.DEVICE_CODE,
                    "Monthly credits", "AWS Builder ID", "", false, false),
            new Entry(UsageProvider.AMP, SignIn.API_KEY,
                    "Free daily usage, plan usage and credits", "Access token",
                    "https://ampcode.com/settings", true, false),
            new Entry(UsageProvider.OPENROUTER, SignIn.LOOPBACK,
                    "Key limit and credit balance", "OpenRouter sign-in",
                    "https://openrouter.ai/settings/keys", true, false),
            new Entry(UsageProvider.KILO, SignIn.DEVICE_CODE,
                    "Credit balance", "Kilo sign-in", "https://app.kilo.ai/profile", true,
                    false),
            new Entry(UsageProvider.CODEBUFF, SignIn.DEVICE_CODE,
                    "Subscription credits", "Codebuff sign-in", "", false, false),
            new Entry(UsageProvider.SYNTHETIC, SignIn.API_KEY,
                    "Weekly credits and hourly search", "API key",
                    "https://synthetic.new/billing", true, false),
            new Entry(UsageProvider.CHUTES, SignIn.API_KEY,
                    "4-hour and monthly subscription caps", "API key",
                    "https://chutes.ai/app/settings/api-keys", true, false),
            new Entry(UsageProvider.V0, SignIn.API_KEY,
                    "Monthly credits and rate limits", "API key",
                    "https://v0.app/settings/keys", true, false),
            new Entry(UsageProvider.WARP, SignIn.API_KEY,
                    "Monthly credits and add-on credits", "API key",
                    "https://oz.warp.dev/settings", true, false),
    };

    private static final EnumSet<UsageProvider> TESTED = EnumSet.of(
            UsageProvider.CODEX, UsageProvider.CLAUDE_CODE, UsageProvider.GROK_BUILD,
            UsageProvider.GROK, UsageProvider.ANTIGRAVITY, UsageProvider.OPENCODE_FREE);

    public static final String UNTESTED_HEADER = "Untested";
    public static final String UNTESTED_FOOTER =
            "These haven't been checked against a real account yet, so their numbers may be off.";

    private ProviderCatalog() {
    }

    public static boolean isTested(UsageProvider provider) {
        return TESTED.contains(provider);
    }

    public static List<UsageProvider> tested(List<UsageProvider> providers) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider provider : providers) {
            if (isTested(provider)) result.add(provider);
        }
        return result;
    }

    public static List<UsageProvider> untested(List<UsageProvider> providers) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider provider : providers) {
            if (!isTested(provider)) result.add(provider);
        }
        return result;
    }

    public static Entry get(UsageProvider provider) {
        for (Entry entry : ENTRIES) {
            if (entry.provider == provider) return entry;
        }
        return new Entry(provider, SignIn.BROWSER, "Usage limits",
                provider.accountName + " sign-in", "", false, false);
    }

    public static String meterTitle(UsageProvider provider, String cadence) {
        return provider == UsageProvider.GROK_BUILD ? "Included usage · " + cadence : cadence;
    }

    public static List<UsageProvider> recommendedOrder() {
        List<UsageProvider> order = new ArrayList<>();
        for (Entry entry : ENTRIES) order.add(entry.provider);
        for (UsageProvider provider : UsageProvider.values()) {
            if (!order.contains(provider)) order.add(provider);
        }
        return order;
    }

    public static List<UsageProvider> pickerProviders(Collection<UsageProvider> connected,
            String query) {
        List<UsageProvider> result = new ArrayList<>();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (UsageProvider provider : recommendedOrder()) {
            if (connected != null && connected.contains(provider)) continue;
            if (!needle.isEmpty() && !matches(provider, needle)) continue;
            result.add(provider);
        }
        return result;
    }

    static boolean matches(UsageProvider provider, String needle) {
        Entry entry = get(provider);
        String haystack = (provider.displayName + " " + provider.accountName + " "
                + provider.vendorName + " " + entry.meters + " " + entry.signInSummary)
                .toLowerCase(Locale.ROOT);
        return haystack.contains(needle);
    }
}
