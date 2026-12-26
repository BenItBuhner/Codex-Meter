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
        /** percent that would go unused at the reset at this pace ({@link BurnAll}), or -1 */
        final int surplus;

        Limit(UsageProvider provider, String label, UsageSnapshot snapshot, UsageWindow window, int left,
                boolean fast) {
            this.provider = provider;
            this.label = label;
            this.snapshot = snapshot;
            this.window = window;
            this.left = left;
            this.fast = fast;
            this.surplus = fast ? -1 : BurnAll.surplus(window, snapshot.fetchedAtMillis, System.currentTimeMillis());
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
    final List<Limit> meters = new ArrayList<>();
    final List<Limit> burn = new ArrayList<>();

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
            {PriorityMeters.SECTION, PriorityMeters.TITLE},
            {BurnAll.SECTION, BurnAll.TITLE},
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
        return meters.isEmpty() && burn.isEmpty() && watch.isEmpty() && usedUp.isEmpty() && alerts.isEmpty() && news.isEmpty() && ready.isEmpty()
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
            if (l.surplus >= 0) {
                page.burn.add(l);
            } else if (l.watch()) {
                page.watch.add(l);
            } else if (l.left <= 0) {
                page.usedUp.add(l);
            }
        }
        // the most that would go to waste first
        Collections.sort(page.burn, (x, y) -> Integer.compare(y.surplus, x.surplus));
        Collections.sort(page.watch, (x, y) -> Integer.compare(x.left, y.left));
        Collections.sort(page.usedUp, (x, y) -> Long.compare(PriorityView.resetOrder(x.resetAt()),
                PriorityView.resetOrder(y.resetAt())));
        addNotes(a, page, limits, now);
        if (PriorityPrefs.isViewEnabled(a)) {
            addModels(page, ModelDiscoveryStore.cardItems(a));
        }
        page.alerts.addAll(a.priorityItems());
        page.addPinnedMeters(a);
        page.filter(a);
        return page;
    }

    private void filter(Context context) {
        hide(context, PriorityMeters.SECTION, meters);
        hide(context, BurnAll.SECTION, burn);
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

    /** Pinned meters of the signed-in providers on this page; the rest stay saved but are skipped. */
    void addPinnedMeters(Context context) {
        for (String id : PriorityPrefs.meters(context)) {
            UsageProvider p = provider(id);
            if (p != null && providers.contains(p)) {
                meters.addAll(pinned(p, snapshot(context, p), PriorityMeters.meterKey(id)));
            }
        }
    }

    private static UsageProvider provider(String meterId) {
        String id = PriorityMeters.providerId(meterId);
        for (UsageProvider p : UsageProvider.values()) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    /** One pinned meter as the cards its provider's own page shows for it. */
    static List<Limit> pinned(UsageProvider p, UsageSnapshot snapshot, String key) {
        List<Limit> out = new ArrayList<>();
        UsageLimit limit = PriorityMeters.limit(snapshot, key);
        for (UsageWindow w : PriorityMeters.windows(snapshot, key)) {
            String label;
            if (limit != null) {
                label = p == UsageProvider.GROK_BUILD ? limit.displayName()
                        : MainActivity.limitTitle(limit) + " · " + MainActivity.cadenceLabel(w);
            } else {
                label = meterLabel(p, snapshot, key);
            }
            out.add(new Limit(p, label, snapshot, w, Math.max(0, Math.min(100, w.remainingPercent())), false));
        }
        return out;
    }

    private static String meterLabel(UsageProvider p, UsageSnapshot snapshot, String key) {
        if (DashboardSections.WEEKLY.equals(key)) {
            return "Weekly";
        }
        if (DashboardSections.MONTHLY.equals(key)) {
            return "Monthly";
        }
        if (DashboardSections.FIVE_HOUR.equals(key)) {
            return p == UsageProvider.CODEX || snapshot == null || snapshot.fiveHour == null ? "5-hour"
                    : MainActivity.cadenceLabel(snapshot.fiveHour);
        }
        UsageLimit limit = PriorityMeters.limit(snapshot, key);
        return limit == null ? key : MainActivity.limitEditTitle(limit);
    }

    /** A meter the picker offers: its id, its name, and what it reads right now. */
    static final class MeterChoice {
        final String id;
        final String title;
        final String summary;
        final boolean pinned;

        MeterChoice(String id, String title, String summary, boolean pinned) {
            this.id = id;
            this.title = title;
            this.summary = summary;
            this.pinned = pinned;
        }
    }

    /** Every meter that signed-in providers report, pinned ones first in their saved order. */
    static List<MeterChoice> meterChoices(Context context) {
        List<UsageProvider> signedIn = new ArrayList<>();
        for (UsageProvider p : ProviderPreferences.getEnabled(context)) {
            if (SecureTokenStore.isSignedIn(context, p)) {
                signedIn.add(p);
            }
        }
        return meterChoices(context, signedIn);
    }

    static List<MeterChoice> meterChoices(Context context, List<UsageProvider> signedIn) {
        java.util.Map<String, String[]> rows = new java.util.LinkedHashMap<>();
        for (UsageProvider p : signedIn) {
            UsageSnapshot snapshot = snapshot(context, p);
            for (String key : PriorityMeters.keys(snapshot)) {
                List<UsageWindow> windows = PriorityMeters.windows(snapshot, key);
                if (!windows.isEmpty()) {
                    rows.put(PriorityMeters.id(p.id, key), new String[] {
                            p.displayName + " · " + meterLabel(p, snapshot, key),
                            windows.get(0).remainingPercent() + "% left"});
                }
            }
        }
        List<String> saved = PriorityPrefs.meters(context);
        List<MeterChoice> out = new ArrayList<>();
        for (String id : PriorityMeters.choices(saved, new ArrayList<>(rows.keySet()))) {
            String[] row = rows.get(id);
            out.add(new MeterChoice(id, row[0], row[1], saved.contains(id)));
        }
        return out;
    }

    static final String CAROUSEL = "Show as carousel";
    static final String CAROUSEL_FOOTER = "Swipe sideways through pinned meters instead of listing them down the page.";
    static final String METERS_INTRO = "Pin the meters Priority should always show, and drag them into order.";
    static final String NO_METERS = "No meters yet. Refresh a provider to load its limits.";

    /** Pins or unpins one meter, keeping pinned meters in the order the picker shows them. */
    static void setMeterPinned(Context context, String id, boolean pinned, List<String> shownOrder) {
        DiagnosticLog.info(context, "user", "priority_meter " + id + " " + pinned);
        PriorityPrefs.setMeters(context, PriorityMeters.reorder(
                PriorityMeters.setPinned(PriorityPrefs.meters(context), id, pinned), shownOrder));
    }

    /** Saves the order the picker shows; rows that are not pinned are ignored. */
    static void setMeterOrder(Context context, List<String> shownOrder) {
        PriorityPrefs.setMeters(context, PriorityMeters.reorder(PriorityPrefs.meters(context), shownOrder));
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
