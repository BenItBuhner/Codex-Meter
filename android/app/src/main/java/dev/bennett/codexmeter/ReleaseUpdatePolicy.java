package dev.bennett.codexmeter;

public final class ReleaseUpdatePolicy {
    public static final String FIRST_IN_APP_UPDATE_VERSION = "2.3.0";

    private ReleaseUpdatePolicy() {
    }

    public static boolean isIrreversible(String version) {
        ReleaseVersion candidate = ReleaseVersion.parse(version);
        ReleaseVersion threshold = ReleaseVersion.parse(FIRST_IN_APP_UPDATE_VERSION);
        return candidate != null && threshold != null && candidate.compareTo(threshold) < 0;
    }

    public static String irreversibleSummary() {
        return "Irreversible · Manual GitHub update required";
    }

    public static String irreversibleDetail() {
        return "Builds before Codex Meter " + FIRST_IN_APP_UPDATE_VERSION
                + " lack working in-app updates against the canonical repository. Install or "
                + "recover from this release only via its GitHub release page; the app cannot "
                + "upgrade you back afterward.";
    }
}
