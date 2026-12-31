package dev.bennett.codexmeter;

import android.content.Intent;
import dev.bennett.codexmeter.glass.GlassModel;
import dev.bennett.codexmeter.glass.GlassModel.Card;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class GlassCards {
    private GlassCards() {}

    static GlassModel.Dashboard build(MainActivity activity, UsageProvider provider) {
        GlassModel.Dashboard d = new GlassModel.Dashboard();
        d.title = provider.displayName;
        GitHubRelease update = activity.updateCardOnDashboard()
                ? UpdatePreferences.availableUpdate(activity) : null;
        if (update != null) {
            d.cards.add(update(activity, update));
        }
        ProviderStatus status = ProviderStatusStore.load(activity, provider);
        if (status != null && status.shouldShowCard()) {
            Card s = new Card(Card.Kind.NOTE);
            s.detail = "Service status";
            s.title = status.headline(provider.displayName);
            String checked = "From the official status page · " + UsageFormat.updated(
                    status.checkedAtMillis, System.currentTimeMillis()).replace("Updated", "checked");
            s.summary = status.detail().isEmpty() ? checked : status.detail() + "\n" + checked;
            d.cards.add(s);
        }
        if (PooledAccounts.isAll(activity, provider)) {
            pooled(activity, provider, d.cards);
            return d;
        }
        boolean signedIn = SecureTokenStore.isSignedIn(activity, provider);
        if (!signedIn) {
            d.cards.add(signIn(activity, provider));
            if (DemoMode.PROVIDERS.contains(provider)) d.cards.add(exploreDemo(activity));
            if (activity.showsFreeLimit(provider)) {
                d.cards.add(freeLimit(activity, System.currentTimeMillis()));
            }
            return d;
        }
        if (DemoMode.isOn(activity, provider)) d.cards.add(demoNotice(activity));
        UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(activity, provider);
        long now = System.currentTimeMillis();
        String error = ProviderPreferences.getLastError(activity, provider);
        if (ClaudeUsageApi.SIGN_IN_AGAIN_MESSAGE.equals(error)) {
            Card again = new Card(Card.Kind.UPDATE);
            again.title = provider.displayName + " sign-in expired";
            again.summary = error;
            again.warning = true;
            again.button = "Sign in with " + provider.vendorName + " again";
            again.onPress = () -> activity.launchSignIn(provider);
            d.cards.add(again);
        } else if (error != null && !error.isEmpty()) {
            Card e = new Card(Card.Kind.ERROR);
            e.title = error;
            d.cards.add(e);
        }
        if (provider == UsageProvider.CODEX) {
            codex(activity, snapshot, now, d.cards);
        } else {
            other(activity, provider, snapshot, now, d.cards);
        }
        return d;
    }

    static GlassModel.Dashboard priorityPage(MainActivity a) {
        GlassModel.Dashboard d = new GlassModel.Dashboard();
        d.title = PriorityPage.TITLE;
        GitHubRelease update = UpdatePreferences.availableUpdate(a);
        if (update != null) {
            d.cards.add(update(a, update));
        }
        PriorityPage page = PriorityPage.build(a);
        if (!page.signedInAnywhere()) {
            Card empty = new Card(Card.Kind.MESSAGE);
            empty.title = "Sign in to a provider to see the limits to watch here.";
            d.cards.add(empty);
            return d;
        }
        long now = System.currentTimeMillis();
        if (page.allClear()) {
            Card clear = new Card(Card.Kind.MESSAGE);
            clear.title = page.emptyLine();
            d.cards.add(clear);
        }
        for (String key : PriorityPrefs.sectionOrder(a)) {
            switch (key) {
                case PriorityMeters.SECTION:
                    if (!page.meters.isEmpty()) {
                        // one Pinned header; each card names its provider, side by side in a carousel
                        // or down the page
                        Card shelf = new Card(Card.Kind.CAROUSEL);
                        shelf.title = PriorityMeters.TITLE;
                        shelf.onPress = a::openPriorityMeters;
                        if (!PriorityPrefs.pinnedCarousel(a)) {
                            d.cards.add(heading(PriorityMeters.TITLE));
                        }
                        for (PriorityPage.Limit l : page.meters) {
                            Card m = meter(a, l.provider, l.title(), l.snapshot, l.window, now);
                            if (PriorityPrefs.pinnedCarousel(a)) {
                                shelf.items.add(m);
                            } else {
                                d.cards.add(m);
                            }
                        }
                        if (!shelf.items.isEmpty()) {
                            d.cards.add(shelf);
                        }
                    }
                    break;
                case BurnAll.SECTION:
                    if (!page.burn.isEmpty()) {
                        d.cards.add(heading(BurnAll.TITLE));
                        for (PriorityPage.Limit l : page.burn) {
                            d.cards.add(meter(a, l.provider, l.title(), l.snapshot, l.window, now));
                        }
                    }
                    break;
                case "alerts":
                    for (PriorityView.Item alert : page.alerts) {
                        Card c = new Card(Card.Kind.NOTE);
                        c.detail = alert.kind == PriorityView.Kind.DOWNTIME ? "Official incident" : "Performance warning";
                        c.title = alert.title;
                        c.summary = alert.detail;
                        d.cards.add(c);
                    }
                    break;
                case "news":
                    addNotes(a, d, PriorityPage.NEWS, page.news);
                    break;
                case "watch":
                    if (!page.watch.isEmpty()) {
                        d.cards.add(heading("Limits to watch"));
                        for (PriorityPage.Limit l : page.watch) {
                            d.cards.add(meter(a, l.provider, l.title(), l.snapshot, l.window, now));
                        }
                    }
                    break;
                case "used_up":
                    if (!page.usedUp.isEmpty()) {
                        Card used = new Card(Card.Kind.STATS);
                        used.detail = PriorityPage.USED_UP;
                        used.title = PriorityPage.USED_UP;
                        for (PriorityPage.Limit l : page.usedUp) {
                            used.stats.add(new String[] {l.title(), l.resetText(a, now)});
                        }
                        d.cards.add(used);
                    }
                    break;
                case "ready":
                    addNotes(a, d, PriorityPage.READY, page.ready);
                    break;
                case "coming_up":
                    addNotes(a, d, PriorityPage.COMING_UP, page.comingUp);
                    break;
                case "models":
                    addNotes(a, d, PriorityPage.NEW_MODELS, page.models);
                    break;
                default:
                    break;
            }
        }
        return d;
    }

    private static void addNotes(MainActivity a, GlassModel.Dashboard d, String title, List<PriorityNote> notes) {
        if (notes.isEmpty()) {
            return;
        }
        Card c = new Card(Card.Kind.STATS);
        c.detail = title;
        c.title = title;
        int dismissible = PriorityNote.dismissible(notes);
        for (PriorityNote n : notes) {
            c.stats.add(n.dismissible() ? n.lines() : new String[] {n.title, n.value});
            c.statIds.add(n.id());
            c.statDismiss.add(n.dismissible() ? () -> {
                PriorityPage.dismiss(a, n);
                a.rebuild();
            } : null);
        }
        if (dismissible > 1) {
            c.dismissAll = () -> {
                PriorityPage.dismissAll(a, notes);
                a.rebuild();
            };
        }
        d.cards.add(c);
    }

    private static void pooled(MainActivity a, UsageProvider provider, List<Card> out) {
        long now = System.currentTimeMillis();
        List<ProviderAccountSlots.Account> accounts = PooledAccounts.accounts(a, provider);
        PooledUsage.Pool pool = PooledUsage.pool(PooledAccounts.members(accounts), now);
        out.add(heading(PooledAccounts.HEADING));
        List<PooledUsage.Meter> meters = PooledAccounts.visibleMeters(a, provider, pool);
        for (PooledUsage.Meter meter : meters) {
            Card c = new Card(Card.Kind.METER);
            c.title = meter.title;
            c.value = meter.remainingPercent + "%";
            c.remaining = meter.remainingPercent / 100.0;
            boolean daily = meter.windowSeconds >= 86_400L;
            c.icon = daily ? "calendar" : "clock";
            c.color = daily ? "#5856d6" : "#007aff";
            c.detail = meter.resetAtMillis > 0L ? UsageFormat.resetAt(a, meter.resetAtMillis,
                    WidgetOptions.RESET_RELATIVE, now) : null;
            if (meter.limitReached) {
                c.fast = true;
                c.summary = "Limit reached";
            }
            out.add(c);
            out.add(breakdown(a, provider, accounts, meter.lines, now));
        }
        if (meters.isEmpty()) {
            Card empty = new Card(Card.Kind.MESSAGE);
            empty.title = PooledAccounts.EMPTY;
            out.add(empty);
            out.add(breakdown(a, provider, accounts, PooledAccounts.idleLines(pool), now));
        }
        if (a.showsFreeLimit(provider)) {
            out.add(freeLimit(a, now));
        }
    }

    private static Card breakdown(MainActivity a, UsageProvider provider,
            List<ProviderAccountSlots.Account> accounts, List<PooledUsage.Line> lines, long now) {
        Card c = new Card(Card.Kind.STATS);
        c.attached = true;
        for (PooledUsage.Line line : lines) {
            c.stats.add(new String[] {line.member.title(), PooledAccounts.lineValue(a, line, now)});
            c.statIds.add(line.member.id);
            c.statDismiss.add(null);
            ProviderAccountSlots.Account account = PooledAccounts.find(accounts, line.member.id);
            c.statPress.add(account == null ? null
                    : () -> AccountSwitcher.switchTo(a, provider, account));
        }
        return c;
    }

    private static Card heading(String title) {
        Card c = new Card(Card.Kind.HEADING);
        c.title = title;
        return c;
    }

    private static boolean codexShows(MainActivity a, String key) {
        return ProviderPreferences.isDashboardSectionVisible(a, UsageProvider.CODEX, key);
    }

    private static void codex(MainActivity a, UsageSnapshot snapshot, long now, List<Card> out) {
        Map<String, List<UsageLimit>> limitsByKey = new LinkedHashMap<>();
        List<String> available = new ArrayList<>();
        if (snapshot != null) {
            for (UsageLimit limit : snapshot.additionalLimits) {
                String key = DashboardSections.limitKey(limit);
                List<UsageLimit> group = limitsByKey.get(key);
                if (group == null) {
                    group = new ArrayList<>();
                    limitsByKey.put(key, group);
                }
                group.add(limit);
            }
            if (codexShows(a, DashboardSections.FIVE_HOUR) && snapshot.fiveHour != null) {
                available.add(DashboardSections.FIVE_HOUR);
            }
            if (codexShows(a, DashboardSections.WEEKLY) && snapshot.weekly != null) {
                available.add(DashboardSections.WEEKLY);
            }
            if (codexShows(a, DashboardSections.MONTHLY) && snapshot.monthly != null) {
                available.add(DashboardSections.MONTHLY);
            }
            if (codexShows(a, DashboardSections.SPEND_CONTROL) && snapshot.spendControl != null) {
                available.add(DashboardSections.SPEND_CONTROL);
            }
            if (AppPreferences.showDashboardAdditionalLimits(a)) {
                for (String key : limitsByKey.keySet()) {
                    if (codexShows(a, key)) {
                        available.add(key);
                    }
                }
            }
            if (codexShows(a, DashboardSections.USAGE_CREDITS) && snapshot.usageCredits != null
                    && snapshot.usageCredits.shouldDisplay()) {
                available.add(DashboardSections.USAGE_CREDITS);
            }
            if (codexShows(a, DashboardSections.USAGE_HISTORY) && snapshot.fetchedAtMillis > 0L
                    && (snapshot.fiveHour != null || snapshot.weekly != null || snapshot.monthly != null)) {
                available.add(DashboardSections.USAGE_HISTORY);
            }
        }
        if (codexShows(a, DashboardSections.RESET_CREDITS) && a.shouldShowResetCreditsCard(snapshot)) {
            available.add(DashboardSections.RESET_CREDITS);
        }
        for (String key : DashboardSections.resolveOrder(ProviderPreferences.getDashboardOrder(a, UsageProvider.CODEX), available)) {
            if (DashboardSections.FIVE_HOUR.equals(key)) {
                out.add(meter(a, UsageProvider.CODEX, "5-hour", snapshot, snapshot.fiveHour, now));
            } else if (DashboardSections.WEEKLY.equals(key)) {
                out.add(meter(a, UsageProvider.CODEX, "Weekly", snapshot, snapshot.weekly, now));
            } else if (DashboardSections.MONTHLY.equals(key)) {
                out.add(meter(a, UsageProvider.CODEX, "Monthly", snapshot, snapshot.monthly, now));
            } else if (DashboardSections.SPEND_CONTROL.equals(key)) {
                out.add(spendControl(a, snapshot, now));
            } else if (DashboardSections.USAGE_CREDITS.equals(key)) {
                out.add(credits(MainActivity.usageCreditBalance(snapshot.usageCredits),
                        MainActivity.usageCreditsSummary(snapshot.usageCredits), "Usage credits"));
            } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                out.add(history(a, UsageProvider.CODEX, snapshot));
            } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                out.add(resetCredits(a, UsageProvider.CODEX, now));
            } else {
                List<UsageLimit> group = limitsByKey.get(key);
                if (group == null) {
                    continue;
                }
                for (UsageLimit limit : group) {
                    if (limit.primary != null) {
                        out.add(meter(a, UsageProvider.CODEX, MainActivity.limitTitle(limit) + " · "
                                + MainActivity.cadenceLabel(limit.primary), snapshot, limit.primary, now));
                    }
                    if (limit.secondary != null) {
                        out.add(meter(a, UsageProvider.CODEX, MainActivity.limitTitle(limit) + " · "
                                + MainActivity.cadenceLabel(limit.secondary), snapshot, limit.secondary, now));
                    }
                }
            }
        }
        if (out.isEmpty()) {
            Card empty = new Card(Card.Kind.MESSAGE);
            empty.title = "No dashboard items are available. Refresh usage, or choose items in "
                    + "Settings, Dashboard, Edit dashboard.";
            out.add(empty);
        }
    }

    private static void other(MainActivity a, UsageProvider target, UsageSnapshot snapshot, long now,
            List<Card> out) {
        boolean anyUsage = false;
        if (snapshot != null) {
            Map<String, UsageLimit> limitsByKey = new LinkedHashMap<>();
            for (UsageLimit limit : snapshot.additionalLimits) {
                limitsByKey.put(DashboardSections.limitKey(limit), limit);
            }
            List<String> available = new ArrayList<>();
            List<String> sections = new ArrayList<>(DashboardSections.providerSections(snapshot, null));
            ClaudeSavedResets savedResets = target == UsageProvider.CLAUDE_CODE
                    ? ProviderPreferences.loadSavedResets(a, target) : null;
            if (savedResets != null && savedResets.shouldDisplay(now)) {
                sections.add(DashboardSections.RESET_CREDITS);
            }
            if (target.hasFreeLimit()) {
                sections.add(DashboardSections.FREE_LIMIT);
            }
            for (String key : sections) {
                if (DashboardSections.USAGE_HISTORY.equals(key)
                        && (snapshot.fetchedAtMillis <= 0L || (snapshot.fiveHour == null
                                && snapshot.weekly == null && snapshot.monthly == null))) {
                    continue;
                }
                if (ProviderPreferences.isDashboardSectionVisible(a, target, key)) {
                    available.add(key);
                }
            }
            anyUsage = snapshot.fiveHour != null || snapshot.weekly != null
                    || snapshot.monthly != null || !snapshot.additionalLimits.isEmpty()
                    || (snapshot.usageCredits != null && snapshot.usageCredits.shouldDisplay());
            for (String key : DashboardSections.resolveOrder(
                    ProviderPreferences.getDashboardOrder(a, target), available)) {
                if (DashboardSections.FIVE_HOUR.equals(key)) {
                    out.add(meter(a, target, MainActivity.cadenceLabel(snapshot.fiveHour), snapshot,
                            snapshot.fiveHour, now));
                } else if (DashboardSections.WEEKLY.equals(key)) {
                    out.add(meter(a, target, "Weekly", snapshot, snapshot.weekly, now));
                } else if (DashboardSections.MONTHLY.equals(key)) {
                    out.add(meter(a, target, "Monthly", snapshot, snapshot.monthly, now));
                } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                    out.add(history(a, target, snapshot));
                } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                    out.add(resetCredits(a, target, now));
                } else if (DashboardSections.FREE_LIMIT.equals(key)) {
                    out.add(freeLimit(a, now));
                } else {
                    UsageLimit limit = limitsByKey.get(key);
                    if (limit == null) {
                        continue;
                    }
                    boolean cadence = target != UsageProvider.GROK_BUILD;
                    if (limit.primary != null) {
                        out.add(meter(a, target, cadence ? MainActivity.limitTitle(limit) + " · "
                                + MainActivity.cadenceLabel(limit.primary) : limit.displayName(),
                                snapshot, limit.primary, now));
                    }
                    if (limit.secondary != null) {
                        out.add(meter(a, target, cadence ? MainActivity.limitTitle(limit) + " · "
                                + MainActivity.cadenceLabel(limit.secondary) : limit.displayName(),
                                snapshot, limit.secondary, now));
                    }
                }
            }
        }
        if (snapshot == null && a.showsFreeLimit(target)) {
            out.add(freeLimit(a, now));
        }
        if (!anyUsage) {
            Card empty = new Card(Card.Kind.MESSAGE);
            empty.title = "Refresh to load your " + target.displayName + " usage.";
            out.add(empty);
        }
        if (snapshot != null && snapshot.usageCredits != null && snapshot.usageCredits.shouldDisplay()) {
            UsageCredits credits = snapshot.usageCredits;
            out.add(credits(credits.unlimited ? "Unlimited" : credits.balance,
                    "Credit balance on your " + target.vendorName + " account", "Balance"));
        }
    }

    static Card meter(MainActivity a, UsageProvider provider, String label,
            UsageSnapshot snapshot, UsageWindow window, long now) {
        Card c = new Card(Card.Kind.METER);
        String reset = UsageFormat.reset(a, window, WidgetOptions.RESET_RELATIVE,
                snapshot.fetchedAtMillis, now);
        String detail = reset.isEmpty() ? null : reset;
        long resetAt = window.effectiveResetAtMillis(snapshot.fetchedAtMillis);
        if (window.showsResetCountdown() && resetAt > 0L && resetAt <= now) {
            window = new UsageWindow(0, window.windowSeconds, 0L, 0L);
            detail = "Reset passed · refresh to update";
        }
        int percent = window.remainingPercent();
        c.title = label;
        c.value = percent + "%";
        c.remaining = percent / 100.0;
        boolean daily = window.windowSeconds >= 86_400L;
        c.icon = daily ? "calendar" : "clock";
        // The iPhone app's meter accents: mint 5-hour, indigo weekly, blue monthly.
        c.color = window.windowSeconds >= 2_000_000L ? "#007aff" : daily ? "#5856d6" : "#00c7be";
        c.detail = detail;
        UsagePace.Assessment pace = UsagePacePreferences.assess(a, provider, snapshot, window, now);
        String estimate = UsageFormat.estimatedRemaining(pace);
        c.still = ReducedMotion.isRequested(a);
        String left = estimate.replace("Est. ", "");
        if (percent <= 0) {
            c.fast = true;
            c.summary = "Limit reached";
        } else if (pace != null && pace.accelerated) {
            c.fast = true;
            if (left.isEmpty()) {
                c.summary = "Running out early";
            } else {
                c.paceLabel = "Running out early";
                c.pace = left + " left";
            }
        } else if (BurnAll.surplus(window, snapshot.fetchedAtMillis, now) >= 0) {
            c.surplus = true;
            c.paceLabel = BurnAll.LABEL;
            c.pace = BurnAll.unusedText(BurnAll.surplus(window, snapshot.fetchedAtMillis, now));
        } else if (!left.isEmpty()) {
            c.paceLabel = "At this pace it lasts";
            c.pace = left;
        }
        return c;
    }

    private static Card spendControl(MainActivity a, UsageSnapshot snapshot, long now) {
        SpendControl control = snapshot.spendControl;
        Card c = new Card(Card.Kind.METER);
        c.title = "Monthly credit limit";
        int remaining = control.effectiveRemainingPercent();
        c.remaining = Math.max(0, remaining) / 100.0;
        c.value = remaining >= 0 ? remaining + "%" : UsageFormat.spendControlUsage(a, control);
        c.icon = "creditcard";
        c.color = "#34c759";
        String footer = control.sourceLabel();
        if (control.showsResetCountdown()) {
            footer += " · " + UsageFormat.resetAt(a, control.effectiveResetAtMillis(snapshot.fetchedAtMillis),
                    WidgetOptions.RESET_BOTH, now);
        }
        c.detail = UsageFormat.spendControlPercentUsed(control);
        if (c.detail.isEmpty()) {
            c.detail = null;
        }
        c.summary = UsageFormat.spendControlRemaining(a, control) + "\n" + footer;
        c.fast = control.reached;
        return c;
    }

    private static Card credits(String value, String summary, String title) {
        Card c = new Card(Card.Kind.BALANCE);
        c.title = title;
        c.value = value;
        c.summary = summary;
        c.icon = "creditcard";
        c.color = "#34c759";
        return c;
    }

    private static Card resetCredits(MainActivity a, UsageProvider target, long now) {
        boolean claude = target == UsageProvider.CLAUDE_CODE;
        boolean signedIn = SecureTokenStore.isSignedIn(a, target);
        ResetCreditsSnapshot credits = ProviderPreferences.loadResetCredits(a, target, now);
        int available = credits == null ? 0 : credits.availableCount;
        long nextExpiry = credits == null ? 0L : credits.nextExpiryMillis(now);
        Card c = new Card(Card.Kind.LINK);
        c.title = "Reset credits";
        c.value = !signedIn ? null : available == 1 ? "1 available" : available + " available";
        c.summary = a.resetCreditsSummary(signedIn, available, nextExpiry, now);
        c.icon = "bolt";
        c.color = "#ff9500";
        if (signedIn) {
            c.onPress = () -> a.startActivity(ResetCreditActivity.intent(a, target));
        }
        return c;
    }

    static Card history(MainActivity a, UsageProvider target, UsageSnapshot snapshot) {
        String kind = snapshot.weekly != null ? UsageHistory.WEEKLY
                : snapshot.fiveHour != null ? UsageHistory.FIVE_HOUR : UsageHistory.MONTHLY;
        String label = UsageHistory.WEEKLY.equals(kind) ? "Weekly"
                : UsageHistory.FIVE_HOUR.equals(kind) ? MainActivity.cadenceLabel(snapshot.fiveHour) : "Monthly";
        UsageWindow live = UsageHistory.WEEKLY.equals(kind) ? snapshot.weekly
                : UsageHistory.FIVE_HOUR.equals(kind) ? snapshot.fiveHour : snapshot.monthly;
        UsageHistory history = ProviderPreferences.loadUsageHistory(a, target, kind)
                .withLiveWindow(live, snapshot.fetchedAtMillis);
        Card c = new Card(Card.Kind.HISTORY);
        c.chart = GlassHistoryScreen.chart(a, target, label, live, snapshot, history, null, false, false).chart;
        c.title = "Usage history";
        c.value = label;
        c.color = "#007aff";
        GlassApp glass = GlassApp.of(a);
        c.onPress = glass != null
                ? () -> glass.openPage(GlassScreens.PREFIX + "history:" + target.id, null)
                : () -> UsageHistoryActivity.open(a, target);
        return c;
    }

    private static Card update(MainActivity a, GitHubRelease release) {
        boolean returnToStable = UpdateChannel.isReturnToStable(release,
                UpdatePreferences.installedVersion(a));
        Card c = new Card(Card.Kind.UPDATE);
        c.title = returnToStable ? "Return to Codex Meter " + release.version
                : "Codex Meter " + release.version + " is ready";
        c.summary = returnToStable
                ? "You are back on the stable channel. The stable APK installs in place over this alpha build after checksum verification."
                : release.prerelease
                        ? "A signed alpha release is available. The APK will be checksum-verified before Android asks you to approve installation."
                        : "A signed GitHub release is available. The APK will be checksum-verified before Android asks you to approve installation.";
        c.button = "Review update";
        c.onPress = () -> a.startActivity(new Intent(a, UpdateActivity.class)
                .putExtra(UpdateActivity.EXTRA_VERSION, release.version));
        return c;
    }

    private static Card exploreDemo(MainActivity a) {
        Card c = new Card(Card.Kind.UPDATE);
        c.title = "Just looking?";
        c.summary = "See ChatGPT, Claude and Grok with sample usage. Nothing is sent "
                + "anywhere, and signing in replaces the sample data.";
        c.button = "Explore demo";
        c.onPress = a::enterDemo;
        return c;
    }

    private static Card freeLimit(MainActivity a, long now) {
        Card free = credits(UsageFormat.resetAt(a, OpenCodeFree.nextResetMillis(now), "absolute", now),
                OpenCodeFree.EXPLANATION, OpenCodeFree.CARD_TITLE);
        free.icon = "clock";
        free.color = "#0a84ff";
        return free;
    }

    private static Card demoNotice(MainActivity a) {
        Card c = new Card(Card.Kind.UPDATE);
        c.title = "Demo data";
        c.summary = "This tab shows sample usage. Sign in from Settings, Providers to see your own.";
        c.button = "Leave demo";
        c.onPress = a::leaveDemo;
        return c;
    }

    private static Card signIn(MainActivity a, UsageProvider target) {
        Card c = new Card(Card.Kind.SIGN_IN);
        c.title = target.displayName;
        c.icon = "provider_" + target.id;
        c.color = "#1c1c1e";
        if (target == UsageProvider.CODEX) {
            c.summary = "See your ChatGPT 5-hour and weekly limits, reset credits and usage credits. "
                    + "Sign in with your ChatGPT account. Your tokens stay encrypted on this device.";
            c.button = ProviderPreferences.isSignInPending(a, target) ? "Continue sign-in" : "Sign in with ChatGPT";
        } else {
            c.summary = ProviderCatalog.signInIntro(target);
            c.button = ProviderPreferences.isSignInPending(a, target) ? "Continue sign-in" : ProviderCatalog.signInLabel(target);
        }
        c.onPress = () -> a.startOrContinueSignIn(target);
        return c;
    }
}
