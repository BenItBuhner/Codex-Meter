package dev.bennett.codexmeter;

import android.content.Context;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import android.content.Intent;
import dev.bennett.codexmeter.glass.GlassModel;
import java.util.ArrayList;
import java.util.List;

public final class AddAccountActivity extends AppCompatActivity {
    private ExpressivePages expressive;
    private String query = "";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    private ActivityResultLauncher<Intent> signIn;

    @Override
    protected void onCreate(Bundle state) {
        Ui.applySelectedTheme(this);
        super.onCreate(state);
        signIn = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        setResult(RESULT_OK);
                        finish();
                    }
                });
        if (AppPreferences.isLiquidGlassDesign(this) && GlassApp.redirect(this)) {
            return;
        }
        if (AppPreferences.isMaterialExpressiveDesign(this)) {
            expressive = ExpressivePages.attach(this, GlassScreens.PREFIX + "add_account", getIntent());
            if (expressive != null) {
                return;
            }
        }
        render();
    }

    private void pick(UsageProvider provider) {
        SignInKind.choose(this, provider, kind -> {
            DiagnosticLog.info(this, "user", "add_account_picked", "provider", kind.id);
            signIn.launch(SignInActivity.intent(this, kind));
        });
    }

    GlassModel.Page glassPage() {
        return glassPage(this, query, text -> {
            query = text;
            if (expressive != null) {
                expressive.changed();
            }
        }, this::pick);
    }

    interface Pick {
        void pick(UsageProvider provider);
    }

    static GlassModel.Page glassPage(Context context, String query, GlassModel.OnText onQuery, Pick onPick) {
        GlassModel.Page page = new GlassModel.Page(GlassScreens.PREFIX + "add_account", "Add account");
        page.intro = "Choose a service to connect. Each one gets its own tab on the dashboard.";
        GlassModel.Section search = GlassScreens.section(null);
        GlassModel.Row field = GlassScreens.row(GlassModel.Row.Kind.FIELD, "search", "", null);
        field.hint = "Search providers";
        field.value = query;
        field.onText = onQuery;
        search.rows.add(field);
        page.sections.add(search);
        List<UsageProvider> providers = ProviderCatalog.pickerProviders(connected(context), query);
        List<UsageProvider> tested = ProviderCatalog.tested(providers);
        List<UsageProvider> untested = ProviderCatalog.untested(providers);
        if (providers.isEmpty()) {
            GlassModel.Section none = GlassScreens.section(null);
            none.rows.add(GlassScreens.text("none", "No providers match."));
            page.sections.add(none);
        }
        if (!tested.isEmpty()) {
            page.sections.add(glassList(null, tested, onPick));
        }
        if (!untested.isEmpty()) {
            GlassModel.Section list = glassList(ProviderCatalog.UNTESTED_HEADER, untested, onPick);
            list.footer = ProviderCatalog.UNTESTED_FOOTER;
            page.sections.add(list);
        }
        return page;
    }

    private static GlassModel.Section glassList(String header, List<UsageProvider> providers,
            Pick onPick) {
        GlassModel.Section list = GlassScreens.section(header);
        for (UsageProvider provider : providers) {
            ProviderCatalog.Entry entry = ProviderCatalog.get(provider);
            GlassModel.Row row = GlassScreens.row(GlassModel.Row.Kind.LINK, provider.id,
                    provider.displayName, ProviderCatalog.pickerSummary(provider));
            row.icon = "provider_" + provider.id;
            row.plainIcon = true;
            row.tag = entry.inferred ? "Experimental" : null;
            row.onPress = () -> onPick.pick(provider);
            list.rows.add(row);
        }
        return list;
    }

    static List<UsageProvider> connected(Context context) {
        List<UsageProvider> connected = new ArrayList<>();
        for (UsageProvider provider : UsageProvider.values()) {
            if (ProviderAccounts.isSignedIn(context, provider)) connected.add(provider);
        }
        return connected;
    }

    private void render() {
        boolean dark = Ui.isDark(this);
        LinearLayout content = Ui.installPage(this, "Add account", true).content;
        findViewById(R.id.dashboard_refresh).setEnabled(false);
        TextView hint = Ui.text(this, "Choose a service to connect. Each one gets its own tab "
                + "on the dashboard.", 14.0f, Ui.secondaryText(dark));
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.setMargins(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 16));
        content.addView(hint, hintParams);
        ProviderPicker picker = new ProviderPicker(this, dark, connected(this), null, this::pick);
        content.addView(picker.view());
        Ui.addSpacer(content, 24);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
