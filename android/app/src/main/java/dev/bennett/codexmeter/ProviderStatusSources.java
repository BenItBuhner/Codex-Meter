package dev.bennett.codexmeter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ProviderStatusSources {

    public enum Format { STATUSPAGE_JSON, RSS, T3_CONNECT_JSON }

    public static final class Source {
        public final String id;
        public final String displayName;
        public final String feedUrl;
        public final String pageUrl;
        public final Format format;
        public final List<String> components;
        public final String expectedPageName;

        Source(String id, String displayName, String feedUrl, String pageUrl, Format format,
                String expectedPageName, String... components) {
            this.id = id;
            this.displayName = displayName;
            this.feedUrl = feedUrl;
            this.pageUrl = pageUrl;
            this.format = format;
            this.expectedPageName = expectedPageName;
            this.components = Collections.unmodifiableList(Arrays.asList(components));
        }
    }

    private static final Source CODEX = new Source(
            UsageProvider.CODEX.id, UsageProvider.CODEX.displayName,
            "https://status.openai.com/api/v2/summary.json", "https://status.openai.com",
            Format.STATUSPAGE_JSON, "OpenAI", "Codex");
    private static final Source CLAUDE_CODE = new Source(
            UsageProvider.CLAUDE_CODE.id, UsageProvider.CLAUDE_CODE.displayName,
            "https://status.claude.com/api/v2/summary.json", "https://status.claude.com",
            Format.STATUSPAGE_JSON, "Claude", "Claude Code");
    private static final Source GROK_BUILD = new Source(
            UsageProvider.GROK_BUILD.id, UsageProvider.GROK_BUILD.displayName,
            "https://status.x.ai/api/compat/summary.json", "https://status.cursor.com",
            Format.STATUSPAGE_JSON, "Cursor|Grok Build", "IDE", "CLI", "Cloud Agents", "Third-party models");
    private static final Source GROK = new Source(
            UsageProvider.GROK.id, UsageProvider.GROK.displayName,
            "https://status.x.ai/feed.xml", "https://status.x.ai", Format.RSS, "",
            "Grok Bot", "grok.com", "Grok (Build)", "Global (api.x.ai)", "US (us.api.x.ai)");

    static final Source T3_CONNECT = new Source("t3_connect", "T3 Connect",
            "https://status.t3.codes/status.json", "https://status.t3.codes/",
            Format.T3_CONNECT_JSON, "");

    private ProviderStatusSources() {}

    public static Source forProvider(UsageProvider provider) {
        if (provider == null) {
            return null;
        }
        switch (provider) {
            case CODEX:
                return CODEX;
            case CLAUDE_CODE:
                return CLAUDE_CODE;
            case GROK_BUILD:
                return GROK_BUILD;
            case GROK:
                return GROK;
            default:
                return null;
        }
    }

    public static ProviderStatus parse(UsageProvider provider, String body, long now) {
        return parseSource(forProvider(provider), body, now);
    }

    static ProviderStatus parseSource(Source source, String body, long now) {
        if (source == null) {
            return null;
        }
        if (source.format == Format.T3_CONNECT_JSON) {
            return ProviderStatus.parseT3Connect(source.id, body, source.pageUrl, now);
        }
        if (source.format == Format.RSS) {
            return ProviderStatus.parseRss(source.id, body, source.components, source.pageUrl, now);
        }
        if (!source.expectedPageName.isEmpty() && !pageNameMatches(body, source.expectedPageName)) {
            return ProviderStatus.unknown(source.id, source.pageUrl, now);
        }
        return ProviderStatus.parseSummary(source.id, body, source.components, source.pageUrl, now);
    }

    static boolean pageNameMatches(String body, String expected) {
        try {
            org.json.JSONObject page = new org.json.JSONObject(body).optJSONObject("page");
            if (page == null) {
                return false;
            }
            String name = page.optString("name", "").trim();
            for (String accepted : expected.split("\\|")) {
                if (accepted.equalsIgnoreCase(name)) {
                    return true;
                }
            }
            return false;
        } catch (org.json.JSONException | NullPointerException e) {
            return false;
        }
    }
}
