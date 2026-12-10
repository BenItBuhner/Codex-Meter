package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class PriorityView {
    private PriorityView() {}

    static boolean worthWatching(int leftPercent, boolean runningOutEarly) {
        return leftPercent > 0 && runningOutEarly;
    }

    static long resetOrder(long resetAtMillis) {
        return resetAtMillis > 0L ? resetAtMillis : Long.MAX_VALUE;
    }

    public enum Kind { DOWNTIME, PERFORMANCE_WARNING }

    public static final class ProviderFacts {
        public final String providerName;
        public final ProviderStatus status;
        public final List<ModelSpeed.Slowdown> slowdowns;

        public ProviderFacts(String providerName, ProviderStatus status, List<ModelSpeed.Slowdown> slowdowns) {
            this.providerName = providerName == null ? "" : providerName;
            this.status = status;
            this.slowdowns = slowdowns == null ? Collections.<ModelSpeed.Slowdown>emptyList() : slowdowns;
        }
    }

    public static final class Item {
        public final Kind kind;
        public final String provider;
        public final String title;
        public final String detail;
        final double rank;

        Item(Kind kind, String provider, String title, String detail, double rank) {
            this.kind = kind;
            this.provider = provider;
            this.title = title;
            this.detail = detail == null ? "" : detail;
            this.rank = rank;
        }
    }

    public static List<Item> build(List<ProviderFacts> providers) {
        List<Item> downtime = new ArrayList<>();
        List<Item> performance = new ArrayList<>();
        for (ProviderFacts p : providers) {
            ProviderStatus s = p.status;
            if (s != null && s.state.isProblem()) {
                boolean degraded = s.state == ProviderStatus.State.DEGRADED;
                (degraded ? performance : downtime).add(new Item(
                        degraded ? Kind.PERFORMANCE_WARNING : Kind.DOWNTIME, p.providerName,
                        s.headline(p.providerName), s.detail(), -s.state.severity));
            }
            for (ModelSpeed.Slowdown slow : p.slowdowns) {
                performance.add(new Item(Kind.PERFORMANCE_WARNING, p.providerName, slow.title, slow.detail,
                        -slow.factor));
            }
        }
        sortByRank(downtime);
        sortByRank(performance);
        List<Item> out = new ArrayList<>(downtime);
        out.addAll(performance);
        return out;
    }

    private static void sortByRank(List<Item> items) {
        Collections.sort(items, (a, b) -> Double.compare(a.rank, b.rank));
    }
}
