package dev.bennett.codexmeter;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.View;
import dev.bennett.codexmeter.glass.CodexGlass;

final class AppHaptics {
    static final String OFF = CodexGlass.HAPTICS_OFF;
    static final String LIGHT = CodexGlass.HAPTICS_LIGHT;
    static final String STRONG = CodexGlass.HAPTICS_STRONG;

    private AppHaptics() {
    }

    static String normalize(String level) {
        return OFF.equals(level) || STRONG.equals(level) ? level : LIGHT;
    }

    static void tick(View view) {
        play(view, HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.CONTEXT_CLICK);
    }

    static void confirm(View view) {
        play(view, HapticFeedbackConstants.CONTEXT_CLICK,
                android.os.Build.VERSION.SDK_INT >= 30
                        ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS);
    }

    private static void play(View view, int light, int strong) {
        if (view == null) return;
        String level = AppPreferences.getHaptics(view.getContext());
        if (OFF.equals(level)) return;
        view.performHapticFeedback(STRONG.equals(level) ? strong : light);
    }

    static void apply(Context context) {
        CodexGlass.setHaptics(AppPreferences.getHaptics(context));
    }
}
