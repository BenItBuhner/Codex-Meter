package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public final class ProviderCatalog {
    // Status-only sources never enter the usage picker, account store or refresh queue.
    static List<ProviderStatusSources.Source> statusOnly() {
        return java.util.Collections.singletonList(ProviderStatusSources.T3_CONNECT);
    }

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
                    "Weekly limit and extra spend", "Grok Build sign-in (formerly Cursor)", "", false, false),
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
        for (UsageProvider provider : ProviderFamily.shown(recommendedOrder(),
                ProviderFamily::primary)) {
            if (connectable(provider, connected).isEmpty()) continue;
            if (!needle.isEmpty() && !matches(provider, needle)) continue;
            result.add(provider);
        }
        return result;
    }

    public static List<UsageProvider> connectable(UsageProvider provider,
            Collection<UsageProvider> connected) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider member : ProviderFamily.family(provider)) {
            if (get(member).signIn == SignIn.NONE) continue;
            if (connected != null && connected.contains(member)) continue;
            result.add(member);
        }
        return result;
    }

    public static List<UsageProvider> signInKinds(UsageProvider provider) {
        return ProviderFamily.choosesAccountKind(provider)
                ? connectable(provider, null) : new ArrayList<>();
    }

    public static String kindSummary(UsageProvider member) {
        return member == UsageProvider.GROK_BUILD ? "Formerly Cursor" : get(member).signInSummary;
    }

    public static String signInLabel(UsageProvider provider) {
        return signInKinds(provider).size() > 1
                ? "Sign in to " + provider.displayName : provider.signInLabel();
    }

    public static String signInAccount(UsageProvider provider) {
        List<UsageProvider> kinds = signInKinds(provider);
        if (kinds.size() < 2) return provider.signInAccount();
        StringBuilder names = new StringBuilder("your ");
        for (int i = 0; i < kinds.size(); i++) {
            if (i > 0) names.append(" or ");
            names.append(kinds.get(i).accountName);
        }
        return names.append(" account").toString();
    }

    public static String signInIntro(UsageProvider provider) {
        String limits;
        if (provider == UsageProvider.GROK_BUILD) {
            limits = provider.displayName
                    + " usage and when it refreshes, plus any extra spend on top of your plan";
        } else if (provider == UsageProvider.CLAUDE_CODE) {
            limits = provider.displayName
                    + " 5-hour and weekly limits, plus any model-only allocation your plan has";
        } else {
            limits = provider.backendName + " " + midSentence(get(provider).meters);
        }
        return "See your " + limits + ". Sign in with " + signInAccount(provider)
                + ". Your tokens stay encrypted on this device.";
    }

    static String midSentence(String phrase) {
        if (phrase.length() < 2 || phrase.startsWith("Gemini") || phrase.startsWith("SuperGrok")) {
            return phrase;
        }
        return Character.toLowerCase(phrase.charAt(0)) + phrase.substring(1);
    }

    public static String kindLabel(UsageProvider member) {
        return member.backendName + " · " + kindSummary(member);
    }

    public static String pickerSummary(UsageProvider provider) {
        if (ProviderFamily.primary(provider) == UsageProvider.GROK_BUILD) {
            return "Weekly limit or SuperGrok credits · Grok Build or xAI sign-in";
        }
        if (ProviderFamily.primary(provider) == UsageProvider.OPENCODE_GO) {
            return "5-hour, weekly and monthly limits, daily free reset · OpenCode sign-in";
        }
        return get(provider).pickerSummary();
    }

    static boolean matches(UsageProvider provider, String needle) {
        StringBuilder haystack = new StringBuilder(pickerSummary(provider));
        for (UsageProvider member : ProviderFamily.family(provider)) {
            Entry entry = get(member);
            haystack.append(' ').append(member.displayName).append(' ').append(member.backendName)
                    .append(' ').append(member.accountName).append(' ').append(member.vendorName)
                    .append(' ').append(entry.meters).append(' ').append(entry.signInSummary);
        }
        return haystack.toString().toLowerCase(Locale.ROOT).contains(needle);
    }
}
