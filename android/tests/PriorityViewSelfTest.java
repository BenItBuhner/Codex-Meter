package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Priority view: alert order and which limits are watched. */
public final class PriorityViewSelfTest {
    private static final long NOW = 1_794_000_000_000L;

    public static void main(String[] args) {
        outagesComeBeforePerformanceWarnings();
        unknownStatusIsNotAnIncident();
        usedUpLimitsAreNotWatched();
        System.out.println("Priority view: alert order and watched limits verified.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static ProviderStatus status(ProviderStatus.State state, String component) {
        return new ProviderStatus("x", state, Collections.singletonList(
                new ProviderStatus.Issue(component, state, "Elevated errors", "", NOW)), "https://status.example", NOW);
    }

    private static void outagesComeBeforePerformanceWarnings() {
        List<PriorityView.ProviderFacts> facts = new ArrayList<>();
        facts.add(new PriorityView.ProviderFacts("Codex", null, null));
        facts.add(new PriorityView.ProviderFacts("Claude Code", status(ProviderStatus.State.DEGRADED, "Claude Code"),
                null));
        facts.add(new PriorityView.ProviderFacts("Grok", status(ProviderStatus.State.PARTIAL_OUTAGE, "Grok Bot"), null));
        List<PriorityView.Item> items = PriorityView.build(facts);
        check(items.size() == 2, "one alert per provider with a problem: " + items.size());
        check(items.get(0).kind == PriorityView.Kind.DOWNTIME, "outage first");
        check(items.get(0).title.startsWith("Grok Bot"), "names the component, not all of Grok: " + items.get(0).title);
        check(items.get(1).kind == PriorityView.Kind.PERFORMANCE_WARNING, "performance second");
    }

    private static void unknownStatusIsNotAnIncident() {
        List<PriorityView.Item> items = PriorityView.build(Collections.singletonList(
                new PriorityView.ProviderFacts("Grok Build", ProviderStatus.unknown("cursor", "", NOW), null)));
        check(items.isEmpty(), "unknown adds nothing");
    }

    private static void usedUpLimitsAreNotWatched() {
        check(PriorityView.worthWatching(12, true), "running out early with some left is watched");
        check(!PriorityView.worthWatching(0, true), "a used-up limit is not watched");
        check(!PriorityView.worthWatching(0, false), "a used-up limit is not watched");
        check(!PriorityView.worthWatching(80, false), "a limit on pace is not watched");
    }
}
