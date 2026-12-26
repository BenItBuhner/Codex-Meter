package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PriorityMetersSelfTest {
    public static void main(String[] args) {
        idsSplitOnTheFirstColon();
        keysListOnlyWhatTheProviderReports();
        windowsFollowTheKey();
        storageKeepsOrderAndDropsJunk();
        pinningAddsLastAndUnpinningRemoves();
        reorderLeavesMetersThatAreNotShownInPlace();
        choicesListPinnedFirst();
        System.out.println("Priority meters: ids, available meters, pinning and order verified.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static UsageWindow window(int used, long seconds) {
        return new UsageWindow(used, seconds, 600L, 0L);
    }

    private static UsageSnapshot snapshot() {
        List<UsageLimit> limits = new ArrayList<>();
        limits.add(new UsageLimit("Opus", "Opus", "", true, false, window(40, 604_800L), null));
        limits.add(new UsageLimit("spark", "Spark", "", true, false, window(10, 18_000L), window(20, 604_800L)));
        return new UsageSnapshot("pro", true, false, window(30, 18_000L), window(55, 604_800L), null, limits,
                null, 0, 1_000L);
    }

    private static void idsSplitOnTheFirstColon() {
        String id = PriorityMeters.id("claude_code", "limit:opus");
        check(id.equals("claude_code:limit:opus"), id);
        check(PriorityMeters.providerId(id).equals("claude_code"), "provider id");
        check(PriorityMeters.meterKey(id).equals("limit:opus"), "meter key keeps its own colon");
        check(PriorityMeters.isValid("codex:five_hour") && PriorityMeters.isValid("cursor:monthly"), "plain keys");
        check(!PriorityMeters.isValid("codex") && !PriorityMeters.isValid(":weekly")
                && !PriorityMeters.isValid("codex:usage_history") && !PriorityMeters.isValid("codex:limit:")
                && !PriorityMeters.isValid(null), "cards that are not meters are not ids");
    }

    private static void keysListOnlyWhatTheProviderReports() {
        check(PriorityMeters.keys(null).isEmpty(), "no snapshot, no meters");
        check(PriorityMeters.keys(snapshot()).equals(Arrays.asList("five_hour", "weekly", "limit:opus",
                "limit:spark")), "reported meters in page order: " + PriorityMeters.keys(snapshot()));
        UsageSnapshot weeklyOnly = new UsageSnapshot("", true, false, null, window(5, 604_800L), 1_000L);
        check(PriorityMeters.keys(weeklyOnly).equals(Collections.singletonList("weekly")),
                "a provider without a 5-hour limit does not offer one");
    }

    private static void windowsFollowTheKey() {
        UsageSnapshot s = snapshot();
        check(PriorityMeters.windows(s, "weekly").get(0).usedPercent == 55, "weekly window");
        check(PriorityMeters.windows(s, "monthly").isEmpty(), "no monthly window reported");
        check(PriorityMeters.windows(s, "limit:spark").size() == 2, "a model limit shows both of its windows");
        check(PriorityMeters.windows(s, "limit:opus").size() == 1, "one window");
        check(PriorityMeters.windows(s, "limit:gone").isEmpty(), "a limit that is no longer reported");
        check(PriorityMeters.windows(null, "weekly").isEmpty(), "no snapshot");
    }

    private static void storageKeepsOrderAndDropsJunk() {
        List<String> ids = PriorityMeters.parse("claude_code:weekly, codex:five_hour,claude_code:weekly,junk,,codex:x");
        check(ids.equals(Arrays.asList("claude_code:weekly", "codex:five_hour")), ids.toString());
        check(PriorityMeters.serialize(ids).equals("claude_code:weekly,codex:five_hour"), "round trip");
        check(PriorityMeters.parse(null).isEmpty() && PriorityMeters.parse("").isEmpty(), "nothing pinned by default");
    }

    private static void pinningAddsLastAndUnpinningRemoves() {
        List<String> ids = PriorityMeters.setPinned(Collections.<String>emptyList(), "codex:weekly", true);
        ids = PriorityMeters.setPinned(ids, "claude_code:weekly", true);
        ids = PriorityMeters.setPinned(ids, "codex:weekly", true);
        check(ids.equals(Arrays.asList("codex:weekly", "claude_code:weekly")), "pinned once, in order: " + ids);
        ids = PriorityMeters.setPinned(ids, "codex:weekly", false);
        check(ids.equals(Collections.singletonList("claude_code:weekly")), "unpinned: " + ids);
        check(PriorityMeters.setPinned(ids, "nonsense", true).equals(ids), "an invalid id is not stored");
    }

    private static void reorderLeavesMetersThatAreNotShownInPlace() {
        List<String> saved = Arrays.asList("codex:weekly", "kimi:weekly", "claude_code:weekly", "codex:five_hour");
        List<String> moved = PriorityMeters.reorder(saved,
                Arrays.asList("codex:five_hour", "zai:weekly", "claude_code:weekly", "codex:weekly"));
        check(moved.equals(Arrays.asList("codex:five_hour", "kimi:weekly", "claude_code:weekly", "codex:weekly")),
                "signed-out provider keeps its slot, unpinned rows are ignored: " + moved);
        check(PriorityMeters.reorder(saved, null).equals(saved), "nothing shown changes nothing");
    }

    private static void choicesListPinnedFirst() {
        List<String> available = Arrays.asList("codex:five_hour", "codex:weekly", "claude_code:weekly");
        List<String> choices = PriorityMeters.choices(Arrays.asList("claude_code:weekly", "kimi:weekly"), available);
        check(choices.equals(Arrays.asList("claude_code:weekly", "codex:five_hour", "codex:weekly")),
                "pinned first, signed-out provider not offered: " + choices);
    }
}
