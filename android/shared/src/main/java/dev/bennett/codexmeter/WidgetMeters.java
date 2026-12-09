package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

public final class WidgetMeters {
    public static final String FIVE_HOUR = "five_hour";
    public static final String WEEKLY = "weekly";
    public static final String NEXT_RESET = "next_reset";
    public static final String RESET_CREDITS = "reset_credits";

    public static final String VISUAL_RINGS = "rings";
    public static final String VISUAL_DIALS = "dials";
    public static final String VISUAL_FOUR_DIALS = "four_dials";
    public static final String VISUAL_BATTERY_LIST = "battery_list";

    public static final String PREF_AUTO = "auto";
    public static final String PREF_DIALS = "dials";
    public static final String PREF_BARS = "bars";

    private static final String LIMIT_PREFIX = "limit:";
    private static final String PRIMARY_SUFFIX = ":primary";
    private static final String SECONDARY_SUFFIX = ":secondary";

    private WidgetMeters() {
    }

    public static List<String> defaultVisible() {
        List<String> keys = new ArrayList<>();
        keys.add(FIVE_HOUR);
        keys.add(WEEKLY);
        keys.add(NEXT_RESET);
        keys.add(RESET_CREDITS);
        return keys;
    }

    public static List<String> fromMetricMode(String metricMode) {
        if ("five_hour".equals(metricMode)) {
            List<String> keys = new ArrayList<>();
            keys.add(FIVE_HOUR);
            return keys;
        }
        if ("weekly".equals(metricMode)) {
            List<String> keys = new ArrayList<>();
            keys.add(WEEKLY);
            return keys;
        }
        return defaultVisible();
    }

    public static String effectiveVisibleCsv(String savedCsv, String metricMode) {
        if (savedCsv != null && !savedCsv.trim().isEmpty()) {
            return serialize(parse(savedCsv));
        }
        return serialize(fromMetricMode(metricMode));
    }

    public static List<String> parse(String csv) {
        List<String> keys = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) {
            return keys;
        }
        for (String part : csv.split(",")) {
            String key = part.trim();
            if (!key.isEmpty() && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    public static String serialize(List<String> keys) {
        StringBuilder csv = new StringBuilder();
        if (keys == null) {
            return "";
        }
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

    public static boolean isLimitKey(String key) {
        return key != null && key.startsWith(LIMIT_PREFIX)
                && (key.endsWith(PRIMARY_SUFFIX) || key.endsWith(SECONDARY_SUFFIX));
    }

    public static String limitPrimaryKey(UsageLimit limit) {
        return LIMIT_PREFIX + limitIdentity(limit) + PRIMARY_SUFFIX;
    }

    public static String limitSecondaryKey(UsageLimit limit) {
        return LIMIT_PREFIX + limitIdentity(limit) + SECONDARY_SUFFIX;
    }

    public static String limitIdentity(UsageLimit limit) {
        if (limit == null) {
            return "additional";
        }
        String identity = limit.id;
        if (identity == null || identity.isEmpty()) {
            identity = limit.name;
        }
        if (identity == null || identity.isEmpty()) {
            identity = limit.meteredFeature;
        }
        if (identity == null || identity.isEmpty()) {
            identity = "additional";
        }
        return identity.toLowerCase(Locale.ROOT).replace(',', '_');
    }

    public static List<String> availableKeys(UsageSnapshot snapshot) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        keys.add(FIVE_HOUR);
        keys.add(WEEKLY);
        keys.add(NEXT_RESET);
        keys.add(RESET_CREDITS);
        return new ArrayList<>(keys);
    }

    public static List<String> offeredKeys(boolean anyFiveHour, boolean anyResets) {
        List<String> keys = new ArrayList<>();
        if (anyFiveHour) keys.add(FIVE_HOUR);
        keys.add(WEEKLY);
        keys.add(NEXT_RESET);
        if (anyResets) keys.add(RESET_CREDITS);
        return keys;
    }

    public static boolean mayHaveFiveHour(UsageSnapshot snapshot) {
        return snapshot == null || snapshot.fiveHour != null || snapshot.longWindow() == null;
    }

    public static String configLabel(String key, List<UsageSnapshot> snapshots) {
        if (WEEKLY.equals(key)) {
            boolean anyLong = false;
            boolean allMonthly = true;
            if (snapshots != null) {
                for (UsageSnapshot snapshot : snapshots) {
                    if (snapshot == null || snapshot.longWindow() == null) continue;
                    anyLong = true;
                    allMonthly &= snapshot.longWindowIsMonthly();
                }
            }
            return anyLong && allMonthly ? "Monthly" : "Weekly";
        }
        return configLabel(key, snapshots == null || snapshots.isEmpty() ? null : snapshots.get(0));
    }

    public static List<String> resolveVisible(String savedCsv, List<String> available) {
        List<String> availableKeys = available == null
                ? new ArrayList<>()
                : new ArrayList<>(new LinkedHashSet<>(available));
        List<String> result = new ArrayList<>();
        for (String key : parse(savedCsv)) {
            if (availableKeys.contains(key) && !result.contains(key)) {
                result.add(key);
            }
        }
        return result;
    }

    public static List<String> resolveVisibleOrDefault(String savedCsv, List<String> available,
            String metricMode) {
        return resolveVisibleForWidget(savedCsv, available, metricMode);
    }

    public static List<String> resolveVisibleForWidget(String savedCsv, List<String> available,
            String metricMode) {
        List<String> saved = parse(savedCsv);
        List<String> resolved = resolveVisible(savedCsv, available);
        boolean savedHadLimit = false;
        int savedUsage = 0;
        for (String key : saved) {
            if (isLimitKey(key)) {
                savedHadLimit = true;
                savedUsage++;
            } else if (FIVE_HOUR.equals(key) || WEEKLY.equals(key)) {
                savedUsage++;
            }
        }

        if (resolved.isEmpty()) {
            if (savedHadLimit) {
                return resolveVisible(serialize(defaultVisible()), available);
            }
            return resolveVisible(serialize(fromMetricMode(metricMode)), available);
        }

        if (savedHadLimit && savedUsage > 1 && usageMeterCount(resolved) <= 1) {
            List<String> repaired = new ArrayList<>(resolved);
            if (!contains(repaired, FIVE_HOUR) && contains(available, FIVE_HOUR)) {
                repaired.add(FIVE_HOUR);
            }
            if (!contains(repaired, WEEKLY) && contains(available, WEEKLY)) {
                repaired.add(WEEKLY);
            }
            return repaired;
        }
        return resolved;
    }

    public static boolean resolvedSingleUsageMetric(String savedCsv, List<String> available,
            String metricMode) {
        return singleUsageMetric(resolveVisibleForWidget(savedCsv, available, metricMode));
    }

    public static List<String> cap(List<String> visible, int capacity) {
        List<String> source = visible == null ? new ArrayList<>() : visible;
        int limit = Math.max(0, capacity);
        if (source.size() <= limit) {
            return new ArrayList<>(source);
        }
        return new ArrayList<>(source.subList(0, limit));
    }

    public static boolean contains(List<String> keys, String key) {
        return keys != null && key != null && keys.contains(key);
    }

    public static int usageMeterCount(List<String> keys) {
        if (keys == null) {
            return 0;
        }
        int count = 0;
        for (String key : keys) {
            if (FIVE_HOUR.equals(key) || WEEKLY.equals(key) || isLimitKey(key)) {
                count++;
            }
        }
        return count;
    }

    public static boolean singleUsageMetric(List<String> keys) {
        return usageMeterCount(keys) <= 1;
    }

    public static String layoutPreference(String layout) {
        if (PREF_DIALS.equals(layout)) {
            return PREF_DIALS;
        }
        if (PREF_BARS.equals(layout) || "detailed".equals(layout)) {
            return PREF_BARS;
        }
        return PREF_AUTO;
    }

    public static String resolveHomeVisualStyle(String layoutPreference, boolean singleUsageMetric,
            int rows, int columns, int heightDp, int widthDp) {
        String preference = layoutPreference(layoutPreference);
        if (PREF_BARS.equals(preference)) {
            return VISUAL_BATTERY_LIST;
        }
        String autoStyle = autoStyleForSize(singleUsageMetric, rows, columns, heightDp, widthDp);
        if (PREF_DIALS.equals(preference) && VISUAL_BATTERY_LIST.equals(autoStyle)) {
            return singleUsageMetric ? VISUAL_DIALS : VISUAL_FOUR_DIALS;
        }
        return autoStyle;
    }

    public static String autoStyleForSize(boolean singleUsageMetric, int rows, int columns,
            int heightDp, int widthDp) {
        if (singleUsageMetric) {
            if (rows >= 2 || heightDp >= 130) {
                return VISUAL_DIALS;
            }
            return VISUAL_RINGS;
        }
        if (rows > 0) {
            if (rows >= 2) {
                return VISUAL_BATTERY_LIST;
            }
            return columns >= 3 ? VISUAL_FOUR_DIALS : VISUAL_RINGS;
        }
        if (heightDp >= 130) {
            return VISUAL_BATTERY_LIST;
        }
        return widthDp >= 240 ? VISUAL_FOUR_DIALS : VISUAL_RINGS;
    }

    public static int slotCapacity(String visualStyle, int heightDp) {
        if (VISUAL_FOUR_DIALS.equals(visualStyle)) {
            return 4;
        }
        if (VISUAL_BATTERY_LIST.equals(visualStyle)) {
            return heightDp >= 130 ? 4 : 2;
        }
        if (VISUAL_RINGS.equals(visualStyle) || VISUAL_DIALS.equals(visualStyle)) {
            return 2;
        }
        return 2;
    }

    public static int lockSlotCapacity() {
        return 2;
    }

    public static UsageWindow meterWindow(String key, UsageSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        if (FIVE_HOUR.equals(key)) {
            return snapshot.fiveHour;
        }
        if (WEEKLY.equals(key)) {
            return snapshot.longWindow();
        }
        return null;
    }

    public static boolean weeklyMeterIsMonthly(UsageSnapshot snapshot) {
        return snapshot != null && snapshot.longWindowIsMonthly();
    }

    public static String shortLabel(String key, UsageSnapshot snapshot) {
        if (FIVE_HOUR.equals(key)) {
            return "5h";
        }
        if (WEEKLY.equals(key)) {
            return weeklyMeterIsMonthly(snapshot) ? "Mo" : "Wk";
        }
        if (NEXT_RESET.equals(key)) {
            return "Reset";
        }
        if (RESET_CREDITS.equals(key)) {
            return "Credits";
        }
        UsageLimit limit = findLimit(key, snapshot);
        if (limit != null) {
            String base = shortLimitName(limit.displayName());
            if (key.endsWith(PRIMARY_SUFFIX)) {
                return base + " 5h";
            }
            if (key.endsWith(SECONDARY_SUFFIX)) {
                return base + " W";
            }
        }
        return "Meter";
    }

    public static String configLabel(String key, UsageSnapshot snapshot) {
        if (FIVE_HOUR.equals(key)) {
            return "5 hours";
        }
        if (WEEKLY.equals(key)) {
            return weeklyMeterIsMonthly(snapshot) ? "Monthly" : "Weekly";
        }
        if (NEXT_RESET.equals(key)) {
            return "Next reset";
        }
        if (RESET_CREDITS.equals(key)) {
            return "Reset credits";
        }
        UsageLimit limit = findLimit(key, snapshot);
        if (limit != null) {
            String name = limit.displayName();
            if (key.endsWith(PRIMARY_SUFFIX)) {
                return name + " · 5 hours";
            }
            if (key.endsWith(SECONDARY_SUFFIX)) {
                return name + " · Weekly";
            }
            return name;
        }
        return key;
    }

    public static UsageLimit findLimit(String key, UsageSnapshot snapshot) {
        if (!isLimitKey(key) || snapshot == null || snapshot.additionalLimits == null) {
            return null;
        }
        String identity;
        if (key.endsWith(PRIMARY_SUFFIX)) {
            identity = key.substring(LIMIT_PREFIX.length(),
                    key.length() - PRIMARY_SUFFIX.length());
        } else if (key.endsWith(SECONDARY_SUFFIX)) {
            identity = key.substring(LIMIT_PREFIX.length(),
                    key.length() - SECONDARY_SUFFIX.length());
        } else {
            return null;
        }
        for (UsageLimit limit : snapshot.additionalLimits) {
            if (limit != null && identity.equals(limitIdentity(limit))) {
                return limit;
            }
        }
        return null;
    }

    public static boolean isLimitPrimary(String key) {
        return key != null && key.endsWith(PRIMARY_SUFFIX);
    }

    private static String shortLimitName(String displayName) {
        if (displayName == null || displayName.isEmpty()) {
            return "Limit";
        }
        String trimmed = displayName.trim();
        if (trimmed.length() <= 10) {
            return trimmed;
        }
        String[] parts = trimmed.split("[\\s\\-_/]+");
        if (parts.length > 0 && !parts[parts.length - 1].isEmpty()) {
            String last = parts[parts.length - 1];
            return last.length() > 10 ? last.substring(0, 10) : last;
        }
        return trimmed.substring(0, 10);
    }
}
