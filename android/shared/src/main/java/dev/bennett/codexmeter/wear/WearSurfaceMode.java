package dev.bennett.codexmeter.wear;

import dev.bennett.codexmeter.NowBarDisplayMode;

public enum WearSurfaceMode {
    ONGOING_ACTIVITY,
    LIVE_UPDATE;

    public static WearSurfaceMode resolve(String selectedPhoneMode, int wearSdkInt,
            boolean liveUpdatesAvailable) {
        String normalized = NowBarDisplayMode.normalize(selectedPhoneMode);
        if (NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(normalized)) {
            return ONGOING_ACTIVITY;
        }
        if (NowBarDisplayMode.ANDROID_LIVE_UPDATE.equals(normalized)) {
            return wearSdkInt >= 36 && liveUpdatesAvailable ? LIVE_UPDATE : ONGOING_ACTIVITY;
        }
        return wearSdkInt >= 36 && liveUpdatesAvailable ? LIVE_UPDATE : ONGOING_ACTIVITY;
    }
}
