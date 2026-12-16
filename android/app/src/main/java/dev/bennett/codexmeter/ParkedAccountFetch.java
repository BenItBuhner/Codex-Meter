package dev.bennett.codexmeter;

import android.content.Context;

final class ParkedAccountFetch {
    private ParkedAccountFetch() {
    }

    static ProviderAccountSlots.Fetched fetch(Context context, UsageProvider provider,
            AuthTokens tokens, UsageSnapshot previous) throws Exception {
        switch (provider) {
            case CODEX:
                return UsageApi.fetchFor(context, tokens);
            case CLAUDE_CODE:
                return ClaudeUsageApi.fetchFor(context, tokens, previous);
            case GROK_BUILD:
                return GrokBuildUsageApi.fetchFor(context, tokens, previous);
            default:
                return ProviderUsageApi.fetchFor(context, provider, tokens, previous);
        }
    }
}
