package dev.bennett.codexmeter;

import android.animation.ValueAnimator;
import android.content.Context;
import android.provider.Settings;

public final class ReducedMotion {
    private ReducedMotion() {
    }

    public static boolean isRequested(Context context) {
        if (!ValueAnimator.areAnimatorsEnabled()) return true;
        return Settings.Global.getFloat(context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
    }
}
