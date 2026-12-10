package dev.bennett.codexmeter;

import java.util.List;
import java.util.function.Predicate;

final class MonitorProviderPicker {
    private MonitorProviderPicker() {
    }

    static UsageProvider pick(UsageProvider selected, List<UsageProvider> order,
            Predicate<UsageProvider> canMonitor) {
        if (selected != null && canMonitor.test(selected)) return selected;
        if (order != null) {
            for (UsageProvider provider : order) {
                if (provider != null && canMonitor.test(provider)) return provider;
            }
        }
        return selected != null ? selected : UsageProvider.CODEX;
    }

    static boolean hasWindows(UsageSnapshot snapshot) {
        return snapshot != null && (snapshot.fiveHour != null || snapshot.longWindow() != null);
    }

    static long until(UsageSnapshot snapshot, long now) {
        return hasWindows(snapshot) ? snapshot.nextResetMillis(now) : 0L;
    }
}
