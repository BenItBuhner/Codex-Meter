package dev.bennett.codexmeter;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.XmlResourceParser;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import com.benitbuhner.glasse.android.GlasseHost;
import com.benitbuhner.glasse.ui.ScreenMaker;
import dev.bennett.codexmeter.glass.CodexGlass;
import dev.bennett.codexmeter.glass.GlassIcons;
import dev.bennett.codexmeter.glass.GlassLook;
import dev.bennett.codexmeter.glass.GlassModel;
import dev.bennett.codexmeter.glass.GlassSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

final class GlassApp implements GlassSource, GlassScreens.Host {
    static final String EXTRA_SETTINGS_PAGE = "glass_settings_page";
    private static final String STATE_PAGE = "glass_settings_page";

    interface Host {
        GlassApp glass();
    }

    static final String EXTRA_GLASS_INTENT = "glass_intent";

    private final AppCompatActivity activity;
    private final String landing;
    private final GlassSettings settings;
    private final GlassScreens screens;
    final GlassCloudScreens.Portrait portrait = new GlassCloudScreens.Portrait();
    private final GlasseHost glasse;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (prefs, key) -> {
                if (key != null && key.startsWith("glass_")) {
                    applyLook(GlassApp.this.activity);
                }
                changedSoon();
            };
    private boolean refreshing;
    private Nav nav;
    private volatile String shownPage = "root";
    private GlassDialog dialog;
    private GlassModel.Dialog model;
    private String dialogScreen;
    private boolean pending;
    private boolean batching;
    private GlassLoop loop;
    private GlassSnapshot snapshot;
    private boolean checkingWidgets;
    private List<SamsungLockWidgetSupport.LockInstance> widgets;
    private long widgetsChecked;

    void loadPortrait(int version, String initial, int px) {
        if (screens.executor.isShutdown()) return;
        Context app = activity.getApplicationContext();
        screens.executor.execute(() -> {
            byte[] image = GlassCloudScreens.Portrait.render(app, initial, px);
            ui.post(() -> {
                if (activity.isDestroyed() || activity.isFinishing()) return;
                if (portrait.complete(version, image) && settingsActive()) changedSoon();
            });
        });
    }

    // Settings summary and detail share the same scan. Keep the last result while the
    // widget service answers the per-component Binder queries on a worker.
    List<SamsungLockWidgetSupport.LockInstance> lockWidgets() {
        if (!checkingWidgets && !screens.executor.isShutdown()
                && (widgets == null || android.os.SystemClock.uptimeMillis() - widgetsChecked >= 5000L)) {
            checkingWidgets = true;
            Context app = activity.getApplicationContext();
            screens.executor.execute(() -> {
                List<SamsungLockWidgetSupport.LockInstance> result = SamsungLockWidgetSupport.placedWidgets(app);
                ui.post(() -> {
                    if (activity.isDestroyed() || activity.isFinishing()) return;
                    widgets = result;
                    widgetsChecked = android.os.SystemClock.uptimeMillis();
                    checkingWidgets = false;
                    if (settingsActive()) changedSoon();
                });
            });
        }
        return widgets;
    }

    interface Touch {
        boolean dispatch(MotionEvent ev);
    }

    GlassApp(MainActivity activity, Touch superTouch) {
        this(activity, superTouch, null);
    }

    GlassApp(AppCompatActivity activity, Touch superTouch, String landing) {
        this.activity = activity;
        this.landing = landing;
        applyLook(activity);
        this.settings = new GlassSettings(activity);
        this.screens = new GlassScreens(activity, this);
        GlassIcons.register();
        for (UsageProvider provider : UsageProvider.values()) {
            registerIcon(activity, provider);
        }
        Map<String, ScreenMaker> makers = new LinkedHashMap<>();
        makers.put(CodexGlass.SETTINGS, env -> CodexGlass.settings(env, this));
        glasse = new GlasseHost(activity, landing != null
                ? env -> CodexGlass.page(env, this, landing)
                : env -> CodexGlass.dashboard(env, this), makers, superTouch::dispatch);
        if (landing != null) {
            shownPage = landing;
        }
    }

    static void applyLook(Context context) {
        GlassLook.apply(new GlassLook.Options(AppPreferences.getGlassTintLevel(context) / 100.0,
                AppPreferences.getGlassIosVersion(context)));
        CodexGlass.setDuoMode(AppPreferences.getGlassDuoMode(context));
        AppHaptics.apply(context);
    }

    private MainActivity main() {
        return (MainActivity) activity;
    }

    @SuppressWarnings("deprecation")
    static boolean redirect(AppCompatActivity from) {
        if (ExpressivePages.redirect(from)) {
            return true;
        }
        if (!AppPreferences.isLiquidGlassDesign(from)) {
            return false;
        }
        from.startActivity(new Intent(from, MainActivity.class)
                .putExtra(EXTRA_GLASS_INTENT, new Intent(from.getIntent()))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        from.finish();
        from.overridePendingTransition(0, 0);
        return true;
    }

    static GlassApp of(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Host) {
                return ((Host) context).glass();
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    void start(Bundle state) {
        glasse.start(true);
        loop = GlassLoop.of();
        snapshot = new GlassSnapshot(glasse.getView());
        CodexGlass.attach(glasse.getHost());
        FrameLayout fragments = new FrameLayout(activity);
        fragments.setId(R.id.glass_fragments);
        fragments.setVisibility(View.GONE);
        glasse.getView().addView(fragments, 0, new FrameLayout.LayoutParams(1, 1));
        applyTheme();
        OnBackPressedCallback back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (!glasse.onBackPressed()) {
                    setEnabled(false);
                    activity.getOnBackPressedDispatcher().onBackPressed();
                }
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, back);
        glasse.setOnBackActive(on -> {
            back.setEnabled(on);
            return kotlin.Unit.INSTANCE;
        });
        back.setEnabled(glasse.backActive());
        activity.getSharedPreferences("codex_meter_settings_v1", Context.MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(prefsListener);
        String page = state == null ? null : state.getString(STATE_PAGE);
        if (page != null && landing == null) {
            if (page.startsWith(GlassScreens.PREFIX)) {
                openPage(page, null);
            } else {
                openSettings(page, true);
            }
        }
        if (landing != null) {
            screens.opened(landing, activity.getIntent());
        }
    }

    void save(Bundle out) {
        if (CodexGlass.SETTINGS.equals(glasse.getHost().app)) {
            out.putString(STATE_PAGE, shownPage);
        }
    }

    void applyTheme() {
        glasse.setThemeMode(AppPreferences.getAppTheme(activity));
        changed();
    }

    void onResume() {
        if (loop != null) loop.claim();
        glasse.onResume();
        if (snapshot != null) snapshot.resumed();
        GlassScreens.Screen screen = screens.screen(shownPage);
        if (screen != null) {
            screen.resumed();
        }
        changed();
    }

    void onPause() {
        if (snapshot != null) snapshot.paused();
        glasse.onPause();
    }

    void onDestroy() {
        activity.getSharedPreferences("codex_meter_settings_v1", Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(prefsListener);
        ui.removeCallbacksAndMessages(null);
        screens.dispose();
        glasse.onDestroy();
        if (loop != null) loop.release();
        if (snapshot != null) snapshot.destroyed();
    }

    void onConfigurationChanged(android.content.res.Configuration config) {
        glasse.onConfigurationChanged(config);
    }

    boolean dispatchTouchEvent(MotionEvent ev) {
        return glasse.dispatchTouchEvent(ev);
    }


    boolean intercept(Intent intent) {
        if (intent == null || intent.getComponent() == null) {
            return false;
        }
        if (SettingsActivity.class.getName().equals(intent.getComponent().getClassName())) {
            if (landing != null) {
                return false;
            }
            openSettings(intent.getStringExtra(SettingsActivity.EXTRA_PAGE), false);
            return true;
        }
        String page = GlassScreens.pageFor(intent);
        if (page == null) {
            return false;
        }
        openPage(page, intent);
        return true;
    }

    @Override
    public void start(Intent intent) {
        if (!intercept(intent)) {
            activity.startActivity(intent);
        }
    }

    @Override
    public void post(Runnable action) {
        ui.post(action);
    }

    @Override
    public void openPage(String id, Intent intent) {
        screens.opened(id, intent);
        if (glasse.getHost().app != null || landing != null) {
            nav = new Nav(false, id);
        } else {
            nav = new Nav(true, id, true, false);
            glasse.getHost().open(CodexGlass.SETTINGS, false);
        }
        changed();
    }

    @Override
    public void pop() {
        nav = new Nav(false, null, false, true);
        changed();
    }

    /**
     * A glass-only page (Add meter, a provider's accounts) opens as itself: normalizePage only knows the preference
     * pages and sent these to the Settings root (Priority's Add meter opened plain Settings in 2.9.0-alpha.52).
     */
    static boolean isGlassPage(String page) {
        return page != null && page.startsWith(GlassScreens.PREFIX);
    }

    void openSettings(String page, boolean instant) {
        if (isGlassPage(page)) {
            openPage(page, null);
            return;
        }
        String id = SettingsActivity.normalizePage(page);
        if (CodexGlass.SETTINGS.equals(glasse.getHost().app)) {
            nav = new Nav(false, id);
        } else {
            nav = new Nav(true, id);
            glasse.getHost().open(CodexGlass.SETTINGS, instant);
        }
        changed();
    }

    void showDashboard() {
        if (landing == null && CodexGlass.SETTINGS.equals(glasse.getHost().app)) {
            glasse.getHost().close();
        }
    }

    boolean showsUpdate(boolean cardOnTab) {
        String app = glasse.getHost().app;
        if (app == null) {
            return landing == null && cardOnTab;
        }
        String page = shownPage;
        return CodexGlass.SETTINGS.equals(app) && ("updates".equals(page)
                || (GlassScreens.PREFIX + "update").equals(page));
    }

    // A single lifecycle callback can change the theme, provider, and navigation.
    // Notify both screens once with the final state, before returning to Android.
    void refreshTogether(Runnable updates) {
        boolean outer = batching;
        batching = true;
        try {
            updates.run();
        } finally {
            batching = outer;
        }
        if (!outer) changed();
    }

    @Override
    public void changed() {
        menuCache = null;
        if (batching) return;
        for (Runnable listener : listeners) {
            listener.run();
        }
    }

    private void changedSoon() {
        if (pending) {
            return;
        }
        pending = true;
        ui.post(() -> {
            pending = false;
            changed();
        });
    }

    void setRefreshing(boolean value) {
        if (refreshing != value) {
            refreshing = value;
            changed();
        }
    }

    void showDialog(GlassDialog value) {
        dialog = value;
        String app = glasse.getHost().app;
        dialogScreen = app != null ? app : landing != null ? CodexGlass.SETTINGS : CodexGlass.DASHBOARD;
        changed();
    }

    void closeDialog(GlassDialog value) {
        if (dialog == value) {
            dialog = null;
            changed();
        }
        changedSoon();
    }

    void showDialog(GlassModel.Dialog value) {
        model = value;
        String app = glasse.getHost().app;
        dialogScreen = app != null ? app : landing != null ? CodexGlass.SETTINGS : CodexGlass.DASHBOARD;
        changed();
    }

    void closeDialog(GlassModel.Dialog value) {
        if (model == value) {
            model = null;
            changed();
        }
    }

    @Override
    public GlassModel.Dialog dialog(String screen) {
        if (!screen.equals(dialogScreen)) {
            return null;
        }
        return dialog != null ? dialog.model() : model;
    }

    @Override
    public boolean settingsActive() {
        // openSettings and openPage always publish a fresh change with a pending nav.
        return landing != null || nav != null || CodexGlass.SETTINGS.equals(glasse.getHost().app);
    }

    @Override
    public Runnable subscribe(Runnable onChange) {
        listeners.add(onChange);
        return () -> listeners.remove(onChange);
    }

    @Override
    public List<GlassModel.Tab> tabs() {
        List<GlassModel.Tab> tabs = new ArrayList<>();
        if (main().priorityTabShown()) {
            tabs.add(new GlassModel.Tab(PriorityPage.TAB_ID, PriorityPage.TITLE, "flag"));
        }
        for (UsageProvider provider : ProviderPreferences.getEnabled(activity)) {
            tabs.add(new GlassModel.Tab(provider.id, provider.displayName, "provider_" + provider.id));
        }
        return tabs;
    }

    @Override
    public String selectedTab() {
        return main().onPriorityTab() ? PriorityPage.TAB_ID : main().glassProvider().id;
    }

    @Override
    public void selectTab(String id) {
        if (PriorityPage.TAB_ID.equals(id)) {
            main().selectPriority();
        } else {
            main().glassSelectProvider(UsageProvider.fromId(id));
        }
        if (BuildConfig.DEBUG) android.util.Log.i("GlassNavigation", "tab " + selectedTab());
    }

    @Override
    public GlassModel.Dashboard dashboard() {
        long start = android.os.SystemClock.uptimeMillis();
        boolean priority = main().onPriorityTab();
        GlassModel.Dashboard d = priority ? GlassCards.priorityPage(main())
                : GlassCards.build(main(), main().glassProvider());
        if (BuildConfig.DEBUG) {
            int dismissible = 0;
            for (GlassModel.Card c : d.cards) {
                for (Runnable r : c.statDismiss) {
                    dismissible += r != null ? 1 : 0;
                }
            }
            android.util.Log.i("GlassBuild", (priority ? "priority" : "provider") + " page built in "
                    + (android.os.SystemClock.uptimeMillis() - start) + " ms, " + d.cards.size() + " cards, "
                    + dismissible + " dismissible rows");
        }
        return d;
    }

    @Override
    public boolean refreshing() {
        return refreshing;
    }

    @Override
    public void refresh() {
        android.util.Log.i("CodexGlass", "pull to refresh");
        main().glassRefresh();
    }

    private List<MenuEntry> menuCache;
    private String menuCacheTab;

    @Override
    public List<MenuEntry> menu() {
        String tab = selectedTab();
        if (menuCache != null && tab.equals(menuCacheTab)) {
            return menuCache;
        }
        menuCacheTab = tab;
        menuCache = buildMenu();
        return menuCache;
    }

    private List<MenuEntry> buildMenu() {
        List<MenuEntry> menu = new ArrayList<>();
        if (!main().onPriorityTab()) {
            UsageProvider provider = main().glassProvider();
            List<ProviderAccountSlots.Account> list = AccountSwitcher.cached(activity, provider, this::changed);
            if (!list.isEmpty()) {
                MenuEntry accounts = new MenuEntry("Accounts", "personCircle", false,
                        () -> openSettings(GlassScreens.PREFIX + "provider:" + provider.id, false));
                accounts.menu = AccountSwitcher.glassMenu(main(), provider, list,
                        () -> openSettings(GlassScreens.PREFIX + "provider:" + provider.id, false));
                menu.add(accounts);
            }
        }
        menu.add(new MenuEntry("Settings", "gearshape", false, () -> {
            DiagnosticLog.info(activity, "user", "settings_opened");
            openSettings("root", false);
            if (BuildConfig.DEBUG) android.util.Log.i("GlassNavigation", "menu settings");
        }));
        return menu;
    }

    @Override
    public GlassModel.Section editSections() {
        return DashboardEdit.sections(main());
    }

    @Override
    public GlassModel.Page page(String id) {
        if (id != null && id.startsWith(GlassScreens.PREFIX)) {
            return screens.page(id);
        }
        return settings.page(id);
    }

    @Override
    public void toggle(String page, String key, boolean on) {
        settings.toggle(page, key, on);
        changed();
        changedSoon();
    }

    @Override
    public void choose(String page, String key, int index) {
        settings.choose(page, key, index);
        changed();
        changedSoon();
    }

    @Override
    public void press(String page, String key) {
        settings.press(page, key);
        changed();
        changedSoon();
    }

    @Override
    public void closeSettings() {
        if (landing != null) {
            activity.finish();
        } else {
            glasse.getHost().close();
        }
    }

    @Override
    public Nav takeNav() {
        Nav out = nav;
        nav = null;
        return out;
    }

    @Override
    public void shown(String page) {
        shownPage = page;
        // Never log page arguments (for example a connected agent's ID).
        if (BuildConfig.DEBUG && page != null && page.matches("(x:)?[a-z_]+")) {
            android.util.Log.i("GlassNavigation", "page " + page);
        }
        GlassScreens.Screen screen = screens.screen(page);
        if (screen != null) {
            screen.shown();
        }
    }

    static void applyGrokLogo(Context context, String logo) {
        ProviderPreferences.setGrokLogo(context, logo);
        for (UsageProvider member : ProviderFamily.family(UsageProvider.GROK_BUILD)) {
            registerIcon(context, member);
        }
        Context app = context.getApplicationContext();
        MainActivity.housekeeping(() -> WidgetRenderer.updateAll(app));
    }

    private static void registerIcon(Context context, UsageProvider provider) {
        StringBuilder d = new StringBuilder();
        try (XmlResourceParser xml = context.getResources().getXml(ProvidersActivity.iconRes(provider))) {
            int event;
            while ((event = xml.next()) != XmlResourceParser.END_DOCUMENT) {
                if (event == XmlResourceParser.START_TAG && "path".equals(xml.getName())) {
                    String path = xml.getAttributeValue("http://schemas.android.com/apk/res/android",
                            "pathData");
                    if (path != null) {
                        d.append(path).append(' ');
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (d.length() > 0) {
            GlassIcons.provider(provider.id, d.toString().trim());
        }
    }
}
