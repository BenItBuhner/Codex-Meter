package dev.bennett.codexmeter;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.Html;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import dev.bennett.codexmeter.glass.GlassModel;
import dev.bennett.codexmeter.glass.GlassModel.Card;
import dev.bennett.codexmeter.glass.GlassModel.Row;
import dev.bennett.codexmeter.glass.GlassModel.Section;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class GlassScreens {
    static final String PREFIX = "x:";
    static final String PRIORITY_METERS = PREFIX + "priority_meters";

    abstract static class Screen {
        final GlassScreens screens;

        Screen(GlassScreens screens) {
            this.screens = screens;
        }

        abstract GlassModel.Page page();

        void opened(Intent intent) {
        }

        void shown() {
        }

        void resumed() {
        }

        AppCompatActivity activity() {
            return screens.activity;
        }

        void changed() {
            screens.app.changed();
        }
    }

    interface Host {
        void changed();

        void openPage(String id, Intent intent);

        void start(Intent intent);

        void pop();

        void post(Runnable action);
    }

    final AppCompatActivity activity;
    final Host app;
    final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, Screen> cache = new HashMap<>();

    GlassScreens(AppCompatActivity activity, Host app) {
        this.activity = activity;
        this.app = app;
    }

    void dispose() {
        executor.shutdownNow();
    }

    static String pageFor(Intent intent) {
        if (intent == null || intent.getComponent() == null) {
            return null;
        }
        String name = intent.getComponent().getClassName();
        if (name.equals(ProvidersActivity.class.getName())) {
            return PREFIX + "tabs";
        }
        if (name.equals(ProviderAccountsActivity.class.getName())) {
            return PREFIX + "provider:" + providerOf(intent, ProviderAccountsActivity.EXTRA_PROVIDER);
        }
        if (name.equals(AddAccountActivity.class.getName())) {
            return PREFIX + "add_account";
        }
        if (name.equals(LockWidgetsActivity.class.getName())) {
            return PREFIX + "lock_widgets";
        }
        if (name.equals(CloudAccountActivity.class.getName())) {
            String page = intent.getStringExtra(CloudAccountActivity.EXTRA_PAGE);
            if ("agents".equals(page)) {
                return PREFIX + "cloud_agents";
            }
            if ("agent".equals(page)) {
                return PREFIX + "cloud_agent:" + intent.getStringExtra(CloudAccountActivity.EXTRA_AGENT);
            }
            return PREFIX + "cloud";
        }
        if (name.equals(AboutActivity.class.getName())) {
            return PREFIX + "about";
        }
        if (name.equals(UsageHistoryActivity.class.getName())) {
            return PREFIX + "history:" + providerOf(intent, UsageHistoryActivity.EXTRA_PROVIDER);
        }
        if (name.equals(ResetCreditActivity.class.getName())) {
            UsageProvider provider = UsageProvider.CLAUDE_CODE.id.equals(
                    intent.getStringExtra(MainActivity.EXTRA_PROVIDER))
                    ? UsageProvider.CLAUDE_CODE : UsageProvider.CODEX;
            return PREFIX + "reset:" + provider.id;
        }
        if (name.equals(DashboardReorderActivity.class.getName())
                && intent.getBooleanExtra(DashboardReorderActivity.EXTRA_METERS, false)) {
            return PRIORITY_METERS;
        }
        if (name.equals(DashboardReorderActivity.class.getName())) {
            return PREFIX + "reorder:" + providerOf(intent, DashboardReorderActivity.EXTRA_PROVIDER);
        }
        if (name.equals(UpdateActivity.class.getName())) {
            return PREFIX + "update";
        }
        if (name.equals(ReleaseHistoryActivity.class.getName())) {
            return PREFIX + "releases";
        }
        if (name.equals(LockWidgetConfigActivity.class.getName())) {
            return PREFIX + "lock_widget:" + intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        }
        return null;
    }

    static Intent intentFor(Context context, String id) {
        if (id == null || !id.startsWith(PREFIX)) {
            return null;
        }
        String[] parts = id.substring(PREFIX.length()).split(":", 2);
        String arg = parts.length > 1 ? parts[1] : "";
        switch (parts[0]) {
            case "tabs":
                return new Intent(context, ProvidersActivity.class);
            case "add_account":
                return new Intent(context, AddAccountActivity.class);
            case "lock_widgets":
                return new Intent(context, LockWidgetsActivity.class);
            case "cloud":
                return CloudAccountActivity.intent(context);
            case "cloud_agents":
                return CloudAccountActivity.agents(context);
            case "cloud_agent":
                return CloudAccountActivity.agent(context, arg);
            case "about":
                return new Intent(context, AboutActivity.class);
            case "history":
                return new Intent(context, UsageHistoryActivity.class)
                        .putExtra(UsageHistoryActivity.EXTRA_PROVIDER, arg);
            case "reset":
                return ResetCreditActivity.intent(context, UsageProvider.fromId(arg));
            case "reorder":
                return new Intent(context, DashboardReorderActivity.class)
                        .putExtra(DashboardReorderActivity.EXTRA_PROVIDER, arg);
            case "priority_meters":
                return DashboardReorderActivity.meters(context);
            case "update":
                return new Intent(context, UpdateActivity.class);
            case "releases":
                return new Intent(context, ReleaseHistoryActivity.class);
            case "lock_widget":
                return new Intent(context, LockWidgetConfigActivity.class)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, parseInt(arg));
            default:
                return null;
        }
    }

    private static String providerOf(Intent intent, String extra) {
        return UsageProvider.fromId(intent.getStringExtra(extra)).id;
    }

    GlassModel.Page page(String id) {
        Screen screen = screen(id);
        return screen == null ? null : screen.page();
    }

    void opened(String id, Intent intent) {
        Screen screen = screen(id);
        if (screen != null) {
            screen.opened(intent);
        }
    }

    Screen screen(String id) {
        if (id == null || !id.startsWith(PREFIX)) {
            return null;
        }
        Screen screen = cache.get(id);
        if (screen == null) {
            screen = create(id.substring(PREFIX.length()));
            if (screen != null) {
                cache.put(id, screen);
            }
        }
        return screen;
    }

    private Screen create(String id) {
        String[] parts = id.split(":", 2);
        String arg = parts.length > 1 ? parts[1] : "";
        switch (parts[0]) {
            case "tabs":
                return new Tabs(this);
            case "provider":
                return new Provider(this, UsageProvider.fromId(arg));
            case "lock_widgets":
                return new LockWidgets(this);
            case "cloud":
                return new GlassCloudScreens.Account(this);
            case "cloud_agents":
                return new GlassCloudScreens.Agents(this);
            case "cloud_agent":
                return new GlassCloudScreens.AgentPage(this, arg);
            case "about":
                return new About(this);
            case "reorder":
                return new Reorder(this, UsageProvider.fromId(arg));
            case "priority_meters":
                return new Meters(this);
            case "releases":
                return new Releases(this);
            case "history":
                return new GlassHistoryScreen(this, UsageProvider.fromId(arg));
            case "reset":
                return new GlassResetScreen(this, UsageProvider.fromId(arg));
            case "update":
                return new GlassUpdateScreen(this);
            case "lock_widget":
                return new GlassWidgetScreens.Lock(this, parseInt(arg), app::pop);
            case "widget":
                return new GlassWidgetScreens.Home(this, parseInt(arg), app::pop);
            case "add_account":
                return activity instanceof AddAccountActivity ? new Hosted(this) {
                    @Override
                    GlassModel.Page page() {
                        return ((AddAccountActivity) activity()).glassPage();
                    }
                } : new AddAccount(this);
            case "onboarding":
                return activity instanceof OnboardingActivity ? new Hosted(this) {
                    @Override
                    GlassModel.Page page() {
                        return ((OnboardingActivity) activity()).expressivePage();
                    }
                } : null;
            case "signin":
                return activity instanceof SignInActivity ? new Hosted(this) {
                    @Override
                    GlassModel.Page page() {
                        return ((SignInActivity) activity()).glassPage();
                    }
                } : null;
            default:
                return null;
        }
    }

    private abstract static class Hosted extends Screen {
        Hosted(GlassScreens screens) {
            super(screens);
        }
    }

    static final String ABOUT_ROBERT = "Robertg761";
    static final String ABOUT_ROBERT_ROLE = "Live usage notifications and the Now Bar";
    static final String ABOUT_FILIP = "Filip Bukovina";
    static final String ABOUT_FILIP_ROLE = "iPhone and iPad app";
    static final String ABOUT_FILIP_URL = "https://github.com/FBukovina";
    static final String URL_GLASSE = "https://github.com/BenItBuhner/Glasse";
    static final String URL_ONE_UI = "https://github.com/tribalfs/oneui-design";
    static final String URL_MATERIAL = "https://github.com/material-components/material-components-android";

    static final class AddAccount extends Screen {
        private String query = "";
        private UsageProvider picked;

        AddAccount(GlassScreens screens) {
            super(screens);
        }

        @Override
        void opened(Intent intent) {
            query = "";
            picked = null;
        }

        @Override
        GlassModel.Page page() {
            return AddAccountActivity.glassPage(activity(), query, text -> {
                query = text;
                changed();
            }, provider -> {
                SignInKind.choose(activity(), provider, kind -> {
                    DiagnosticLog.info(activity(), "user", "add_account_picked", "provider", kind.id);
                    picked = kind;
                    activity().startActivity(SignInActivity.intent(activity(), kind));
                });
            });
        }

        @Override
        void resumed() {
            UsageProvider provider = picked;
            if (provider != null && ProviderAccounts.isSignedIn(activity(), provider)) {
                picked = null;
                query = "";
                screens.app.pop();
            }
            changed();
        }
    }

    void put(String id, Screen screen) {
        cache.put(id, screen);
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static Row row(Row.Kind kind, String key, String title, String summary) {
        Row r = new Row(kind, key);
        r.title = title == null ? "" : title;
        r.summary = summary == null || summary.isEmpty() ? null : summary;
        return r;
    }

    static Row text(String key, String text) {
        return row(Row.Kind.TEXT, key, "", text);
    }

    static Section section(String header) {
        return new Section(header);
    }

    static Card note(String title, String text) {
        Card c = new Card(Card.Kind.NOTE);
        c.title = title;
        c.summary = text;
        return c;
    }

    static Section cards(Card... cards) {
        Section s = new Section(null);
        Collections.addAll(s.cards, cards);
        return s;
    }

    static byte[] png(Bitmap bitmap) {
        if (bitmap == null) {
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    static byte[] png(Context context, int drawable, int sizePx) {
        Drawable d = context.getDrawable(drawable);
        if (d == null) {
            return null;
        }
        Bitmap bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        d.setBounds(0, 0, sizePx, sizePx);
        d.draw(canvas);
        return png(bitmap);
    }

    void openUrl(String url, String failure) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (RuntimeException e) {
            Toast.makeText(activity, failure, Toast.LENGTH_LONG).show();
        }
    }

    static final class Tabs extends Screen {
        private List<UsageProvider> items;

        Tabs(GlassScreens screens) {
            super(screens);
        }

        @Override
        void shown() {
            items = null;
            for (ProviderStatusSources.Source source : ProviderCatalog.statusOnly()) {
                refreshStatus(source);
            }
        }

        private void refreshStatus(ProviderStatusSources.Source source) {
            Context app = activity().getApplicationContext();
            if (ProviderPreferences.watchesStatus(app, source)) {
                screens.executor.execute(() -> {
                    if (ProviderPreferences.watchesStatus(app, source)) {
                        ProviderStatusStore.refreshSource(app, source, true);
                        screens.app.post(this::changed);
                    }
                });
            }
        }

        private List<UsageProvider> items() {
            if (items == null) {
                items = new ArrayList<>();
                List<UsageProvider> enabled = ProviderPreferences.getEnabled(activity());
                for (UsageProvider provider : ProviderPreferences.getOrder(activity())) {
                    if (enabled.contains(provider)
                            || ProviderPreferences.isAvailable(activity(), provider)) {
                        items.add(provider);
                    }
                }
            }
            return items;
        }

        @Override
        GlassModel.Page page() {
            Context c = activity();
            GlassModel.Page page = new GlassModel.Page(PREFIX + "tabs", "Providers");
            Section list = section("On your dashboard");
            List<UsageProvider> enabled = ProviderPreferences.getEnabled(c);
            for (UsageProvider provider : items()) {
                Row r = row(Row.Kind.SWITCH_LINK, provider.id, provider.displayName,
                        ProviderAccounts.rowStatus(c, provider));
                r.icon = "provider_" + provider.id;
                r.plainIcon = true;
                r.checked = enabled.contains(provider);
                r.onToggle = on -> {
                    if (!ProviderPreferences.setEnabled(c, provider, on)) {
                        Toast.makeText(c, "Keep at least one provider on.", Toast.LENGTH_SHORT).show();
                    } else {
                        DiagnosticLog.info(c, "user", "provider_enabled_changed", "provider", provider.id);
                    }
                    changed();
                };
                r.onPress = () -> screens.app.openPage(PREFIX + "provider:" + provider.id, null);
                list.rows.add(r);
            }
            list.onMove = (from, to) -> {
                List<UsageProvider> order = items();
                order.add(to, order.remove(from));
                ProviderPreferences.setOrder(c, order);
                DiagnosticLog.info(c, "user", "provider_order_changed");
                changed();
            };
            page.sections.add(list);
            Section add = section(null);
            Row addRow = row(Row.Kind.ACTION, "account_add", "Add account", null);
            addRow.icon = "plus";
            addRow.plainIcon = true;
            addRow.color = "#34c759";
            addRow.onPress = () -> {
                DiagnosticLog.info(c, "user", "add_account_opened");
                screens.app.start(new Intent(c, AddAccountActivity.class));
            };
            add.rows.add(addRow);
            page.sections.add(add);
            Section status = section("Outage status");
            for (ProviderStatusSources.Source source : ProviderCatalog.statusOnly()) {
                Row watch = row(Row.Kind.SWITCH, source.id, source.displayName,
                        ProviderStatusStore.statusSummary(c, source));
                watch.checked = ProviderPreferences.watchesStatus(c, source);
                watch.onToggle = on -> {
                    ProviderPreferences.setWatchStatus(c, source, on);
                    refreshStatus(source);
                    changed();
                };
                status.rows.add(watch);
            }
            page.sections.add(status);
            return page;
        }
    }

    static final class Provider extends Screen {
        private final UsageProvider tab;

        Provider(GlassScreens screens, UsageProvider provider) {
            super(screens);
            this.tab = provider;
        }

        @Override
        GlassModel.Page page() {
            Context c = activity();
            UsageProvider provider = ProviderPreferences.shown(c, tab);
            GlassModel.Page page = new GlassModel.Page(PREFIX + "provider:" + tab.id, provider.displayName);
            boolean signedIn = ProviderAccounts.isSignedIn(c, provider);
            Section account = section(signedIn ? "Accounts" : "Account");
            if (signedIn) {
                List<ProviderAccountSlots.Account> accounts =
                        AccountSwitcher.cached(c, provider, this::changed);
                for (ProviderAccountSlots.Account a : accounts) {
                    Row r = row(Row.Kind.RADIO, "account:" + a.provider.id + ":" + a.key, a.label,
                            a.detail());
                    r.checked = a.active;
                    r.onPress = () -> switchAccount(a);
                    account.rows.add(r);
                }
                Row add = row(Row.Kind.ACTION, "account_add", "Add account", null);
                add.icon = "plus";
                add.plainIcon = true;
                add.color = "#34c759";
                add.onPress = () -> SignInKind.choose(activity(), provider,
                        kind -> screens.app.start(SignInActivity.addAccountIntent(c, kind)));
                account.rows.add(add);
                account.footer = accounts.size() > 1
                        ? "The dashboard, widgets and alerts follow the checked account."
                        : null;
            } else {
                Row signIn = row(Row.Kind.BUTTON, "sign_in", "Sign in to " + provider.displayName, null);
                signIn.onPress = () -> SignInKind.choose(activity(), provider,
                        kind -> screens.app.start(SignInActivity.intent(c, kind)));
                account.rows.add(signIn);
                account.footer = ProviderAccounts.summary(c, provider) + ".";
            }
            page.sections.add(account);

            Section dashboard = section("Dashboard");
            Row show = row(Row.Kind.SWITCH, "show", "Show on dashboard", null);
            show.checked = ProviderPreferences.isEnabled(c, provider);
            show.onToggle = on -> {
                if (!ProviderPreferences.setEnabled(c, provider, on)) {
                    Toast.makeText(c, "Keep at least one provider on.", Toast.LENGTH_SHORT).show();
                }
                changed();
            };
            dashboard.rows.add(show);
            Row cards = row(Row.Kind.LINK, "cards", "Arrange cards", null);
            cards.onPress = () -> screens.app.openPage(PREFIX + "reorder:" + provider.id, null);
            dashboard.rows.add(cards);
            page.sections.add(dashboard);

            if (ProviderFamily.choosesAccountKind(provider)) {
                Section logo = section("Logo");
                String current = ProviderPreferences.getGrokLogo(c);
                for (UsageProvider member : ProviderFamily.family(provider)) {
                    String value = member == UsageProvider.GROK
                            ? ProviderFamily.LOGO_GROK : ProviderFamily.LOGO_GROK_BUILD;
                    Row r = row(Row.Kind.RADIO, "logo:" + value, member.backendName, null);
                    r.checked = value.equals(current);
                    r.onPress = () -> {
                        DiagnosticLog.info(c, "user", "grok_logo_changed", "logo", value);
                        GlassApp.applyGrokLogo(c, value);
                        changed();
                    };
                    logo.rows.add(r);
                }
                page.sections.add(logo);
            }

            if (signedIn && (provider == UsageProvider.CODEX || provider == UsageProvider.CLAUDE_CODE)) {
                Section resets = section("Reset credits");
                Row saved = row(Row.Kind.LINK, "saved_resets", "Saved resets", null);
                saved.onPress = () -> screens.app.openPage(PREFIX + "reset:" + provider.id, null);
                resets.rows.add(saved);
                page.sections.add(resets);
            }

            if (signedIn) {
                Section out = section(null);
                boolean several = AccountSwitcher.cached(c, provider, this::changed).size() > 1;
                String who = ProviderAccounts.email(c, provider);
                Row signOut = row(Row.Kind.ACTION, "sign_out",
                        several && !who.isEmpty() ? "Sign out of " + who : "Sign out", null);
                signOut.destructive = true;
                signOut.onPress = this::confirmSignOut;
                out.rows.add(signOut);
                out.footer = several
                        ? "Removes the checked account from this device. Your next account takes its place."
                        : "Removes this account's tokens and cached usage from this device. Other "
                                + "providers stay signed in.";
                page.sections.add(out);
            }
            return page;
        }

        private void switchAccount(ProviderAccountSlots.Account account) {
            if (account.active) return;
            Context app = activity().getApplicationContext();
            UsageProvider provider = account.provider == null ? tab : account.provider;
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
                screens.app.post(() -> {
                    if (!done) {
                        Toast.makeText(app, "Couldn't switch accounts. Try again.", Toast.LENGTH_SHORT).show();
                    }
                    changed();
                });
            });
        }

        private void confirmSignOut() {
            Context c = activity();
            UsageProvider provider = ProviderPreferences.shown(c, tab);
            boolean several = ProviderAccountSlots.hasOthers(c, provider);
            String who = ProviderAccounts.email(c, provider);
            String name = several && !who.isEmpty() ? who : provider.accountName;
            new AppDialog(c)
                    .setTitle("Sign out of " + name + "?")
                    .setMessage(several
                            ? "This removes this account's tokens and cached usage from this device. "
                                    + "Your other " + provider.displayName + " accounts stay."
                            : "This removes encrypted " + provider.accountName + " tokens and cached "
                                    + provider.displayName + " usage from this device. Other accounts stay signed in.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Sign out", (dialog, which) -> {
                        Context app = c.getApplicationContext();
                        MainActivity.housekeeping(() -> {
                            ProviderAccountSlots.signOutActive(app, provider);
                            screens.app.post(() -> {
                                Toast.makeText(app, "Signed out of " + name + ".", Toast.LENGTH_SHORT).show();
                                changed();
                                if (!ProviderPreferences.isAvailable(app, provider)) {
                                    screens.app.pop();
                                }
                            });
                        });
                    })
                    .create()
                    .show();
        }
    }

    static final class LockWidgets extends Screen {
        LockWidgets(GlassScreens screens) {
            super(screens);
        }

        @Override
        GlassModel.Page page() {
            Context c = activity();
            GlassModel.Page page = new GlassModel.Page(PREFIX + "lock_widgets", "Lock screen widgets");
            GlassApp glass = GlassApp.of(c);
            List<SamsungLockWidgetSupport.LockInstance> widgets = glass == null
                    ? SamsungLockWidgetSupport.placedWidgets(c) : glass.lockWidgets();
            if (widgets == null) {
                page.intro = "Loading lock screen widgets…";
                return page;
            }
            if (widgets.isEmpty()) {
                page.intro = "No widgets yet. Add one from the lock screen: touch and hold, Edit, Widgets.";
                return page;
            }
            Section list = section(null);
            for (SamsungLockWidgetSupport.LockInstance widget : widgets) {
                int slots = SamsungLockWidgetSupport.slotCount(c, widget.appWidgetId) > 1
                        ? WidgetProviders.MAX_LOCK_WIDE : 1;
                String summary = WidgetProviders.summary(ProviderPreferences.getLockWidgetProviders(
                        c, widget.appWidgetId, slots));
                if (!ProviderPreferences.hasSavedWidgetProviders(c, widget.appWidgetId)) {
                    summary += " · automatic";
                }
                Row r = row(Row.Kind.LINK, "w" + widget.appWidgetId, widget.label(), summary);
                r.onPress = () -> screens.app.openPage(PREFIX + "lock_widget:" + widget.appWidgetId, null);
                list.rows.add(r);
            }
            page.sections.add(list);
            return page;
        }
    }

    static final class About extends Screen {
        private static final int DIAGNOSTIC_TAPS = 7;
        private int versionTaps;
        private byte[] icon;
        private byte[] benit;
        private byte[] josh;
        private byte[] robert;
        private byte[] filip;
        private boolean imagesRequested;

        About(GlassScreens screens) {
            super(screens);
        }

        @Override
        GlassModel.Page page() {
            AppCompatActivity c = activity();
            if (!imagesRequested && !screens.executor.isShutdown()) {
                imagesRequested = true;
                Context appContext = c.getApplicationContext();
                float density = c.getResources().getDisplayMetrics().density;
                screens.executor.execute(() -> {
                    int px = Math.round(44 * density);
                    byte[] logo = png(appContext, R.mipmap.ic_launcher, Math.round(60 * density));
                    byte[] creator = png(appContext, R.drawable.benit_github_avatar, px);
                    byte[] designer = png(appContext, R.drawable.codex_profile_avatar, px);
                    byte[] robertAvatar = png(appContext, R.drawable.robertg761_github_avatar, px);
                    byte[] filipAvatar = png(appContext, R.drawable.filip_bukovina_github_avatar, px);
                    screens.app.post(() -> {
                        if (c.isFinishing() || c.isDestroyed()) return;
                        icon = logo;
                        benit = creator;
                        josh = designer;
                        robert = robertAvatar;
                        filip = filipAvatar;
                        changed();
                    });
                });
            }
            GlassModel.Page page = new GlassModel.Page(PREFIX + "about", "About");
            page.actions.add(new GlassModel.Action("GitHub", "github", false,
                    () -> screens.openUrl(GitHubReleaseSource.REPOSITORY_URL, "No browser can open GitHub.")));
            page.actions.add(new GlassModel.Action("App info", "info", false, () -> c.startActivity(
                    new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + c.getPackageName())))));

            Section app = section(null);
            Row card = row(Row.Kind.INFO, "app", "Codex Meter",
                    c.getString(R.string.about_version, Ui.versionName(c)));
            card.image = icon;
            card.reserveImageSpace = true;
            card.imageSize = 60;
            card.onPress = this::onVersionTap;
            app.rows.add(card);
            Row whatsNew = row(Row.Kind.LINK, "whats_new", "What's new in " + WhatsNew.RELEASE, null);
            whatsNew.icon = "star";
            whatsNew.color = "#ff9500";
            whatsNew.onPress = () -> WhatsNewActivity.open(c);
            app.rows.add(whatsNew);
            page.sections.add(app);

            Section credits = section("Credits");
            credits.rows.add(person("benit", "BenIt Buhner", "App creator and AI geek", benit,
                    "https://github.com/BenItBuhner"));
            credits.rows.add(person("josh", "That Josh Guy", "App and Icon designer", josh,
                    "https://tjg.gg"));
            credits.rows.add(person("robertg761", ABOUT_ROBERT, ABOUT_ROBERT_ROLE, robert,
                    "https://github.com/Robertg761"));
            credits.rows.add(person("filip", ABOUT_FILIP, ABOUT_FILIP_ROLE, filip, ABOUT_FILIP_URL));
            page.sections.add(credits);

            Section dependencies = section("Dependencies");
            Row glasse = row(Row.Kind.LINK, "glasse", "Glassé", "The Liquid Glass you're looking at.");
            glasse.icon = "sparkles";
            glasse.color = "#007aff";
            glasse.onPress = () -> screens.openUrl(URL_GLASSE, "No browser can open the link.");
            dependencies.rows.add(glasse);
            Row oneUi = row(Row.Kind.LINK, "oneui", "One UI Design Library",
                    "The library that makes this app so pretty.");
            oneUi.icon = "paintbrush";
            oneUi.color = "#5856d6";
            oneUi.onPress = () -> screens.openUrl(URL_ONE_UI, "No browser can open the link.");
            dependencies.rows.add(oneUi);
            Row material = row(Row.Kind.LINK, "material", "Material Components",
                    "Google's components behind Material 3 Expressive.");
            material.icon = "widget";
            material.color = "#34c759";
            material.onPress = () -> screens.openUrl(URL_MATERIAL, "No browser can open the link.");
            dependencies.rows.add(material);
            page.sections.add(dependencies);
            return page;
        }

        private Row person(String key, String name, String role, byte[] avatar, String url) {
            Row r = row(Row.Kind.LINK, key, name, role);
            r.image = avatar;
            r.reserveImageSpace = true;
            r.roundImage = true;
            r.imageSize = 44;
            r.onPress = () -> screens.openUrl(url, "No browser can open the link.");
            return r;
        }

        private void onVersionTap() {
            Context c = activity();
            versionTaps++;
            int remaining = DIAGNOSTIC_TAPS - versionTaps;
            if (remaining <= 0) {
                Toast.makeText(c, "Diagnostics unlocked.", Toast.LENGTH_SHORT).show();
                activity().startActivity(SettingsActivity.diagnosticsIntent(c));
                versionTaps = 0;
            } else if (remaining <= 3) {
                Toast.makeText(c, remaining + " more tap" + (remaining == 1 ? "" : "s")
                        + " for diagnostics.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** The meters Priority can show: switch one on to pin it, drag the pinned ones into order. */
    static final class Meters extends Screen {
        private final List<PriorityPage.MeterChoice> items = new ArrayList<>();

        Meters(GlassScreens screens) {
            super(screens);
        }

        @Override
        void shown() {
            items.clear();
        }

        @Override
        GlassModel.Page page() {
            Context c = activity();
            if (items.isEmpty()) {
                items.addAll(PriorityPage.meterChoices(c));
            }
            GlassModel.Page page = new GlassModel.Page(PRIORITY_METERS, PriorityMeters.TITLE);
            page.intro = PriorityPage.METERS_INTRO;
            Section look = section(null);
            Row carousel = row(Row.Kind.SWITCH, "carousel", PriorityPage.CAROUSEL, null);
            carousel.checked = PriorityPrefs.pinnedCarousel(c);
            carousel.onToggle = on -> {
                PriorityPrefs.setPinnedCarousel(c, on);
                changed();
            };
            look.rows.add(carousel);
            look.footer = PriorityPage.CAROUSEL_FOOTER;
            page.sections.add(look);
            Section list = section(null);
            if (items.isEmpty()) {
                list.footer = PriorityPage.NO_METERS;
            }
            List<String> pinned = PriorityPrefs.meters(c);
            for (PriorityPage.MeterChoice item : items) {
                Row r = row(Row.Kind.SWITCH, item.id, item.title, item.summary);
                r.checked = pinned.contains(item.id);
                r.onToggle = on -> {
                    PriorityPage.setMeterPinned(c, item.id, on, order());
                    changed();
                };
                list.rows.add(r);
            }
            list.onMove = (from, to) -> {
                items.add(to, items.remove(from));
                PriorityPage.setMeterOrder(c, order());
                changed();
            };
            page.sections.add(list);
            return page;
        }

        private List<String> order() {
            List<String> order = new ArrayList<>();
            for (PriorityPage.MeterChoice item : items) {
                order.add(item.id);
            }
            return order;
        }
    }

    static final class Reorder extends Screen {
        private final UsageProvider provider;
        private final List<String[]> items = new ArrayList<>();

        Reorder(GlassScreens screens, UsageProvider provider) {
            super(screens);
            this.provider = provider;
        }

        @Override
        void shown() {
            items.clear();
        }

        @Override
        GlassModel.Page page() {
            Context c = activity();
            if (items.isEmpty()) {
                build(c);
            }
            GlassModel.Page page = new GlassModel.Page(PREFIX + "reorder:" + provider.id, "Edit dashboard");
            page.intro = provider == UsageProvider.CODEX
                    ? "Drag the handles to arrange your ChatGPT cards and use the switches to hide the "
                            + "ones you don't need. Model-specific limits such as GPT-5.3-Codex-Spark "
                            + "appear here automatically once OpenAI reports them for your account."
                    : "Drag the handles to arrange your " + provider.displayName + " cards and use "
                            + "the switches to hide the ones you don't need. Each provider keeps its "
                            + "own layout.";
            Section list = section(null);
            list.footer = provider == UsageProvider.CODEX
                    ? "Changes are saved instantly. Usage-credit balance and reset credits stay hidden "
                            + "when they have nothing to show (zero or below); 5-hour, weekly, "
                            + "monthly, and usage-history cards appear only while OpenAI reports data "
                            + "for them; and the monthly credit limit appears only for accounts under "
                            + "workspace spend controls — no matter where each card is placed or "
                            + "whether its switch is on."
                    : "Changes are saved instantly. Cards appear only while " + provider.vendorName
                            + " reports data for them, and new ones show up here automatically.";
            for (String[] item : items) {
                Row r = row(Row.Kind.SWITCH, item[0], item[1], item[2]);
                r.checked = ProviderPreferences.isDashboardSectionVisible(c, provider, item[0]);
                r.onToggle = on -> {
                    ProviderPreferences.setDashboardSectionVisible(c, provider, item[0], on);
                    changed();
                };
                list.rows.add(r);
            }
            list.onMove = (from, to) -> {
                items.add(to, items.remove(from));
                List<String> order = new ArrayList<>();
                for (String[] item : items) {
                    order.add(item[0]);
                }
                ProviderPreferences.setDashboardOrder(c, provider, order);
                changed();
            };
            page.sections.add(list);
            return page;
        }

        private void build(Context c) {
            items.addAll(cards(c, provider));
        }

        static List<String[]> cards(Context c, UsageProvider provider) {
            List<String[]> items = new ArrayList<>();
            if (provider != UsageProvider.CODEX) {
                buildProvider(c, provider, items);
                return items;
            }
            UsageSnapshot snapshot = AppPreferences.loadSnapshot(c);
            List<UsageLimit> limits = snapshot == null
                    ? Collections.<UsageLimit>emptyList() : snapshot.additionalLimits;
            List<String> ordered = DashboardSections.resolveOrder(
                    ProviderPreferences.getDashboardOrder(c, provider),
                    DashboardSections.defaultOrder(limits));
            for (String key : ordered) {
                if (DashboardSections.FIVE_HOUR.equals(key)) {
                    add(items, key, "5-hour limit", "Rolling 5-hour ChatGPT window");
                } else if (DashboardSections.WEEKLY.equals(key)) {
                    add(items, key, "Weekly limit", "Rolling 7-day ChatGPT window");
                } else if (DashboardSections.MONTHLY.equals(key)) {
                    add(items, key, "Monthly limit", "Rolling ~30-day ChatGPT window (free tier)");
                } else if (DashboardSections.SPEND_CONTROL.equals(key)) {
                    add(items, key, "Monthly credit limit",
                            "Workspace spend limit · shown only when OpenAI reports one");
                } else if (DashboardSections.USAGE_CREDITS.equals(key)) {
                    add(items, key, "Usage-credit balance", "Hidden automatically at a zero or negative balance");
                } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                    add(items, key, "Usage history", "Shown only when a 5-hour or weekly window is available");
                } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                    add(items, key, "Reset credits", "Hidden automatically when no resets are available");
                } else {
                    add(items, key, limitName(limits, key), "Model-specific limit · detected automatically");
                }
            }
            return items;
        }

        private static void buildProvider(Context c, UsageProvider provider, List<String[]> items) {
            UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(c, provider);
            List<UsageLimit> limits = snapshot == null
                    ? Collections.<UsageLimit>emptyList() : snapshot.additionalLimits;
            List<String> sections = new ArrayList<>(DashboardSections.providerSections(snapshot,
                    provider.usualDashboardSections()));
            if (provider == UsageProvider.CLAUDE_CODE
                    && ProviderPreferences.loadSavedResets(c, provider) != null) {
                sections.add(DashboardSections.RESET_CREDITS);
            }
            if (provider.hasFreeLimit()) {
                sections.add(DashboardSections.FREE_LIMIT);
            }
            List<String> ordered = DashboardSections.resolveOrder(
                    ProviderPreferences.getDashboardOrder(c, provider), sections);
            boolean cursor = provider == UsageProvider.GROK_BUILD;
            for (String key : ordered) {
                if (DashboardSections.FIVE_HOUR.equals(key)) {
                    add(items, key, "5-hour limit", "Rolling 5-hour " + provider.displayName + " window");
                } else if (DashboardSections.WEEKLY.equals(key)) {
                    add(items, key, cursor ? "Weekly usage" : "Weekly limit",
                            cursor ? "Your plan's usage, refreshed weekly"
                                    : "Rolling 7-day " + provider.displayName + " window");
                } else if (DashboardSections.MONTHLY.equals(key)) {
                    add(items, key, cursor ? "Monthly usage" : "Monthly limit",
                            cursor ? "Your plan's usage for the billing month"
                                    : "Monthly " + provider.displayName + " window");
                } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                    add(items, key, "Usage history", "Burn charts from usage samples kept on this device");
                } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                    add(items, key, "Reset credits", "Hidden automatically when no resets are available");
                } else if (DashboardSections.FREE_LIMIT.equals(key)) {
                    add(items, key, OpenCodeFree.CARD_TITLE, OpenCodeFree.EDIT_SUMMARY);
                } else {
                    add(items, key, limitName(limits, key), "Reported by " + provider.vendorName + " for your plan");
                }
            }
        }

        private static void add(List<String[]> items, String key, String title, String summary) {
            items.add(new String[] {key, title, summary});
        }

        private static String limitName(List<UsageLimit> limits, String key) {
            for (UsageLimit limit : limits) {
                if (limit != null && DashboardSections.limitKey(limit).equals(key)) {
                    return MainActivity.limitEditTitle(limit);
                }
            }
            return "Additional limit";
        }
    }

    static final class Releases extends Screen {
        private List<GitHubRelease> releases;
        private boolean failed;
        private boolean loading;

        Releases(GlassScreens screens) {
            super(screens);
        }

        @Override
        void opened(Intent intent) {
            Context app = activity().getApplicationContext();
            List<GitHubRelease> cached = UpdatePreferences.releases(app);
            releases = cached.isEmpty() ? null : cached;
            loading = true;
            screens.executor.execute(() -> {
                List<GitHubRelease> result;
                boolean error = false;
                try {
                    result = ReleaseUpdateClient.check(app);
                } catch (Exception e) {
                    result = UpdatePreferences.releases(app);
                    error = true;
                }
                List<GitHubRelease> done = result;
                boolean failure = error;
                activity().runOnUiThread(() -> {
                    releases = done;
                    failed = failure;
                    loading = false;
                    changed();
                });
            });
        }

        @Override
        GlassModel.Page page() {
            Context c = activity();
            GlassModel.Page page = new GlassModel.Page(PREFIX + "releases", "Release history");
            if (releases == null && loading) {
                Card wait = new Card(Card.Kind.MESSAGE);
                wait.title = "Loading release history…";
                page.sections.add(cards(wait));
                return page;
            }
            String installed = UpdatePreferences.installedVersion(c);
            page.sections.add(cards(note("Installed version " + installed,
                    "Newer and matching releases from Codex Meter "
                            + ReleaseUpdatePolicy.FIRST_IN_APP_UPDATE_VERSION
                            + " onward are checksum- and signature-verified in the app. Releases before "
                            + ReleaseUpdatePolicy.FIRST_IN_APP_UPDATE_VERSION
                            + " are irreversible and must be installed from GitHub because those builds lack "
                            + "working in-app updates. Other older versions still require uninstalling first, "
                            + "which removes local data and widgets. Alpha builds are the exception: they "
                            + "share the stable version code, so the newest stable release always installs "
                            + "back in place.")));
            if (failed) {
                Card error = new Card(Card.Kind.ERROR);
                error.title = UpdatePreferences.lastError(c);
                page.sections.add(cards(error));
            }
            if (releases == null || releases.isEmpty()) {
                page.sections.add(cards(note("No installable releases yet",
                        "GitHub currently has no published release containing both the expected APK "
                                + "and SHA256SUMS.txt.")));
                return page;
            }
            Section list = section(null);
            for (GitHubRelease release : releases) {
                list.cards.add(release(c, release, installed));
            }
            Section heading = section("Published versions");
            heading.rows.add(text("published", releases.size() + " release"
                    + (releases.size() == 1 ? "" : "s") + " on GitHub."));
            page.sections.add(heading);
            page.sections.add(list);
            return page;
        }

        private Card release(Context c, GitHubRelease release, String installed) {
            int comparison = ReleaseVersion.compare(release.version, installed);
            boolean irreversible = ReleaseUpdatePolicy.isIrreversible(release.version);
            boolean returnToStable = UpdateChannel.isReturnToStable(release, installed);
            String suffix = release.prerelease ? " · Prerelease"
                    : irreversible ? " · Irreversible"
                    : comparison > 0 ? " · Update"
                    : comparison == 0 ? " · Installed" : " · Older";
            String published = release.publishedAt.length() >= 10
                    ? release.publishedAt.substring(0, 10) : "Unknown date";
            Card card = new Card(Card.Kind.UPDATE);
            card.title = release.name;
            card.summary = "v" + release.version + suffix + " · " + published;
            card.warning = irreversible;
            StringBuilder detail = new StringBuilder();
            if (irreversible) {
                detail.append(ReleaseUpdatePolicy.irreversibleSummary())
                        .append(". Update manually from the GitHub release page.");
            }
            card.detail = detail.length() == 0 ? null : detail.toString();
            if (irreversible) {
                card.button = "Open on GitHub";
                card.onPress = () -> screens.openUrl(release.pageUrl,
                        "No browser can open the GitHub release page.");
            } else {
                card.button = returnToStable ? "View stable return"
                        : comparison < 0 ? "View downgrade" : comparison == 0 ? "View reinstall"
                        : "View update";
                card.onPress = () -> screens.app.start(new Intent(c, UpdateActivity.class)
                        .putExtra(UpdateActivity.EXTRA_VERSION, release.version));
            }
            return card;
        }
    }
}
