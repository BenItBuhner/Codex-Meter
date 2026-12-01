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

    /** The menu's items for Liquid Glass's pull-down menu. */
    static List<GlassModel.MenuItem> glassMenu(MainActivity activity, UsageProvider provider,
            Runnable manage) {
        List<GlassModel.MenuItem> items = new ArrayList<>();
        for (ProviderAccountSlots.Account account : ProviderAccountSlots.accounts(activity, provider)) {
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
     * Popup menu for One UI, Classic and Material 3 Expressive, anchored to the bar's account button.
     */
    static void showPopup(MainActivity activity, android.view.View anchor, UsageProvider provider,
            Runnable manage) {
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
