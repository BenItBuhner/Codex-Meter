package dev.bennett.codexmeter;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

final class PooledAccounts {
    static final String ALL = "All";
    static final String HEADING = "All accounts";
    static final String EMPTY = "Refresh to load usage for your accounts.";

    private PooledAccounts() {
    }

    static List<UsageProvider> backends(UsageProvider provider) {
        List<UsageProvider> kinds = ProviderCatalog.signInKinds(provider);
        if (kinds.isEmpty()) kinds.add(provider);
        return kinds;
    }

    static List<ProviderAccountSlots.Account> accounts(Context context, UsageProvider provider) {
        List<ProviderAccountSlots.Account> out = new ArrayList<>();
        List<UsageProvider> backends = backends(provider);
        UsageProvider shown = backends.size() > 1
                ? ProviderPreferences.shown(context, provider) : provider;
        for (UsageProvider backend : backends) {
            for (ProviderAccountSlots.Account account
                    : ProviderAccountSlots.roster(context, backend)) {
                out.add(account.shownAs(backend, backends.size() > 1 ? backend.backendName : "",
                        account.active && backend == shown));
            }
        }
        return out;
    }

    static String memberId(ProviderAccountSlots.Account account) {
        return WidgetAccounts.memberId(account.provider == null ? "" : account.provider.id,
                account.parked ? account.key : account.key.isEmpty() ? "active" : account.key);
    }

    static List<PooledUsage.Member> members(Context context, UsageProvider provider) {
        return members(accounts(context, provider));
    }

    static List<PooledUsage.Member> members(List<ProviderAccountSlots.Account> accounts) {
        List<PooledUsage.Member> out = new ArrayList<>();
        for (ProviderAccountSlots.Account account : accounts) {
            out.add(new PooledUsage.Member(memberId(account), account.label, account.kind,
                    account.snapshot, account.needsSignIn));
        }
        return out;
    }

    static int count(Context context, UsageProvider provider) {
        int count = 0;
        for (UsageProvider backend : backends(provider)) {
            count += ProviderAccountSlots.count(context, backend);
        }
        return count;
    }

    static boolean offersAll(Context context, UsageProvider provider) {
        return provider != null && count(context, provider) >= 2;
    }

    static boolean isAll(Context context, UsageProvider provider) {
        return provider != null && ProviderPreferences.isFamilyViewAll(context, provider)
                && offersAll(context, provider);
    }

    static void setAll(Context context, UsageProvider provider, boolean all) {
        if (ProviderPreferences.isFamilyViewAll(context, provider) == all) return;
        ProviderPreferences.setFamilyViewAll(context, provider, all);
        ProviderAccountSlots.afterChange(context.getApplicationContext(), provider);
    }

    static PooledUsage.Pool pool(Context context, UsageProvider provider) {
        return PooledUsage.pool(members(context, provider), System.currentTimeMillis());
    }

    static List<PooledUsage.Meter> visibleMeters(Context context, UsageProvider provider,
            PooledUsage.Pool pool) {
        List<String> available = new ArrayList<>();
        for (PooledUsage.Meter meter : pool.meters) {
            if (available.contains(meter.sectionKey)) continue;
            if (provider == UsageProvider.CODEX && DashboardSections.isLimitKey(meter.sectionKey)
                    && !AppPreferences.showDashboardAdditionalLimits(context)) {
                continue;
            }
            if (ProviderPreferences.isDashboardSectionVisible(context, provider,
                    meter.sectionKey)) {
                available.add(meter.sectionKey);
            }
        }
        List<PooledUsage.Meter> out = new ArrayList<>();
        for (String key : DashboardSections.resolveOrder(
                ProviderPreferences.getDashboardOrder(context, provider), available)) {
            for (PooledUsage.Meter meter : pool.meters) {
                if (meter.sectionKey.equals(key)) out.add(meter);
            }
        }
        return out;
    }

    static List<PooledUsage.Line> idleLines(PooledUsage.Pool pool) {
        return PooledUsage.idle(pool.members);
    }

    static ProviderAccountSlots.Account find(List<ProviderAccountSlots.Account> accounts,
            String memberId) {
        for (ProviderAccountSlots.Account account : accounts) {
            if (memberId(account).equals(memberId)) return account;
        }
        return null;
    }

    static List<String> memberIds(List<ProviderAccountSlots.Account> accounts) {
        List<String> ids = new ArrayList<>();
        for (ProviderAccountSlots.Account account : accounts) ids.add(memberId(account));
        return ids;
    }

    static UsageSnapshot widgetSnapshot(Context context, UsageProvider provider,
            String storedChoices) {
        if (!offersAll(context, provider)) {
            return ProviderPreferences.loadSnapshot(context, provider);
        }
        List<ProviderAccountSlots.Account> accounts = accounts(context, provider);
        String resolved = WidgetAccounts.resolve(
                WidgetAccounts.choice(storedChoices, ProviderFamily.id(provider)),
                memberIds(accounts), ProviderPreferences.isFamilyViewAll(context, provider));
        if (WidgetAccounts.ALL.equals(resolved)) {
            UsageSnapshot pooled = PooledUsage.pool(members(accounts),
                    System.currentTimeMillis()).snapshot();
            if (pooled != null) return pooled;
        } else if (!WidgetAccounts.ACTIVE.equals(resolved)) {
            ProviderAccountSlots.Account account = find(accounts, resolved);
            if (account != null && account.snapshot != null) return account.snapshot;
        }
        return ProviderPreferences.loadSnapshot(context, provider);
    }

    static final class WidgetChoice {
        final List<String> labels = new ArrayList<>();
        final List<String> values = new ArrayList<>();
        int selected;

        String[] labelArray() {
            return labels.toArray(new String[0]);
        }
    }

    static WidgetChoice widgetChoice(Context context, UsageProvider provider,
            String storedChoices) {
        if (!offersAll(context, provider)) return null;
        WidgetChoice choice = new WidgetChoice();
        choice.labels.add("Same as app");
        choice.values.add(WidgetAccounts.SAME_AS_APP);
        choice.labels.add(ALL);
        choice.values.add(WidgetAccounts.ALL);
        for (ProviderAccountSlots.Account account : accounts(context, provider)) {
            choice.labels.add(account.kind.isEmpty() ? account.label
                    : account.label + " · " + account.kind);
            choice.values.add(memberId(account));
        }
        String stored = WidgetAccounts.choice(storedChoices, ProviderFamily.id(provider));
        choice.selected = Math.max(0, choice.values.indexOf(stored));
        return choice;
    }

    static String choiceLabel(Context context, UsageProvider provider, String storedChoices) {
        String choice = WidgetAccounts.choice(storedChoices, ProviderFamily.id(provider));
        if (WidgetAccounts.ALL.equals(choice)) return ALL;
        ProviderAccountSlots.Account account = find(accounts(context, provider), choice);
        return account == null ? "Same as app" : account.label;
    }

    static String lineValue(Context context, PooledUsage.Line line, long now) {
        if (line.member.needsSignIn) return PooledUsage.SIGN_IN_AGAIN;
        if (!line.updated) return PooledUsage.NOT_UPDATED;
        String left = line.limitReached ? "Limit reached" : line.remainingPercent + "% left";
        if (line.resetAtMillis <= 0L) return left;
        return left + " · " + UsageFormat.resetAt(context, line.resetAtMillis,
                WidgetOptions.RESET_RELATIVE, now);
    }
}
