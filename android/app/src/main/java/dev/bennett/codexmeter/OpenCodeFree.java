package dev.bennett.codexmeter;

public final class OpenCodeFree {
    static final long DAY_MILLIS = 86_400_000L;

    public static final String CARD_TITLE = "Daily free limit";

    public static final String EXPLANATION = "OpenCode counts free-model requests from your "
            + "network each day and resets them at midnight UTC. It doesn't share how many "
            + "are left.";

    public static final String EDIT_SUMMARY = "When OpenCode's free models reset each day";

    public static final String HOW_IT_WORKS = "No sign-in needed. OpenCode's free models have "
            + "a daily limit for each network, and Codex Meter shows when it resets. OpenCode "
            + "doesn't share how much of it is used, so there's no percentage.";

    public static final String PRIVACY = "Codex Meter works out the reset time on this device. "
            + "Nothing is sent to OpenCode or anyone else.";

    private OpenCodeFree() {
    }

    public static long nextResetMillis(long nowMillis) {
        return (Math.floorDiv(nowMillis, DAY_MILLIS) + 1L) * DAY_MILLIS;
    }

    public static UsageSnapshot snapshot(long nowMillis) {
        return new UsageSnapshot("Free", true, false, null, null, nowMillis);
    }
}
