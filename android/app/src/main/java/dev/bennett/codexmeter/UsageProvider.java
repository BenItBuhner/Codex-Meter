package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public enum UsageProvider {
    CODEX("codex", "ChatGPT", "ChatGPT", "ChatGPT", "OpenAI"),
    CLAUDE_CODE("claude_code", "Claude", "Claude", "Claude", "Anthropic"),
    GROK_BUILD("cursor", "Grok", "Grok Build", "Grok Build", "Grok Build"),
    COPILOT("copilot", "Copilot", "Copilot", "GitHub", "GitHub"),
    KIMI("kimi", "Kimi Code", "Kimi Code", "Kimi", "Moonshot AI"),
    FACTORY("factory", "Factory", "Factory", "Factory", "Factory"),
    GROK("grok", "Grok", "Grok", "xAI", "xAI"),
    ANTIGRAVITY("antigravity", "Antigravity", "Antigravity", "Google", "Google"),
    DEVIN("devin", "Devin", "Devin", "Devin", "Cognition"),
    WINDSURF("windsurf", "Windsurf", "Windsurf", "Windsurf", "Cognition"),
    AUGMENT("augment", "Augment", "Augment", "Augment", "Augment Code"),
    CLINE("cline", "Cline", "Cline", "Cline", "Cline"),
    OPENCODE_GO("opencode_go", "OpenCode", "OpenCode Go", "OpenCode", "OpenCode"),
    OPENCODE_FREE("opencode_free", "OpenCode", "OpenCode Free", "OpenCode", "OpenCode"),
    MINIMAX("minimax", "MiniMax", "MiniMax", "MiniMax", "MiniMax"),
    ZAI("zai", "Z.ai", "Z.ai", "Z.ai", "Z.ai"),
    KIRO("kiro", "Kiro", "Kiro", "AWS Builder ID", "AWS"),
    AMP("amp", "Amp", "Amp", "Amp", "Amp"),
    OPENROUTER("openrouter", "OpenRouter", "OpenRouter", "OpenRouter", "OpenRouter"),
    KILO("kilo", "Kilo Code", "Kilo Code", "Kilo", "Kilo"),
    CODEBUFF("codebuff", "Codebuff", "Codebuff", "Codebuff", "Codebuff"),
    SYNTHETIC("synthetic", "Synthetic", "Synthetic", "Synthetic", "Synthetic"),
    CHUTES("chutes", "Chutes", "Chutes", "Chutes", "Chutes"),
    V0("v0", "v0", "v0", "v0", "Vercel"),
    WARP("warp", "Warp", "Warp", "Warp", "Warp");

    public static final UsageProvider DEFAULT = CODEX;

    public final String id;
    public final String displayName;
    public final String backendName;
    public final String accountName;
    public final String vendorName;

    UsageProvider(String id, String displayName, String backendName, String accountName,
            String vendorName) {
        this.id = id;
        this.displayName = displayName;
        this.backendName = backendName;
        this.accountName = accountName;
        this.vendorName = vendorName;
    }

    public boolean hasMeters() {
        return this != OPENCODE_FREE;
    }

    public boolean hasFreeLimit() {
        return this == OPENCODE_GO;
    }

    public List<String> usualDashboardSections() {
        List<String> sections = new ArrayList<>();
        if (this == GROK_BUILD) {
            sections.add(DashboardSections.WEEKLY);
        } else if (this == CODEX || this == CLAUDE_CODE) {
            sections.add(DashboardSections.FIVE_HOUR);
            sections.add(DashboardSections.WEEKLY);
        }
        return sections;
    }

    public static UsageProvider fromId(String id) {
        if (id != null) {
            String normalized = id.trim().toLowerCase(Locale.ROOT);
            for (UsageProvider provider : values()) {
                if (provider.id.equals(normalized)) {
                    return provider;
                }
            }
        }
        return DEFAULT;
    }

    public static List<UsageProvider> enabledFromIds(Collection<String> ids,
            List<UsageProvider> fallback) {
        List<UsageProvider> enabled = new ArrayList<>();
        if (ids != null) {
            for (UsageProvider provider : values()) {
                for (String id : ids) {
                    if (id != null && provider.id.equals(id.trim().toLowerCase(Locale.ROOT))) {
                        enabled.add(provider);
                        break;
                    }
                }
            }
        }
        return enabled.isEmpty() ? new ArrayList<>(fallback) : enabled;
    }

    public static List<UsageProvider> migrationDefault(Collection<UsageProvider> signedIn) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider provider : values()) {
            if (provider == DEFAULT || (signedIn != null && signedIn.contains(provider))) {
                result.add(provider);
            }
        }
        return result;
    }

    public static List<UsageProvider> orderFromIds(Collection<String> ids) {
        List<UsageProvider> order = new ArrayList<>();
        if (ids != null) {
            for (String id : ids) {
                if (id == null) continue;
                String normalized = id.trim().toLowerCase(Locale.ROOT);
                for (UsageProvider provider : values()) {
                    if (provider.id.equals(normalized) && !order.contains(provider)) {
                        order.add(provider);
                    }
                }
            }
        }
        for (UsageProvider provider : values()) {
            if (!order.contains(provider)) order.add(provider);
        }
        return order;
    }

    public static List<UsageProvider> inOrder(List<UsageProvider> enabled,
            List<UsageProvider> order) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider provider : order) {
            if (enabled.contains(provider)) result.add(provider);
        }
        return result;
    }

    public static List<UsageProvider> withEnabled(List<UsageProvider> enabled,
            UsageProvider provider, boolean on) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider candidate : values()) {
            boolean wasOn = enabled != null && enabled.contains(candidate);
            if (candidate == provider ? on : wasOn) {
                result.add(candidate);
            }
        }
        return result.isEmpty() ? new ArrayList<>(enabled) : result;
    }

    public static UsageProvider visibleSelection(UsageProvider selected,
            List<UsageProvider> enabled) {
        if (enabled == null || enabled.isEmpty() || enabled.contains(selected)) {
            return selected;
        }
        UsageProvider member = ProviderFamily.memberIn(enabled, selected);
        return member != null ? member : enabled.get(0);
    }

    public String signInAccount() {
        return backendName.startsWith(accountName) ? "your " + accountName + " account"
                : "the " + accountName + " account you use in " + backendName;
    }

    public String signInLabel() {
        return "Sign in with " + accountName;
    }
}
