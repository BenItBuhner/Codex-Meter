package dev.bennett.codexmeter;

import android.content.Context;
import android.text.format.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class WidgetBarTiming {
    private WidgetBarTiming() {
    }

    static String detail(Context context, String mode, long at, long now, int width) {
        if (!WidgetOptions.showsBarTiming(mode) || at <= now) return "";
        if (WidgetOptions.RESET_BAR_COUNTDOWN.equals(mode) && at - now < TimeUnit.DAYS.toMillis(1)) {
            long minutes = Math.max(1, TimeUnit.MILLISECONDS.toMinutes(at - now));
            if (minutes < 60) return minutes + "m";
            long hours = minutes / 60;
            long remaining = minutes % 60;
            return remaining == 0 || width < 200 ? hours + "h" : hours + "h " + remaining + "m";
        }
        String skeleton = WidgetOptions.RESET_BAR_COUNTDOWN.equals(mode) ? "EEE Md" : "MMMd";
        Locale locale = Locale.getDefault();
        String date = new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
                .format(new Date(at));
        return width < 230 ? date : date + " " + DateFormat.getTimeFormat(context).format(new Date(at));
    }
}
