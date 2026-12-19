package dev.bennett.codexmeter;

import android.app.Activity;
import android.widget.Toast;
import dev.bennett.codexmeter.glass.GlassModel;
import java.util.ArrayList;
import java.util.List;

final class AccountSwitcher {
    private AccountSwitcher() {
    }

    private static final class Loaded {
        final int changes;
        final List<ProviderAccountSlots.Account> accounts;

        Loaded(int changes, List<ProviderAccountSlots.Account> accounts) {
            this.changes = changes;
            this.accounts = accounts;
        }
    }

    private static final java.util.Map<UsageProvider, Loaded> CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<UsageProvider> LOADING =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    static List<ProviderAccountSlots.Account> cached(android.content.Context context,
            UsageProvider provider, Runnable loaded) {
        Loaded last = CACHE.get(provider);
        int changes = SecureTokenStore.CHANGES.get();
        if ((last == null || last.changes != changes) && LOADING.add(provider)) {
            android.content.Context app = context.getApplicationContext();
            MainActivity.housekeeping(() -> {
                try {
                    int before = SecureTokenStore.CHANGES.get();
                    List<ProviderAccountSlots.Account> fresh = accounts(app, provider);
                    Loaded previous = CACHE.put(provider, new Loaded(before, fresh));
                    if (previous == null || !signature(previous.accounts).equals(signature(fresh))) {
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(loaded);
                    }
                } finally {
                    LOADING.remove(provider);
                }
            });
        }
        return last == null ? new ArrayList<>() : last.accounts;
    }

    static List<ProviderAccountSlots.Account> accounts(android.content.Context context,
            UsageProvider provider) {
        List<UsageProvider> kinds = ProviderCatalog.signInKinds(provider);
        if (kinds.isEmpty()) {
            List<ProviderAccountSlots.Account> out = new ArrayList<>();
            for (ProviderAccountSlots.Account account
                    : ProviderAccountSlots.accounts(context, provider)) {
                out.add(account.shownAs(provider, "", account.active));
            }
            return out;
        }
        UsageProvider shown = ProviderPreferences.shown(context, provider);
        List<List<ProviderAccountSlots.Account>> perKind = new ArrayList<>();
        for (UsageProvider member : kinds) {
            perKind.add(ProviderAccountSlots.accounts(context, member));
        }
        return merged(kinds, perKind, shown);
    }

    static List<ProviderAccountSlots.Account> merged(List<UsageProvider> kinds,
            List<List<ProviderAccountSlots.Account>> perKind, UsageProvider shown) {
        List<ProviderAccountSlots.Account> out = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) {
            UsageProvider member = kinds.get(i);
            for (ProviderAccountSlots.Account account : perKind.get(i)) {
                out.add(account.shownAs(member, member.backendName,
                        account.active && member == shown));
            }
        }
        return out;
    }

    static boolean activate(android.content.Context app, ProviderAccountSlots.Account account,
            UsageProvider fallback) throws Exception {
        UsageProvider backend = account.provider == null ? fallback : account.provider;
        if (account.parked && !ProviderAccountSlots.switchTo(app, backend, account.key)) {
            return false;
        }
        if (ProviderFamily.isMerged(backend)) {
            ProviderPreferences.setShown(app, backend);
            if (!account.parked) ProviderAccountSlots.afterChange(app, backend);
        }
        return true;
    }

    private static String signature(List<ProviderAccountSlots.Account> accounts) {
        StringBuilder out = new StringBuilder();
        for (ProviderAccountSlots.Account a : accounts) {
            out.append(a.key).append('|').append(a.label).append('|').append(a.detail()).append('|')
                    .append(a.active).append('\n');
        }
        return out.toString();
    }

    static List<GlassModel.MenuItem> glassMenu(MainActivity activity, UsageProvider provider,
            List<ProviderAccountSlots.Account> accounts, Runnable manage) {
        List<GlassModel.MenuItem> items = new ArrayList<>();
        boolean all = offersAll(accounts) && PooledAccounts.isAll(activity, provider);
        if (offersAll(accounts)) {
            items.add(GlassModel.MenuItem.choice(PooledAccounts.ALL, null, all,
                    () -> showAll(activity, provider)));
        }
        for (ProviderAccountSlots.Account account : accounts) {
            items.add(GlassModel.MenuItem.choice(account.label,
                    account.detail().isEmpty() ? null : account.detail(), account.active && !all,
                    () -> switchTo(activity, provider, account)));
        }
        return items;
    }

    static boolean offersAll(List<ProviderAccountSlots.Account> accounts) {
        return accounts.size() >= 2;
    }

    static List<String> choiceLabels(List<ProviderAccountSlots.Account> accounts) {
        List<String> labels = new ArrayList<>();
        if (offersAll(accounts)) labels.add(PooledAccounts.ALL);
        for (ProviderAccountSlots.Account account : accounts) labels.add(account.summary());
        return labels;
    }

    static int checkedChoice(List<ProviderAccountSlots.Account> accounts, boolean all) {
        int offset = offersAll(accounts) ? 1 : 0;
        if (offset == 1 && all) return 0;
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).active) return i + offset;
        }
        return -1;
    }

    private static void pick(MainActivity activity, UsageProvider provider,
            List<ProviderAccountSlots.Account> accounts, int which) {
        int offset = offersAll(accounts) ? 1 : 0;
        if (offset == 1 && which == 0) {
            showAll(activity, provider);
        } else if (which - offset >= 0 && which - offset < accounts.size()) {
            switchTo(activity, provider, accounts.get(which - offset));
        }
    }

    static void showAll(MainActivity activity, UsageProvider provider) {
        DiagnosticLog.info(activity, "user", "account_all_picked", "provider", provider.id);
        android.content.Context app = activity.getApplicationContext();
        MainActivity.housekeeping(() -> {
            PooledAccounts.setAll(app, provider, true);
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing()) activity.onAccountSwitched(provider);
            });
        });
    }

    static void showPopup(MainActivity activity, android.view.View anchor, UsageProvider provider,
            Runnable manage) {
        if (!AppPreferences.isMaterialExpressiveDesign(activity)) {
            showDialog(activity, provider, manage);
            return;
        }
        android.widget.PopupMenu popup = new android.widget.PopupMenu(activity, anchor,
                android.view.Gravity.END);
        android.view.Menu menu = popup.getMenu();
        List<ProviderAccountSlots.Account> accounts = accounts(activity, provider);
        List<String> labels = new ArrayList<>();
        if (offersAll(accounts)) labels.add(PooledAccounts.ALL);
        for (ProviderAccountSlots.Account account : accounts) labels.add(account.shortSummary());
        int checked = checkedChoice(accounts, PooledAccounts.isAll(activity, provider));
        for (int i = 0; i < labels.size(); i++) {
            android.view.MenuItem item = menu.add(1, i, i, labels.get(i));
            item.setCheckable(true);
            item.setChecked(i == checked);
        }
        menu.setGroupCheckable(1, true, true);
        popup.setOnMenuItemClickListener(item -> {
            pick(activity, provider, accounts, item.getItemId());
            return true;
        });
        popup.show();
    }

    private static void showDialog(MainActivity activity, UsageProvider provider, Runnable manage) {
        List<ProviderAccountSlots.Account> accounts = accounts(activity, provider);
        CharSequence[] labels = choiceLabels(accounts).toArray(new CharSequence[0]);
        int checked = checkedChoice(accounts, PooledAccounts.isAll(activity, provider));
        new AppDialog(activity)
                .setTitle(provider.displayName + " accounts")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    pick(activity, provider, accounts, which);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    static void switchTo(MainActivity activity, UsageProvider provider,
            ProviderAccountSlots.Account account) {
        android.content.Context app = activity.getApplicationContext();
        if (account.active) {
            if (!ProviderPreferences.isFamilyViewAll(activity, provider)) return;
            MainActivity.housekeeping(() -> {
                PooledAccounts.setAll(app, provider, false);
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing()) activity.onAccountSwitched(provider);
                });
            });
            return;
        }
        DiagnosticLog.info(activity, "user", "account_switch_picked", "provider", provider.id);
        MainActivity.housekeeping(() -> {
            boolean switched;
            try {
                ProviderPreferences.setFamilyViewAll(app, provider, false);
                switched = activate(app, account, provider);
            } catch (Exception error) {
                DiagnosticLog.error(app, "auth", "account_switch_failed", error, "provider", provider.id);
                switched = false;
            }
            boolean ok = switched;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing()) return;
                if (ok) {
                    Toast.makeText(activity, "Showing " + account.label + ".", Toast.LENGTH_SHORT).show();
                    activity.onAccountSwitched(account.provider == null ? provider : account.provider);
                } else {
                    Toast.makeText(activity, "Couldn't switch accounts. Try again, or sign in to it "
                            + "again from Manage accounts.", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    static void add(Activity activity, UsageProvider provider) {
        SignInKind.choose(activity, provider, kind -> {
            DiagnosticLog.info(activity, "user", "add_provider_account_opened", "provider", kind.id);
            Ui.startSecondaryActivity(activity, SignInActivity.addAccountIntent(activity, kind));
        });
    }
}
