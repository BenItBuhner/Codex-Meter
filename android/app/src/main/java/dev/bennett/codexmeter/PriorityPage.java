package dev.bennett.codexmeter;

import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class PriorityPage {
    static final String TAB_ID = "priority";
    static final String TITLE = "Priority";

    static final class Limit {
        final UsageProvider provider;
        final String label;
        final UsageSnapshot snapshot;
        final UsageWindow window;
        final int left;
        final boolean fast;

        Limit(UsageProvider provider, String label, UsageSnapshot snapshot, UsageWindow window, int left,
                boolean fast) {
            this.provider = provider;
            this.label = label;
            this.snapshot = snapshot;
            this.window = window;
            this.left = left;
            this.fast = fast;
        }

        boolean watch() {
            return PriorityView.worthWatching(left, fast);
        }

        long resetAt() {
            long at = window.effectiveResetAtMillis(snapshot.fetchedAtMillis);
            return Math.max(0L, at);
        }

        String resetText(Context context, long now) {
            String text = NowBarCopy.resetClockText(window, snapshot.fetchedAtMillis, now,
                    android.text.format.DateFormat.is24HourFormat(context), null, null);
            return text != null ? text : "Reset time unknown";
        }

        String title() {
            return provider.displayName + " · " + label;
        }
    }

    static void dismiss(Context context, PriorityNote note) {
        if (note != null) {
            apply(context, PriorityNote.toDismiss(java.util.Collections.singletonList(note)));
        }
    }

    static void dismissAll(Context context, List<PriorityNote> notes) {
        apply(context, PriorityNote.toDismiss(notes));
    }

    private static void apply(Context context, PriorityNote.Dismissal d) {
        for (String key : d.eventKeys) {
            ProviderAlerts.dismiss(context, key);
        }
        if (!d.models.isEmpty()) {
            ModelDiscoveryStore.dismiss(context, d.models);
        }
    }

    final List<UsageProvider> providers = new ArrayList<>();
    final List<Limit> watch = new ArrayList<>();
    final List<Limit> usedUp = new ArrayList<>();
    final List<PriorityView.Item> alerts = new ArrayList<>();

    final List<PriorityNote> news = new ArrayList<>();
    final List<PriorityNote> ready = new ArrayList<>();
    final List<PriorityNote> comingUp = new ArrayList<>();
    final List<PriorityNote> models = new ArrayList<>();

    static final String NEWS = "Recent activity";
    static final String NEW_MODELS = "New models";
    static final String READY = "Saved resets you can use";
    static final String COMING_UP = "Coming up";

    boolean signedInAnywhere() {
        return !providers.isEmpty();
    }

    static final String ALL_CLEAR = "Nothing needs attention right now.";
    static final String ALL_FILTERED = "Everything here is hidden. Tap Edit to show sections again.";

    String emptyLine() {
        return filtered ? ALL_FILTERED : ALL_CLEAR;
    }
    static final String USED_UP = "Used up";

    static final String[][] SECTIONS = {
            {"alerts", "Outages and slowdowns"},
            {"news", NEWS},
            {"watch", "Limits to watch"},
            {"used_up", USED_UP},
            {"ready", READY},
            {"coming_up", COMING_UP},
            {"models", NEW_MODELS},
    };

    boolean filtered;
    final java.util.Map<String, Integer> sizes = new java.util.HashMap<>();

    static boolean isSection(String key) {
        for (String[] section : SECTIONS) {
            if (section[0].equals(key)) {
                return true;
            }
        }
        return false;
    }

    static String label(String key) {
        for (String[] section : SECTIONS) {
            if (section[0].equals(key)) {
                return section[1];
            }
        }
        return key;
    }

    boolean allClear() {
        return watch.isEmpty() && usedUp.isEmpty() && alerts.isEmpty() && news.isEmpty() && ready.isEmpty()
                && comingUp.isEmpty() && models.isEmpty();
    }

    static PriorityPage build(MainActivity a) {
        PriorityPage page = new PriorityPage();
        long now = System.currentTimeMillis();
        for (UsageProvider p : ProviderPreferences.getEnabled(a)) {
            if (SecureTokenStore.isSignedIn(a, p)) {
                page.providers.add(p);
            }
        }
        List<Limit> limits = new ArrayList<>();
        for (UsageProvider p : page.providers) {
            UsageSnapshot snapshot = snapshot(a, p);
            if (snapshot != null) {
                add(a, limits, p, p == UsageProvider.CODEX || snapshot.fiveHour == null ? "5-hour"
                        : MainActivity.cadenceLabel(snapshot.fiveHour), snapshot, snapshot.fiveHour, now);
                add(a, limits, p, "Weekly", snapshot, snapshot.weekly, now);
                add(a, limits, p, "Monthly", snapshot, snapshot.monthly, now);
            }
        }
        for (Limit l : limits) {
            if (l.watch()) {
                page.watch.add(l);
            } else if (l.left <= 0) {
                page.usedUp.add(l);
            }
        }
        Collections.sort(page.watch, (x, y) -> Integer.compare(x.left, y.left));
        Collections.sort(page.usedUp, (x, y) -> Long.compare(PriorityView.resetOrder(x.resetAt()),
                PriorityView.resetOrder(y.resetAt())));
        addNotes(a, page, limits, now);
        if (PriorityPrefs.isViewEnabled(a)) {
            addModels(page, ModelDiscoveryStore.cardItems(a));
        }
        page.alerts.addAll(a.priorityItems());
        page.filter(a);
        return page;
    }

    private void filter(Context context) {
        hide(context, "alerts", alerts);
        hide(context, "news", news);
        hide(context, "watch", watch);
        hide(context, "used_up", usedUp);
        hide(context, "ready", ready);
        hide(context, "coming_up", comingUp);
        hide(context, "models", models);
    }

    private void hide(Context context, String key, List<?> list) {
        sizes.put(key, list.size());
        if (!list.isEmpty() && !PriorityPrefs.isSectionShown(context, key)) {
            list.clear();
            filtered = true;
        }
    }

    private static void addNotes(MainActivity a, PriorityPage page, List<Limit> limits, long now) {
        for (ProviderEvents.Event e : ProviderAlerts.recent(a)) {
            UsageProvider p = UsageProvider.fromId(e.provider);
            if (p != null && p.id.equals(e.provider) && page.providers.contains(p) && !e.line.isEmpty()) {
                page.news.add(new PriorityNote(p, p.displayName + " · " + e.line, ProviderEvents.ago(e.at, now), e.key()));
            }
        }
        List<Object[]> soon = new ArrayList<>();
        java.util.Set<UsageProvider> renewing = new java.util.HashSet<>();
        for (Limit l : limits) {
            boolean monthly = "Monthly".equals(l.label) || "Monthly".equals(MainActivity.cadenceLabel(l.window));
            if (monthly && l.left > 0 && !renewing.contains(l.provider)
                    && ProviderEvents.renewsSoon(l.window, l.snapshot.fetchedAtMillis, now)) {
                renewing.add(l.provider);
                soon.add(new Object[] {l.resetAt(), new PriorityNote(l.provider, l.provider.displayName + " · Monthly limit",
                        "Renews in " + ProviderEvents.duration(l.resetAt() - now) + " · " + l.left + "% left")});
            }
        }
        for (UsageProvider p : page.providers) {
            ClaudeSavedResets saved = p == UsageProvider.CLAUDE_CODE
                    ? ProviderPreferences.loadSavedResets(a, p) : null;
            ResetCreditsSnapshot credits = ProviderPreferences.loadResetCredits(a, p, now);
            int available = credits == null ? 0 : credits.availableCount;
            if (available <= 0) {
                continue;
            }
            String what = saved != null ? saved.inventoryLabel(now)
                    : available + " reset credit" + (available == 1 ? "" : "s");
            String title = p.displayName + " · " + what;
            boolean usedUp = false;
            for (Limit l : page.usedUp) {
                usedUp |= l.provider == p;
            }
            if (usedUp && (saved == null || saved.usableGrant(now) != null)) {
                page.ready.add(new PriorityNote(p, title, "Ready to use"));
            }
            long expiry = credits.nextExpiryMillis(now);
            if (expiry > now && expiry - now <= ProviderEvents.EXPIRY_SOON_MS) {
                soon.add(new Object[] {expiry, new PriorityNote(p, title,
                        (available == 1 ? "Expires in " : "Next expires in ") + ProviderEvents.duration(expiry - now))});
            }
        }
        Collections.sort(soon, (x, y) -> Long.compare((Long) x[0], (Long) y[0]));
        for (Object[] entry : soon) {
            page.comingUp.add((PriorityNote) entry[1]);
        }
    }

    static void addModels(PriorityPage page, List<ModelDiscovery.Entry> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        page.models.addAll(PriorityNote.fromModels(items));
    }

    static UsageSnapshot snapshot(Context context, UsageProvider p) {
        return p == UsageProvider.CODEX ? AppPreferences.loadSnapshot(context)
                : ProviderPreferences.loadSnapshot(context, p);
    }

    private static void add(MainActivity a, List<Limit> out, UsageProvider p, String label, UsageSnapshot snapshot,
            UsageWindow w, long now) {
        if (w == null || w.windowSeconds <= 0L) {
            return;
        }
        long resetAt = w.effectiveResetAtMillis(snapshot.fetchedAtMillis);
        if (w.showsResetCountdown() && resetAt > 0L && resetAt <= now) {
            return;
        }
        int left = Math.max(0, Math.min(100, w.remainingPercent()));
        UsagePace.Assessment pace = UsagePacePreferences.assess(a, p, snapshot, w, now);
        out.add(new Limit(p, label, snapshot, w, left, pace != null && pace.accelerated));
    }
}
