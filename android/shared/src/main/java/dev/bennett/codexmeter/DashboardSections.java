package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

public final class DashboardSections {
    public static final String FIVE_HOUR = "five_hour";
    public static final String WEEKLY = "weekly";
    public static final String MONTHLY = "monthly";
    public static final String SPEND_CONTROL = "spend_control";
    public static final String USAGE_CREDITS = "usage_credits";
    public static final String USAGE_HISTORY = "usage_history";
    public static final String RESET_CREDITS = "reset_credits";
    public static final String FREE_LIMIT = "free_limit";
    private static final String LIMIT_PREFIX = "limit:";

    private DashboardSections() {
    }

    public static String limitKey(UsageLimit limit) {
        String identity = limit.id;
        if (identity.isEmpty()) {
            identity = limit.name;
        }
        if (identity.isEmpty()) {
            identity = limit.meteredFeature;
        }
        if (identity.isEmpty()) {
            identity = "additional";
        }
        return LIMIT_PREFIX + identity.toLowerCase(Locale.ROOT).replace(',', '_');
    }

    public static boolean isLimitKey(String key) {
        return key != null && key.startsWith(LIMIT_PREFIX);
    }

    public static List<String> defaultOrder(List<UsageLimit> additionalLimits) {
        List<String> order = new ArrayList<>();
        order.add(FIVE_HOUR);
        order.add(WEEKLY);
        order.add(MONTHLY);
        order.add(SPEND_CONTROL);
        if (additionalLimits != null) {
            for (UsageLimit limit : additionalLimits) {
                if (limit != null && !order.contains(limitKey(limit))) {
                    order.add(limitKey(limit));
                }
            }
        }
        order.add(USAGE_CREDITS);
        order.add(USAGE_HISTORY);
        order.add(RESET_CREDITS);
        return order;
    }

    public static List<String> providerSections(UsageSnapshot snapshot,
            List<String> emptyDefaults) {
        List<String> order = new ArrayList<>();
        if (snapshot == null) {
            if (emptyDefaults != null) order.addAll(emptyDefaults);
        } else {
            if (snapshot.fiveHour != null) order.add(FIVE_HOUR);
            if (snapshot.weekly != null) order.add(WEEKLY);
            if (snapshot.monthly != null) order.add(MONTHLY);
            for (UsageLimit limit : snapshot.additionalLimits) {
                if (limit != null && !order.contains(limitKey(limit))) {
                    order.add(limitKey(limit));
                }
            }
        }
        if (!order.contains(USAGE_HISTORY)) order.add(USAGE_HISTORY);
        return order;
    }

    public static boolean isHidden(String hiddenCsv, String key) {
        return key != null && parseCsv(hiddenCsv).contains(key);
    }

    public static String setHidden(String hiddenCsv, String key, boolean hidden) {
        if (key == null || key.trim().isEmpty()) {
            return serialize(parseCsv(hiddenCsv));
        }
        List<String> keys = new ArrayList<>(new LinkedHashSet<>(parseCsv(hiddenCsv)));
        String trimmed = key.trim();
        if (hidden) {
            if (!keys.contains(trimmed)) {
                keys.add(trimmed);
            }
        } else {
            keys.remove(trimmed);
        }
        return serialize(keys);
    }

    public static List<String> resolveOrder(String savedCsv, List<String> available) {
        List<String> availableKeys = new ArrayList<>(new LinkedHashSet<>(available));
        List<String> result = new ArrayList<>();
        for (String key : parseCsv(savedCsv)) {
            if (availableKeys.contains(key) && !result.contains(key)) {
                result.add(key);
            }
        }
        for (int i = 0; i < availableKeys.size(); i++) {
            String key = availableKeys.get(i);
            if (result.contains(key)) {
                continue;
            }
            int insertAt = 0;
            for (int previous = 0; previous < i; previous++) {
                int position = result.indexOf(availableKeys.get(previous));
                if (position >= 0) {
                    insertAt = Math.max(insertAt, position + 1);
                }
            }
            result.add(insertAt, key);
        }
        return result;
    }

    public static String serialize(List<String> order) {
        StringBuilder csv = new StringBuilder();
        for (String key : order) {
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
