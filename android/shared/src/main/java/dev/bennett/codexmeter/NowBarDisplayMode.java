package dev.bennett.codexmeter;

public final class NowBarDisplayMode {
    public static final String AUTO = "auto";
    public static final String ANDROID_LIVE_UPDATE = "android_live_update";
    public static final String SAMSUNG_COMPATIBILITY = "samsung_compatibility";
    public static final String BOTH = "both";

    private NowBarDisplayMode() {
    }

    public static String normalize(String mode) {
        if (ANDROID_LIVE_UPDATE.equals(mode) || SAMSUNG_COMPATIBILITY.equals(mode)
                || BOTH.equals(mode)) {
            return mode;
        }
        return AUTO;
    }

    public static String resolve(String selectedMode, boolean samsungDevice, int sdkInt,
            boolean canPostPromotedNotifications) {
        String normalized = normalize(selectedMode);
        if (!AUTO.equals(normalized)) return normalized;
        if (samsungDevice && (sdkInt < 36 || !canPostPromotedNotifications)) {
            return SAMSUNG_COMPATIBILITY;
        }
        return ANDROID_LIVE_UPDATE;
    }

    public static boolean notificationContractChanged(String postedMode,
            boolean postedPromotionAllowed, String resolvedMode,
            boolean promotionAllowedNow) {
        return postedMode == null
                || !normalize(postedMode).equals(normalize(resolvedMode))
                || postedPromotionAllowed != promotionAllowedNow;
    }

    public static boolean usesSamsungPayload(String resolvedMode) {
        String normalized = normalize(resolvedMode);
        return SAMSUNG_COMPATIBILITY.equals(normalized) || BOTH.equals(normalized);
    }

    public static boolean usesAndroidLiveUpdate(String resolvedMode) {
        String normalized = normalize(resolvedMode);
        return !SAMSUNG_COMPATIBILITY.equals(normalized);
    }
}
