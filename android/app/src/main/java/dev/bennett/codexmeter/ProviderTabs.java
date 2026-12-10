package dev.bennett.codexmeter;

public final class ProviderTabs {
    public static final int SLOT_COUNT = 25;
    public static final int MAX_TABS_WITHOUT_MORE = 4;
    public static final int TABS_BEFORE_MORE = 3;

    private ProviderTabs() {
    }

    public static boolean showsBar(int enabled) {
        return enabled > 1;
    }

    public static boolean showsMore(int enabled) {
        return enabled > MAX_TABS_WITHOUT_MORE;
    }

    public static int ownTabs(int enabled) {
        if (!showsBar(enabled)) return 0;
        return showsMore(enabled) ? TABS_BEFORE_MORE : enabled;
    }

    public static int inMore(int enabled) {
        return showsMore(enabled) ? enabled - TABS_BEFORE_MORE : 0;
    }
}
