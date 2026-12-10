package dev.bennett.codexmeter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.widget.RemoteViews;

final class WidgetMaterial {
    private WidgetMaterial() {
    }

    static boolean applies(Context context) {
        return AppPreferences.isMaterialExpressiveDesign(context);
    }

    @androidx.annotation.ChecksSdkIntAtLeast(api = 31)
    private static boolean dynamic(Context context) {
        return Build.VERSION.SDK_INT >= 31 && AppPreferences.isMaterialYouEnabled(context);
    }

    static int surface(Context context, boolean dark) {
        if (dynamic(context)) {
            return context.getColor(dark ? android.R.color.system_neutral1_900 : android.R.color.system_neutral1_50);
        }
        return dark ? Color.rgb(29, 32, 36) : Color.rgb(236, 238, 244);
    }

    static int primary(Context context, boolean dark) {
        if (dynamic(context)) {
            return context.getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
        }
        return dark ? Color.rgb(158, 202, 255) : Color.rgb(0, 97, 164);
    }

    static int track(Context context, boolean dark) {
        if (dynamic(context)) {
            return context.getColor(dark ? android.R.color.system_accent2_700 : android.R.color.system_accent2_100);
        }
        return dark ? Color.rgb(59, 72, 88) : Color.rgb(215, 227, 247);
    }

    static boolean applyBackground(Context context, RemoteViews views, boolean dark, int opacity) {
        if (Build.VERSION.SDK_INT < 31 || opacity <= 0) {
            return false;
        }
        int color = surface(context, dark);
        int alpha = Math.round(Math.max(0, Math.min(100, opacity)) * 2.55f);
        views.setInt(android.R.id.background, "setBackgroundResource", R.drawable.widget_bg_m3);
        views.setColorStateList(android.R.id.background, "setBackgroundTintList",
                ColorStateList.valueOf(Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))));
        return true;
    }
}
