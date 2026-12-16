package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.List;

/** The meters a user pinned to the Priority page, stored as ordered {@code <providerId>:<meterKey>} ids. */
public final class PriorityMeters {
    public static final String SECTION = "meters";
    public static final String TITLE = "Meters";
    public static final String ADD = "Add meter";

    private PriorityMeters() {
    }

    public static String id(String providerId, String meterKey) {
        return providerId + ":" + meterKey;
    }

    public static String providerId(String id) {
        int colon = id == null ? -1 : id.indexOf(':');
        return colon > 0 ? id.substring(0, colon) : "";
    }

    public static String meterKey(String id) {
        int colon = id == null ? -1 : id.indexOf(':');
        return colon > 0 ? id.substring(colon + 1) : "";
    }

    public static boolean isMeterKey(String key) {
        return DashboardSections.FIVE_HOUR.equals(key) || DashboardSections.WEEKLY.equals(key)
                || DashboardSections.MONTHLY.equals(key)
                || (DashboardSections.isLimitKey(key) && key.length() > "limit:".length());
    }

    public static boolean isValid(String id) {
        return !providerId(id).isEmpty() && isMeterKey(meterKey(id));
    }

    /** The meter keys a provider reports right now, in the order its own page lists them. */
    public static List<String> keys(UsageSnapshot snapshot) {
        List<String> keys = new ArrayList<>();
        if (snapshot == null) {
            return keys;
        }
        for (String key : DashboardSections.providerSections(snapshot, null)) {
            if (isMeterKey(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    /** The windows behind one meter key: one for a plain limit, up to two for a model-specific limit. */
    public static List<UsageWindow> windows(UsageSnapshot snapshot, String key) {
        List<UsageWindow> windows = new ArrayList<>();
        if (snapshot == null || key == null) {
            return windows;
        }
        if (DashboardSections.FIVE_HOUR.equals(key)) {
            add(windows, snapshot.fiveHour);
        } else if (DashboardSections.WEEKLY.equals(key)) {
            add(windows, snapshot.weekly);
        } else if (DashboardSections.MONTHLY.equals(key)) {
            add(windows, snapshot.monthly);
        } else {
            UsageLimit limit = limit(snapshot, key);
            if (limit != null) {
                add(windows, limit.primary);
                add(windows, limit.secondary);
            }
        }
        return windows;
    }

    public static UsageLimit limit(UsageSnapshot snapshot, String key) {
        if (snapshot != null && DashboardSections.isLimitKey(key)) {
            for (UsageLimit limit : snapshot.additionalLimits) {
                if (limit != null && DashboardSections.limitKey(limit).equals(key)) {
                    return limit;
                }
            }
        }
        return null;
    }

    private static void add(List<UsageWindow> windows, UsageWindow window) {
        if (window != null) {
            windows.add(window);
        }
    }

    public static List<String> parse(String csv) {
        List<String> ids = new ArrayList<>();
        if (csv == null) {
            return ids;
        }
        for (String part : csv.split(",")) {
            String id = part.trim();
            if (isValid(id) && !ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    public static String serialize(List<String> ids) {
        return DashboardSections.serialize(parse(ids == null ? "" : String.join(",", ids)));
    }

    public static List<String> setPinned(List<String> saved, String id, boolean pinned) {
        List<String> ids = parse(saved == null ? "" : String.join(",", saved));
        if (!isValid(id)) {
            return ids;
        }
        if (!pinned) {
            ids.remove(id);
        } else if (!ids.contains(id)) {
            ids.add(id);
        }
        return ids;
    }

    /**
     * Applies a new order for the pinned meters that are on screen, leaving the rest (signed-out
     * providers, meters not reported right now) in the places they had.
     */
    public static List<String> reorder(List<String> saved, List<String> shownOrder) {
        List<String> ids = parse(saved == null ? "" : String.join(",", saved));
        List<String> shown = new ArrayList<>();
        if (shownOrder != null) {
            for (String id : shownOrder) {
                if (ids.contains(id) && !shown.contains(id)) {
                    shown.add(id);
                }
            }
        }
        int next = 0;
        for (int i = 0; i < ids.size(); i++) {
            if (shown.contains(ids.get(i))) {
                ids.set(i, shown.get(next++));
            }
        }
        return ids;
    }

    /** What the picker lists: pinned meters first in their saved order, then the rest that can be added. */
    public static List<String> choices(List<String> saved, List<String> available) {
        List<String> out = new ArrayList<>();
        if (available == null) {
            return out;
        }
        if (saved != null) {
            for (String id : saved) {
                if (available.contains(id) && !out.contains(id)) {
                    out.add(id);
                }
            }
        }
        for (String id : available) {
            if (!out.contains(id)) {
                out.add(id);
            }
        }
        return out;
    }
}
