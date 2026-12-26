package dev.bennett.codexmeter;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import dev.oneuiproject.oneui.widget.CardItemView;
import dev.oneuiproject.oneui.widget.RoundedLinearLayout;
import java.util.List;

public final class ProviderAccountsActivity extends AppCompatActivity {
    public static final String EXTRA_PROVIDER = "provider";

    private UsageProvider tab;
    private UsageProvider provider;
    private LinearLayout content;
    private boolean dark;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    static Intent intent(Context context, UsageProvider provider) {
        return new Intent(context, ProviderAccountsActivity.class).putExtra(EXTRA_PROVIDER, provider.id);
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.applySelectedTheme(this);
        super.onCreate(state);
        if (GlassApp.redirect(this)) {
            return;
        }
        this.tab = UsageProvider.fromId(getIntent().getStringExtra(EXTRA_PROVIDER));
        this.provider = ProviderPreferences.shown(this, this.tab);
        this.dark = Ui.isDark(this);
        this.content = Ui.installPage(this, provider.displayName, true).content;
        androidx.swiperefreshlayout.widget.SwipeRefreshLayout refresh = findViewById(R.id.dashboard_refresh);
        if (refresh != null) refresh.setEnabled(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (this.content != null) {
            rebuild();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void rebuild() {
        content.removeAllViews();
        provider = ProviderPreferences.shown(this, tab);
        boolean signedIn = ProviderAccounts.isSignedIn(this, provider);
        if (!signedIn) {
            content.addView(Ui.separator(this, "Account"));
            RoundedLinearLayout card = Ui.cardGroup(this, dark);
            card.addView(Ui.actionRow(this, "Sign in to " + provider.displayName,
                    ProviderAccounts.summary(this, provider), R.drawable.ic_oui_add,
                    v -> SignInKind.choose(this, provider,
                            kind -> startActivity(SignInActivity.intent(this, kind)))));
            content.addView(card);
            addLogoChoice();
            return;
        }

        List<ProviderAccountSlots.Account> accounts = AccountSwitcher.accounts(this, provider);
        content.addView(Ui.separator(this, "Accounts"));
        RoundedLinearLayout card = Ui.cardGroup(this, dark);
        for (int i = 0; i < accounts.size(); i++) {
            ProviderAccountSlots.Account account = accounts.get(i);
            CardItemView row = Ui.actionRow(this, account.label,
                    account.detail().isEmpty() ? null : account.detail(), 0, v -> switchTo(account));
            row.setShowTopDivider(i > 0);
            android.widget.ImageView end = row.getEndImageView();
            if (end != null) {
                end.setImageResource(R.drawable.ic_reset_choice_check);
                end.setVisibility(account.active ? View.VISIBLE : View.INVISIBLE);
            }
            row.setContentDescription(account.label + (account.active ? ", showing" : ""));
            card.addView(row);
        }
        CardItemView add = Ui.actionRow(this, "Add account", null, R.drawable.ic_oui_add,
                v -> AccountSwitcher.add(this, provider));
        add.setShowTopDivider(true);
        card.addView(add);
        content.addView(card);
        if (accounts.size() > 1) {
            note("The dashboard, widgets and alerts follow the checked account.");
        }

        content.addView(Ui.separator(this, "Dashboard"));
        RoundedLinearLayout dashboard = Ui.cardGroup(this, dark);
        dashboard.addView(Ui.actionRow(this, "Arrange cards", null, 0, v -> startActivity(
                new Intent(this, DashboardReorderActivity.class)
                        .putExtra(DashboardReorderActivity.EXTRA_PROVIDER, provider.id))));
        content.addView(dashboard);
        addLogoChoice();

        boolean several = accounts.size() > 1;
        String who = ProviderAccounts.email(this, provider);
        String name = several && !who.isEmpty() ? who : provider.accountName;
        Ui.addSpacer(content, 24);
        RoundedLinearLayout out = Ui.cardGroup(this, dark);
        CardItemView signOut = Ui.actionRow(this, several ? "Sign out of " + name : "Sign out", null, 0,
                v -> confirmSignOut(name, several));
        android.widget.TextView signOutTitle = signOut.findViewById(dev.oneuiproject.oneui.design.R.id.cardview_title);
        if (signOutTitle != null) {
            signOutTitle.setTextColor(dark ? 0xFFFF6B5E : 0xFFE5372C);
        }
        out.addView(signOut);
        content.addView(out);
    }

    private void addLogoChoice() {
        if (!ProviderFamily.choosesAccountKind(provider)) return;
        List<UsageProvider> members = ProviderFamily.family(provider);
        String current = ProviderPreferences.getGrokLogo(this);
        CharSequence[] names = new CharSequence[members.size()];
        int checked = 0;
        for (int i = 0; i < members.size(); i++) {
            names[i] = members.get(i).backendName;
            if (logoValue(members.get(i)).equals(current)) checked = i;
        }
        content.addView(Ui.separator(this, "Appearance"));
        RoundedLinearLayout card = Ui.cardGroup(this, dark);
        card.addView(Ui.actionRow(this, "Logo", names[checked].toString(), 0, v -> new AppDialog(this)
                .setTitle("Logo")
                .setSingleChoiceItems(names, logoIndex(members), (dialog, which) -> {
                    dialog.dismiss();
                    String value = logoValue(members.get(which));
                    DiagnosticLog.info(this, "user", "grok_logo_changed", "logo", value);
                    ProviderPreferences.setGrokLogo(this, value);
                    Context app = getApplicationContext();
                    MainActivity.housekeeping(() -> WidgetRenderer.updateAll(app));
                    rebuild();
                })
                .setNegativeButton("Cancel", null)
                .show()));
        content.addView(card);
    }

    private int logoIndex(List<UsageProvider> members) {
        String current = ProviderPreferences.getGrokLogo(this);
        for (int i = 0; i < members.size(); i++) {
            if (logoValue(members.get(i)).equals(current)) return i;
        }
        return 0;
    }

    private static String logoValue(UsageProvider member) {
        return member == UsageProvider.GROK ? ProviderFamily.LOGO_GROK
                : ProviderFamily.LOGO_GROK_BUILD;
    }

    private void note(String text) {
        Ui.addSpacer(content, 8);
        TextView note = Ui.text(this, text, 13.0f, Ui.secondaryText(dark));
        int inset = Ui.dp(this, 24.0f);
        note.setPadding(inset, 0, inset, 0);
        content.addView(note);
    }

    private void switchTo(ProviderAccountSlots.Account account) {
        if (account.active) return;
        Context app = getApplicationContext();
        UsageProvider provider = account.provider == null ? this.provider : account.provider;
        DiagnosticLog.info(app, "user", "account_switch_picked", "provider", provider.id);
        MainActivity.housekeeping(() -> {
            boolean ok;
            try {
                ok = AccountSwitcher.activate(app, account, provider);
            } catch (Exception error) {
                DiagnosticLog.error(app, "auth", "account_switch_failed", error, "provider", provider.id);
                ok = false;
            }
            boolean done = ok;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                Toast.makeText(this, done ? "Showing " + account.label + "."
                        : "Couldn't switch accounts. Try again.", Toast.LENGTH_SHORT).show();
                rebuild();
            });
        });
    }

    private void confirmSignOut(String name, boolean several) {
        new AppDialog(this)
                .setTitle("Sign out of " + name + "?")
                .setMessage(several
                        ? "This removes this account's tokens and cached usage from this device. "
                                + "Your other " + provider.displayName + " accounts stay."
                        : "This removes encrypted " + provider.accountName + " tokens and cached "
                                + provider.displayName + " usage from this device. Other accounts stay signed in.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign out", (d, which) -> {
                    Context app = getApplicationContext();
                    MainActivity.housekeeping(() -> {
                        ProviderAccountSlots.signOutActive(app, provider);
                        runOnUiThread(() -> {
                            Toast.makeText(app, "Signed out of " + name + ".", Toast.LENGTH_SHORT).show();
                            if (isFinishing()) return;
                            if (ProviderPreferences.isAvailable(app, provider)) {
                                rebuild();
                            } else {
                                finish();
                            }
                        });
                    });
                })
                .create()
                .show();
    }
}
