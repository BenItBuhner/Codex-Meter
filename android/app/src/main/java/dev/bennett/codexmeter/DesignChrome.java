package dev.bennett.codexmeter;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import com.google.android.material.appbar.AppBarLayout;

final class DesignChrome {
    private static final int INSTALLED_TAG = R.id.design_chrome_installed;
    private static final int CLASSIC_MCC = 999;

    private DesignChrome() {
    }

    static Context wrap(Context base) {
        if (!isClassic(base)) return base;
        Configuration config = new Configuration();
        config.mcc = CLASSIC_MCC;
        return base.createConfigurationContext(config);
    }

    private static boolean isClassic(Context context) {
        return AppPreferences.DESIGN_CLASSIC.equals(AppPreferences.getDesign(context));
    }

    static void install(Activity activity) {
        if (!isClassic(activity)) {
            return;
        }
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null || content.getTag(INSTALLED_TAG) != null) {
            return;
        }
        content.setTag(INSTALLED_TAG, Boolean.TRUE);
        Runnable classic = () -> keepCollapsedAppBarsPinned(content);
        classic.run();
        content.getViewTreeObserver().addOnGlobalLayoutListener(classic::run);
    }

    private static void keepCollapsedAppBarsPinned(ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof AppBarLayout) {
                pin((AppBarLayout) child);
            }
            if (child instanceof ViewGroup) {
                keepCollapsedAppBarsPinned((ViewGroup) child);
            }
        }
    }

    private static void pin(AppBarLayout appBar) {
        boolean changed = false;
        if (appBar.useFloatingToolbar()) {
            appBar.setUseFloatingToolbar(false);
            changed = true;
        }
        if (appBar.seslCanChangeToHideState()) {
            appBar.seslSetAllowStateToHide(false);
            changed = true;
        }
        if (changed) {
            appBar.requestLayout();
        }
    }
}
