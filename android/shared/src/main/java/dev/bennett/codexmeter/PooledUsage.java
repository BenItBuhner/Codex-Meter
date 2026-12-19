package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class PooledUsage {
    public static final long STALE_AFTER_MILLIS = TimeUnit.HOURS.toMillis(3);
    public static final String NOT_UPDATED = "Not updated";
    public static final String SIGN_IN_AGAIN = "Needs sign-in again";

    private PooledUsage() {
    }

    public static final class Member {
        public final String id;
        public final String label;
        public final String kind;
        public final UsageSnapshot snapshot;
        public final boolean needsSignIn;

        public Member(String id, String label, String kind, UsageSnapshot snapshot,
                boolean needsSignIn) {
            this.id = id == null ? "" : id;
            this.label = label == null ? "" : label;
            this.kind = kind == null ? "" : kind;
            this.snapshot = snapshot;
            this.needsSignIn = needsSignIn;
        }

        public String title() {
            return kind.isEmpty() ? label : label + " · " + kind;
        }

        public boolean fresh(long now, long staleAfterMillis) {
            return snapshot != null && snapshot.fetchedAtMillis > 0L
                    && now - snapshot.fetchedAtMillis <= staleAfterMillis;
        }
    }

    public static final class Line {
        public final Member member;
        public final boolean updated;
        public final int remainingPercent;
        public final long resetAtMillis;
        public final boolean limitReached;

        Line(Member member, boolean updated, int remainingPercent, long resetAtMillis,
                boolean limitReached) {
            this.member = member;
            this.updated = updated;
            this.remainingPercent = remainingPercent;
            this.resetAtMillis = resetAtMillis;
            this.limitReached = limitReached;
        }
    }

    public static final class Meter {
        public final String sectionKey;
        public final String title;
        public final long windowSeconds;
        public final int remainingPercent;
        public final long resetAtMillis;
        public final boolean limitReached;
        public final int reporting;
        public final List<Line> lines;

        Meter(String sectionKey, String title, long windowSeconds, int remainingPercent,
                long resetAtMillis, boolean limitReached, int reporting, List<Line> lines) {
            this.sectionKey = sectionKey;
            this.title = title;
            this.windowSeconds = windowSeconds;
            this.remainingPercent = remainingPercent;
            this.resetAtMillis = resetAtMillis;
            this.limitReached = limitReached;
            this.reporting = reporting;
            this.lines = Collections.unmodifiableList(lines);
        }

        public UsageWindow window() {
            return new UsageWindow(100 - remainingPercent, windowSeconds, 0L,
                    resetAtMillis / 1000L);
        }
    }

    public static final class Pool {
        public final List<Member> members;
        public final List<Meter> meters;
        public final long fetchedAtMillis;

        Pool(List<Member> members, List<Meter> meters, long fetchedAtMillis) {
            this.members = Collections.unmodifiableList(members);
            this.meters = Collections.unmodifiableList(meters);
            this.fetchedAtMillis = fetchedAtMillis;
        }

        public Meter meter(String sectionKey) {
            for (Meter meter : meters) {
                if (meter.sectionKey.equals(sectionKey)) return meter;
            }
            return null;
        }

        public UsageSnapshot snapshot() {
            Meter fiveHour = meter(DashboardSections.FIVE_HOUR);
            Meter weekly = meter(DashboardSections.WEEKLY);
            Meter monthly = meter(DashboardSections.MONTHLY);
            if (fiveHour == null && weekly == null && monthly == null) return null;
            boolean reached = false;
            for (Meter meter : new Meter[] {fiveHour, weekly, monthly}) {
                reached |= meter != null && meter.limitReached;
            }
            return new UsageSnapshot("", true, reached,
                    fiveHour == null ? null : fiveHour.window(),
                    weekly == null ? null : weekly.window(),
                    monthly == null ? null : monthly.window(),
                    Collections.emptyList(), null, -1, fetchedAtMillis);
        }
    }

    private static final class Group {
        final String sectionKey;
        final String title;
        final long windowSeconds;
        final Map<Member, UsageWindow> windows = new LinkedHashMap<>();

        Group(String sectionKey, String title, long windowSeconds) {
            this.sectionKey = sectionKey;
            this.title = title;
            this.windowSeconds = windowSeconds;
        }
    }

    public static Pool pool(List<Member> members, long now) {
        return pool(members, now, STALE_AFTER_MILLIS);
    }

    public static Pool pool(List<Member> members, long now, long staleAfterMillis) {
        List<Member> all = new ArrayList<>();
        if (members != null) {
            for (Member member : members) {
                if (member != null) all.add(member);
            }
        }
        Map<String, Group> groups = new LinkedHashMap<>();
        long newest = 0L;
        for (int pass = 0; pass < 4; pass++) {
            for (Member member : all) {
                if (!member.fresh(now, staleAfterMillis)) continue;
                UsageSnapshot snapshot = member.snapshot;
                newest = Math.max(newest, snapshot.fetchedAtMillis);
                if (pass == 0 && snapshot.fiveHour != null) {
                    add(groups, DashboardSections.FIVE_HOUR, cadenceLabel(snapshot.fiveHour),
                            true, member, snapshot.fiveHour);
                } else if (pass == 1 && snapshot.weekly != null) {
                    add(groups, DashboardSections.WEEKLY, "Weekly", false, member,
                            snapshot.weekly);
                } else if (pass == 2 && snapshot.monthly != null) {
                    add(groups, DashboardSections.MONTHLY, "Monthly", false, member,
                            snapshot.monthly);
                } else if (pass == 3) {
                    for (UsageLimit limit : snapshot.additionalLimits) {
                        if (limit == null) continue;
                        String key = DashboardSections.limitKey(limit);
                        if (limit.primary != null) {
                            add(groups, key, limit.displayName() + " · "
                                    + cadenceLabel(limit.primary), true, member, limit.primary);
                        }
                        if (limit.secondary != null) {
                            add(groups, key, limit.displayName() + " · "
                                    + cadenceLabel(limit.secondary), true, member,
                                    limit.secondary);
                        }
                    }
                }
            }
        }
        List<Meter> meters = new ArrayList<>();
        for (Group group : groups.values()) {
            meters.add(meter(group, all, now, staleAfterMillis));
        }
        return new Pool(all, meters, newest);
    }

    private static void add(Map<String, Group> groups, String sectionKey, String title,
            boolean byCadence, Member member, UsageWindow window) {
        String id = byCadence ? sectionKey + "@" + window.windowSeconds : sectionKey;
        Group group = groups.get(id);
        if (group == null) {
            group = new Group(sectionKey, title, window.windowSeconds);
            groups.put(id, group);
        }
        if (group.windows.containsKey(member)) return;
        group.windows.put(member, window);
    }

    private static Meter meter(Group group, List<Member> all, long now,
            long staleAfterMillis) {
        List<Line> lines = new ArrayList<>();
        long total = 0L;
        int reporting = 0;
        long soonest = 0L;
        boolean everyReached = true;
        for (Member member : all) {
            UsageWindow window = group.windows.get(member);
            if (window == null) {
                if (!member.fresh(now, staleAfterMillis)) {
                    lines.add(new Line(member, false, -1, 0L, false));
                }
                continue;
            }
            long resetAt = window.effectiveResetAtMillis(member.snapshot.fetchedAtMillis);
            int remaining = window.remainingPercent();
            if (window.showsResetCountdown() && resetAt > 0L && resetAt <= now) {
                remaining = 100;
                resetAt = 0L;
            }
            boolean reached = remaining <= 0;
            total += remaining;
            reporting++;
            everyReached &= reached;
            if (resetAt > now && (soonest == 0L || resetAt < soonest)) soonest = resetAt;
            lines.add(new Line(member, true, remaining, resetAt, reached));
        }
        int average = reporting == 0 ? 0 : (int) Math.round(total / (double) reporting);
        return new Meter(group.sectionKey, group.title, group.windowSeconds, average, soonest,
                reporting > 0 && everyReached, reporting, lines);
    }

    public static List<Line> idle(List<Member> members) {
        List<Line> lines = new ArrayList<>();
        for (Member member : members) {
            lines.add(new Line(member, false, -1, 0L, false));
        }
        return lines;
    }

    public static String cadenceLabel(UsageWindow window) {
        long seconds = window.windowSeconds;
        if (seconds >= 432_000L && seconds <= 777_600L) {
            return "Weekly";
        }
        if (seconds >= 2_419_200L && seconds <= 2_678_400L) {
            return "Monthly";
        }
        if (seconds >= 10_800L && seconds <= 28_800L) {
            long hours = Math.max(1L, Math.round(seconds / 3600.0d));
            return hours + "-hour";
        }
        if (seconds == 86_400L) {
            return "Daily";
        }
        if (seconds % 86_400L == 0L) {
            long days = seconds / 86_400L;
            return days + "-day";
        }
        if (seconds % 3_600L == 0L) {
            long hours = seconds / 3_600L;
            return hours + "-hour";
        }
        return "Usage";
    }
}
