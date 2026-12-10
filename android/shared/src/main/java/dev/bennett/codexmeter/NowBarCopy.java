package dev.bennett.codexmeter;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

public final class NowBarCopy {
    private NowBarCopy() {
    }

    public static String focusCriticalText(String prefix, UsageWindow window,
            long observedAtMillis, long nowMillis) {
        if (prefix == null) {
            prefix = "";
        }
        if (window == null) {
            return prefix + "—";
        }
        int remaining = window.remainingPercent();
        if (remaining > 0) {
            return prefix + remaining + "%";
        }
        String duration = resetDurationText(window, observedAtMillis, nowMillis);
        return duration == null ? prefix + "0%" : prefix + duration;
    }

    public static String secondaryLine(String resetText, String estimate, String otherText) {
        String first = resetText == null || resetText.isEmpty()
                ? (otherText == null ? "" : otherText) : resetText;
        if (estimate == null || estimate.isEmpty()) return first;
        return first.isEmpty() ? estimate : first + " · " + estimate;
    }

    public static String limitText(String label, UsageWindow window, long observedAtMillis,
            long nowMillis) {
        if (window == null) {
            return label + ": unavailable";
        }
        int remaining = window.remainingPercent();
        if (remaining > 0) {
            return label + ": " + remaining + "% left";
        }
        String duration = resetDurationText(window, observedAtMillis, nowMillis);
        return duration == null
                ? label + ": 0% left"
                : label + ": resets in " + duration;
    }

    public static String wearLimitText(String label, UsageWindow window, long observedAtMillis,
            long nowMillis) {
        if (window == null) {
            return label + " --";
        }
        int remaining = window.remainingPercent();
        if (remaining > 0) {
            return label + " " + remaining + "%";
        }
        String duration = resetDurationText(window, observedAtMillis, nowMillis);
        return duration == null
                ? label + " 0%"
                : label + " resets " + duration;
    }

    public static String headline(String label, UsageWindow window) {
        if (window == null) {
            return label + " · unavailable";
        }
        int remaining = window.remainingPercent();
        return remaining > 0 ? label + " · " + remaining + "% left" : label + " · used up";
    }

    public static String resetClockText(UsageWindow window, long observedAtMillis,
            long nowMillis, boolean is24Hour, TimeZone zone, Locale locale) {
        if (window == null) return null;
        long resetAt = window.effectiveResetAtMillis(observedAtMillis);
        if (resetAt <= nowMillis) return null;
        TimeZone tz = zone == null ? TimeZone.getDefault() : zone;
        Locale loc = locale == null ? Locale.getDefault() : locale;
        Calendar reset = Calendar.getInstance(tz, loc);
        reset.setTimeInMillis(resetAt);
        Calendar today = Calendar.getInstance(tz, loc);
        today.setTimeInMillis(nowMillis);
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        Calendar resetDay = (Calendar) reset.clone();
        resetDay.set(Calendar.HOUR_OF_DAY, 0);
        resetDay.set(Calendar.MINUTE, 0);
        resetDay.set(Calendar.SECOND, 0);
        resetDay.set(Calendar.MILLISECOND, 0);
        long days = Math.round((resetDay.getTimeInMillis() - today.getTimeInMillis())
                / (double) TimeUnit.DAYS.toMillis(1));
        String clock = is24Hour ? "HH:mm" : "h:mm a";
        String pattern;
        if (days <= 0L) {
            pattern = clock;
        } else if (days == 1L) {
            pattern = "'tomorrow' " + clock;
        } else if (days < 7L) {
            pattern = "EEE " + clock;
        } else {
            pattern = "MMM d";
        }
        SimpleDateFormat format = new SimpleDateFormat(pattern, loc);
        format.setTimeZone(tz);
        return "Resets " + format.format(new Date(resetAt));
    }

    public static String resetDurationText(UsageWindow window, long observedAtMillis,
            long nowMillis) {
        if (window == null) return null;
        long resetAt = window.effectiveResetAtMillis(observedAtMillis);
        if (resetAt <= nowMillis) return null;
        return compactDuration(resetAt - nowMillis);
    }

    public static String compactDuration(long durationMillis) {
        long minutes = Math.max(1L, TimeUnit.MILLISECONDS.toMinutes(Math.max(0L, durationMillis)));
        long days = minutes / TimeUnit.DAYS.toMinutes(1);
        long hours = (minutes % TimeUnit.DAYS.toMinutes(1)) / TimeUnit.HOURS.toMinutes(1);
        long remainingMinutes = minutes % TimeUnit.HOURS.toMinutes(1);
        if (days > 0L) {
            return hours > 0L ? days + "d " + hours + "h" : days + "d";
        }
        if (hours > 0L) {
            return remainingMinutes > 0L ? hours + "h " + remainingMinutes + "m" : hours + "h";
        }
        return minutes + "m";
    }
}
