package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

public final class HistorySections {
    public static final String GUIDE = "guide";
    public static final String WINDOW_LIST = "window_list";
    public static final String INSIGHT_PACE = "insight_pace";
    public static final String INSIGHT_EXHAUSTION = "insight_exhaustion";
    public static final String INSIGHT_AVERAGE = "insight_average";
    public static final String INSIGHT_PEAK = "insight_peak";
    public static final String VALUE_ESTIMATES = "value_estimates";

    private static final List<String> ALL = Arrays.asList(GUIDE, WINDOW_LIST, INSIGHT_PACE,
            INSIGHT_EXHAUSTION, INSIGHT_AVERAGE, INSIGHT_PEAK, VALUE_ESTIMATES);

    private HistorySections() {
    }

    public static List<String> all() {
        return ALL;
    }

    public static boolean defaultVisible(String key) {
        return !GUIDE.equals(key);
    }

    public static String label(String key) {
        switch (key == null ? "" : key) {
            case GUIDE:
                return "How to read the charts";
            case WINDOW_LIST:
                return "Previous window list";
            case INSIGHT_PACE:
                return "Pace vs. typical";
            case INSIGHT_EXHAUSTION:
                return "Projected exhaustion";
            case INSIGHT_AVERAGE:
                return "Average completed window";
            case INSIGHT_PEAK:
                return "Peak burn rate";
            case VALUE_ESTIMATES:
                return "Value estimates ($)";
            default:
                return key == null ? "" : key;
        }
    }

    public static boolean isVisible(String overridesCsv, String key) {
        return defaultVisible(key) != parseCsv(overridesCsv).contains(key);
    }

    public static String setVisible(String overridesCsv, String key, boolean visible) {
        if (key == null || key.trim().isEmpty()) {
            return serialize(parseCsv(overridesCsv));
        }
        List<String> keys = new ArrayList<>(new LinkedHashSet<>(parseCsv(overridesCsv)));
        String trimmed = key.trim();
        if (visible == defaultVisible(trimmed)) {
            keys.remove(trimmed);
        } else if (!keys.contains(trimmed)) {
            keys.add(trimmed);
        }
        return serialize(keys);
    }

    private static String serialize(List<String> keys) {
        StringBuilder csv = new StringBuilder();
        for (String key : keys) {
            if (key == null || key.trim().isEmpty()) {
                continue;
            }
            if (csv.length() > 0) {
                csv.append(',');
            }
            csv.append(key.trim());
        }
        return csv.toString();
    }

    private static List<String> parseCsv(String csv) {
        List<String> keys = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) {
            return keys;
        }
        for (String part : csv.split(",")) {
            String key = part.trim();
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        return keys;
    }
}
