package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class WidgetProviders {
    public static final int MAX_HOME = 3;
    public static final int MAX_LOCK_WIDE = 2;

    private WidgetProviders() {
    }

    public static List<UsageProvider> parse(String csv) {
        List<UsageProvider> providers = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) {
            return providers;
        }
        for (String part : csv.split(",")) {
            String id = part.trim().toLowerCase(Locale.ROOT);
            for (UsageProvider provider : UsageProvider.values()) {
                if (provider.id.equals(id) && !providers.contains(provider)) {
                    providers.add(provider);
                }
            }
        }
        return providers;
    }

    public static String serialize(Collection<UsageProvider> providers) {
        StringBuilder csv = new StringBuilder();
        if (providers != null) {
            for (UsageProvider provider : providers) {
                if (provider == null) continue;
                if (csv.length() > 0) csv.append(',');
                csv.append(provider.id);
            }
        }
        return csv.toString();
    }

    public static List<UsageProvider> toggled(List<UsageProvider> current,
            UsageProvider provider, boolean on, List<UsageProvider> order, int max) {
        List<UsageProvider> base = current == null ? new ArrayList<>() : current;
        if (on && !base.contains(provider) && base.size() >= Math.max(1, max)) {
            return new ArrayList<>(base);
        }
        List<UsageProvider> result = new ArrayList<>();
        List<UsageProvider> sequence = order == null || order.isEmpty()
                ? UsageProvider.orderFromIds(null) : order;
        for (UsageProvider candidate : sequence) {
            boolean selected = candidate == provider ? on : base.contains(candidate);
            if (selected && !result.contains(candidate)) {
                result.add(candidate);
            }
        }
        return result.isEmpty() ? new ArrayList<>(base) : result;
    }

    public static UsageProvider fallback(List<UsageProvider> order,
            Collection<UsageProvider> signedIn) {
        if (signedIn == null || signedIn.isEmpty() || signedIn.contains(UsageProvider.CODEX)) {
            return UsageProvider.CODEX;
        }
        if (order != null) {
            for (UsageProvider provider : order) {
                if (signedIn.contains(provider)) return provider;
            }
        }
        return UsageProvider.CODEX;
    }

    public static List<UsageProvider> lockDefault(List<UsageProvider> tabs,
            Collection<UsageProvider> signedIn, int max) {
        List<UsageProvider> order = tabs == null || tabs.isEmpty()
                ? UsageProvider.orderFromIds(null) : tabs;
        List<UsageProvider> result = new ArrayList<>();
        if (signedIn != null) {
            for (UsageProvider provider : order) {
                if (result.size() >= Math.max(1, max)) break;
                if (signedIn.contains(provider)) result.add(provider);
            }
        }
        if (result.isEmpty()) {
            result.add(order.get(0));
        }
        return result;
    }

    public static List<String> metersFor(List<String> visible, boolean hasFiveHour,
            boolean hasLongWindow, int max) {
        List<String> usage = new ArrayList<>();
        if (visible != null) {
            for (String key : visible) {
                if ((WidgetMeters.FIVE_HOUR.equals(key) || WidgetMeters.WEEKLY.equals(key))
                        && !usage.contains(key)) {
                    usage.add(key);
                }
            }
        }
        if (usage.isEmpty()) {
            usage.add(WidgetMeters.FIVE_HOUR);
            usage.add(WidgetMeters.WEEKLY);
        }
        List<String> reported = new ArrayList<>();
        for (String key : usage) {
            boolean has = WidgetMeters.FIVE_HOUR.equals(key) ? hasFiveHour : hasLongWindow;
            if (has) reported.add(key);
        }
        if (reported.isEmpty()) {
            if (hasLongWindow) {
                reported.add(WidgetMeters.WEEKLY);
            } else if (hasFiveHour) {
                reported.add(WidgetMeters.FIVE_HOUR);
            } else {
                reported.add(usage.get(0));
            }
        }
        return WidgetMeters.cap(reported, Math.max(1, max));
    }

    public static List<String> homeMetersFor(List<String> visible, boolean hasFiveHour,
            boolean hasLongWindow, boolean hasResets, int max) {
        List<String> shown = new ArrayList<>();
        if (visible != null) {
            for (String key : visible) {
                boolean fits;
                if (WidgetMeters.FIVE_HOUR.equals(key)) {
                    fits = hasFiveHour;
                } else if (WidgetMeters.WEEKLY.equals(key)) {
                    fits = hasLongWindow;
                } else if (WidgetMeters.NEXT_RESET.equals(key)) {
                    fits = hasFiveHour || hasLongWindow;
                } else if (WidgetMeters.RESET_CREDITS.equals(key)) {
                    fits = hasResets;
                } else {
                    fits = false;
                }
                if (fits && !shown.contains(key)) shown.add(key);
            }
        }
        if (shown.isEmpty()) {
            return metersFor(visible, hasFiveHour, hasLongWindow, max);
        }
        return WidgetMeters.cap(shown, Math.max(1, max));
    }

    public static List<UsageProvider> choices(List<UsageProvider> order,
            Collection<UsageProvider> signedIn, Collection<UsageProvider> current) {
        List<UsageProvider> sequence = order == null || order.isEmpty()
                ? UsageProvider.orderFromIds(null) : order;
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider provider : sequence) {
            boolean shown = (signedIn != null && signedIn.contains(provider) && provider.hasMeters())
                    || (current != null && current.contains(provider));
            if (shown && !result.contains(provider)) result.add(provider);
        }
        if (result.isEmpty()) {
            result.add(sequence.get(0));
        }
        return result;
    }

    public static int metersPerProvider(int providers, int slots) {
        return providers > 0 && slots >= providers * 2 ? 2 : 1;
    }

    public static String shortTag(UsageProvider provider) {
        switch (provider) {
            case CLAUDE_CODE:
                return "CLAUDE";
            case GROK_BUILD:
                return "CURSOR";
            case CODEX:
                return "CODEX";
            default:
                String name = provider.displayName == null ? provider.name()
                        : provider.displayName.trim().split("[\\s/]+")[0];
                name = name.toUpperCase(Locale.ROOT);
                return name.length() > 6 ? name.substring(0, 6) : name;
        }
    }

    public static String summary(List<UsageProvider> providers) {
        if (providers == null || providers.isEmpty()) {
            return UsageProvider.DEFAULT.displayName;
        }
        if (providers.size() == 1) {
            return providers.get(0).displayName;
        }
        if (providers.size() == 2) {
            return providers.get(0).displayName + " + " + providers.get(1).displayName;
        }
        return providers.get(0).displayName + " + " + (providers.size() - 1) + " more";
    }
}
