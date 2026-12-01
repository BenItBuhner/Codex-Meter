package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Stable keys and ordering rules for the movable dashboard sections: the built-in 5-hour,
 * weekly, and monthly windows, the workspace monthly credit limit, every automatically detected
 * additional limit (for example GPT-5.3-Codex-Spark), the usage-credit balance, and the local
 * usage-history charts. The saved
 * order is a comma-separated key list; unknown saved keys are dropped and newly detected
 * sections slot into their default position, so accounts gaining or losing model-specific
 * limits never lose their arrangement. A separate comma-separated hidden-key list tracks the
 * sections a user switched off from the edit screen.
 */
public final class DashboardSections {
    public static final String FIVE_HOUR = "five_hour";
    public static final String WEEKLY = "weekly";
    public static final String MONTHLY = "monthly";
    public static final String SPEND_CONTROL = "spend_control";
    public static final String USAGE_CREDITS = "usage_credits";
    public static final String USAGE_HISTORY = "usage_history";
    public static final String RESET_CREDITS = "reset_credits";
    private static final String LIMIT_PREFIX = "limit:";

    private DashboardSections() {
    }

    /** Stable key for an additional limit, preferring the API id over display names. */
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

    /**
     * Default order: 5-hour, weekly, monthly, monthly credit limit, detected additional limits,
     * usage credits, history, reset credits.
     */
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

    /**
     * Sections a provider other than Codex can show, in default order: its 5-hour, weekly, and
     * monthly windows, its additional limits, then usage history. Without data yet,
     * {@code emptyDefaults} stands in for the windows so the editor still lists that provider's
     * usual cards.
     */
    public static List<String> providerSections(UsageSnapshot snapshot,
            List<String> emptyDefaults) {
        List<String> order = new ArrayList<>();
        if (snapshot == null) {
            if (emptyDefaults != null) order.addAll(emptyDefaults);
        } else {
            if (snapshot.fiveHour != null
                    || snapshot.pausedShortWindows.contains(FIVE_HOUR)) {
                order.add(FIVE_HOUR);
            }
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

    /**
     * The short window to draw for {@code section} while the provider has paused it until the
     * weekly limit resets ({@link UsageSnapshot#pausedShortWindows}), or null when it isn't
     * paused. It reads as used up and comes back with the weekly window of the same section.
     */
    public static UsageWindow pausedShortWindow(UsageSnapshot snapshot, String section) {
        if (snapshot == null || section == null
                || !snapshot.pausedShortWindows.contains(section)) {
            return null;
        }
        UsageWindow weekly = null;
        if (FIVE_HOUR.equals(section)) {
            weekly = snapshot.weekly;
        } else {
            for (UsageLimit limit : snapshot.additionalLimits) {
                if (limit == null || !section.equals(limitKey(limit))) continue;
                weekly = isWeekly(limit.primary) ? limit.primary
                        : isWeekly(limit.secondary) ? limit.secondary : null;
            }
        }
        if (weekly == null) return null;
        return new UsageWindow(100, 5L * 3600L, weekly.resetAfterSeconds,
                weekly.resetAtEpochSeconds);
    }

    private static boolean isWeekly(UsageWindow window) {
        return window != null && window.windowSeconds >= 432_000L
                && window.windowSeconds <= 777_600L;
    }

    /** Whether a section key is present in the saved hidden-key CSV. */
    public static boolean isHidden(String hiddenCsv, String key) {
        return key != null && parseCsv(hiddenCsv).contains(key);
    }

    /** Adds or removes a key from the hidden-key CSV, deduplicating existing entries. */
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

    /**
     * Applies a saved order to the currently available section keys. Saved keys that are no
     * longer available are ignored; available keys missing from the saved order are inserted
     * right after the nearest preceding available key that survived, so new sections appear in
     * their natural position instead of being dumped at the end.
     */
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
