package dev.bennett.codexmeter;

public final class LockWidgetOptions {
    public final String metricMode;
    public final boolean showCountdown;
    public final boolean showResetAction;
    public final boolean showResetCredits;
    public final String visibleMeters;
    public String accounts = "";

    public LockWidgetOptions withAccounts(String choices) {
        LockWidgetOptions copy = new LockWidgetOptions(this.metricMode, this.showResetCredits,
                this.showResetAction, this.showCountdown, this.visibleMeters);
        copy.accounts = choices == null ? "" : choices;
        return copy;
    }

    public LockWidgetOptions(String metricMode, boolean showResetCredits, boolean showResetAction, boolean showCountdown) {
        this(metricMode, showResetCredits, showResetAction, showCountdown, "");
    }

    public LockWidgetOptions(String metricMode, boolean showResetCredits, boolean showResetAction, boolean showCountdown, String visibleMeters) {
        if (!"five_hour".equals(metricMode) && !"weekly".equals(metricMode)) {
            metricMode = "both";
        }
        this.metricMode = metricMode;
        this.showResetCredits = showResetCredits;
        this.showResetAction = showResetAction;
        this.showCountdown = showCountdown;
        this.visibleMeters = visibleMeters == null ? "" : visibleMeters.trim();
    }

    public static LockWidgetOptions defaults() {
        return new LockWidgetOptions("both", false, false, true,
                WidgetMeters.serialize(WidgetMeters.defaultVisible()));
    }

    public LockWidgetOptions withVisibleMeters(String metersCsv) {
        return new LockWidgetOptions(this.metricMode, this.showResetCredits, this.showResetAction,
                this.showCountdown, metersCsv).withAccounts(this.accounts);
    }

    public String effectiveVisibleMeters() {
        return WidgetMeters.effectiveVisibleCsv(this.visibleMeters, this.metricMode);
    }

    public boolean showsFiveHour() {
        return WidgetMeters.contains(
                WidgetMeters.parse(effectiveVisibleMeters()), WidgetMeters.FIVE_HOUR);
    }

    public boolean showsWeekly() {
        return WidgetMeters.contains(
                WidgetMeters.parse(effectiveVisibleMeters()), WidgetMeters.WEEKLY);
    }

    public boolean singleMetric() {
        return WidgetMeters.resolvedSingleUsageMetric(effectiveVisibleMeters(),
                WidgetMeters.availableKeys(null), metricMode);
    }
}
