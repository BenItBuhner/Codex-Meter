package dev.bennett.codexmeter;

import android.app.Activity;
import android.widget.Toast;
import dev.bennett.codexmeter.glass.GlassModel;
import java.util.ArrayList;
import java.util.List;

/**
 * The dashboard's account switcher, the same in every design: the provider's accounts (a check on
 * the one showing), Add account, and Manage accounts (the provider's page in Settings). Liquid Glass
 * shows it as a pull-down menu from its bar button; One UI, Classic and Material 3 Expressive as a
 * popup menu from theirs.
 */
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

    /**
     * The provider's accounts as last read, for Liquid Glass, which builds its screens on its render
     * thread: reading them means Keystore decrypts under the token store's lock, which can wait
     * seconds behind a refresh and stall the frame (and an activity's pause behind it). Reads on the
     * housekeeping thread instead and calls {@code loaded} on the main thread when the list changed;
     * until then returns the last list (or an empty one).
     */
    static List<ProviderAccountSlots.Account> cached(android.content.Context context,
            UsageProvider provider, Runnable loaded) {
        Loaded last = CACHE.get(provider);
        int changes = SecureTokenStore.CHANGES.get();
        if ((last == null || last.changes != changes) && LOADING.add(provider)) {
            android.content.Context app = context.getApplicationContext();
            MainActivity.housekeeping(() -> {
                try {
                    int before = SecureTokenStore.CHANGES.get();
                    List<ProviderAccountSlots.Account> fresh = ProviderAccountSlots.accounts(app, provider);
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

    private static String signature(List<ProviderAccountSlots.Account> accounts) {
        StringBuilder out = new StringBuilder();
        for (ProviderAccountSlots.Account a : accounts) {
            out.append(a.key).append('|').append(a.label).append('|').append(a.plan).append('|')
                    .append(a.active).append('\n');
        }
        return out.toString();
    }

    /** The menu's items for Liquid Glass's pull-down menu, from {@link #cached}. */
    static List<GlassModel.MenuItem> glassMenu(MainActivity activity, UsageProvider provider,
            List<ProviderAccountSlots.Account> accounts, Runnable manage) {
        List<GlassModel.MenuItem> items = new ArrayList<>();
        for (ProviderAccountSlots.Account account : accounts) {
            items.add(GlassModel.MenuItem.choice(account.label,
                    account.plan.isEmpty() ? null : account.plan, account.active,
                    () -> switchTo(activity, provider, account)));
        }
        items.add(null);
        items.add(new GlassModel.MenuItem("Add account", "plus", null, () -> add(activity, provider)));
        items.add(new GlassModel.MenuItem("Manage accounts", "personCircle", null, manage));
        return items;
    }

    /**
     * The switcher outside Liquid Glass: a One UI dialog (One UI 9, 9.5 and Classic) with the
     * accounts as a single-choice list, or a popup menu from the bar's account button in Material 3
     * Expressive.
     */
    static void showPopup(MainActivity activity, android.view.View anchor, UsageProvider provider,
            Runnable manage) {
        if (!AppPreferences.isMaterialExpressiveDesign(activity)) {
            showDialog(activity, provider, manage);
            return;
        }
        android.widget.PopupMenu popup = new android.widget.PopupMenu(activity, anchor,
                android.view.Gravity.END);
        android.view.Menu menu = popup.getMenu();
        List<ProviderAccountSlots.Account> accounts = ProviderAccountSlots.accounts(activity, provider);
        for (int i = 0; i < accounts.size(); i++) {
            ProviderAccountSlots.Account account = accounts.get(i);
            android.view.MenuItem item = menu.add(1, i, i, account.summary());
            item.setCheckable(true);
            item.setChecked(account.active);
        }
        menu.setGroupCheckable(1, true, true);
        // a line between the accounts and Add account / Manage accounts
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            menu.setGroupDividerEnabled(true);
        }
        menu.add(2, 1000, 1000, "Add account");
        menu.add(2, 1001, 1001, "Manage accounts");
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1000) {
                add(activity, provider);
            } else if (item.getItemId() == 1001) {
                manage.run();
            } else if (item.getItemId() < accounts.size()) {
                switchTo(activity, provider, accounts.get(item.getItemId()));
            }
            return true;
        });
        popup.show();
    }

    /** One UI's own dialog: tap an account to show it; Add account and Manage as buttons. */
    private static void showDialog(MainActivity activity, UsageProvider provider, Runnable manage) {
        List<ProviderAccountSlots.Account> accounts = ProviderAccountSlots.accounts(activity, provider);
        CharSequence[] labels = new CharSequence[accounts.size()];
        int checked = -1;
        for (int i = 0; i < accounts.size(); i++) {
            labels[i] = accounts.get(i).summary();
            if (accounts.get(i).active) checked = i;
        }
        new AppDialog(activity)
                .setTitle(provider.displayName + " accounts")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    switchTo(activity, provider, accounts.get(which));
                })
                .setPositiveButton("Add account", (dialog, which) -> add(activity, provider))
                .setNeutralButton("Manage", (dialog, which) -> manage.run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Shows another account; the dashboard redraws with its saved numbers, then refreshes them. */
    static void switchTo(MainActivity activity, UsageProvider provider,
            ProviderAccountSlots.Account account) {
        if (account.active) return;
        DiagnosticLog.info(activity, "user", "account_switch_picked", "provider", provider.id);
        android.content.Context app = activity.getApplicationContext();
        MainActivity.housekeeping(() -> {
            boolean switched;
            try {
                switched = ProviderAccountSlots.switchTo(app, provider, account.key);
            } catch (Exception error) {
                DiagnosticLog.error(app, "auth", "account_switch_failed", error, "provider", provider.id);
                switched = false;
            }
            boolean ok = switched;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing()) return;
                if (ok) {
                    Toast.makeText(activity, "Showing " + account.label + ".", Toast.LENGTH_SHORT).show();
                    activity.onAccountSwitched(provider);
                } else {
                    Toast.makeText(activity, "Couldn't switch accounts. Try again, or sign in to it "
                            + "again from Manage accounts.", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    /** Signs in to one more account of the provider. */
    static void add(Activity activity, UsageProvider provider) {
        DiagnosticLog.info(activity, "user", "add_provider_account_opened", "provider", provider.id);
        Ui.startSecondaryActivity(activity, SignInActivity.addAccountIntent(activity, provider));
    }
}
