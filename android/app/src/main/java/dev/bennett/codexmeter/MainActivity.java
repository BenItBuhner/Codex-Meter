package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import androidx.appcompat.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import dev.bennett.codexmeter.wear.PhoneWearSync;
import dev.oneuiproject.oneui.widget.BottomTabLayout;

/* JADX INFO: loaded from: classes.dex */
public final class MainActivity extends AppCompatActivity implements GlassApp.Host {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    private static final int MENU_SETTINGS = 8101;
    private static final int MENU_REORDER = 8102;
    private static final int MENU_ACCOUNTS = 8103;
    /** {@link UsageProvider#id} of the tab to open, e.g. from a Claude Code widget. */
    public static final String EXTRA_PROVIDER = "provider";
    /** With {@code start_sign_in}: which provider to sign in to (Settings → Providers). */
    public static final String EXTRA_SIGN_IN_PROVIDER = "sign_in_provider";
    private String appliedTheme;
    private boolean appliedMaterialYou;
    private LinearLayout content;
    private SwipeRefreshLayout swipeRefresh;
    private boolean dark;
    private boolean receiverRegistered;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    /** Background lookups (status pages, model catalogs, speed) so they never hold up a usage refresh. */
    private final ExecutorService lookups = Executors.newSingleThreadExecutor();
    /** Which providers have an on-screen refresh running; the spinner follows the shown tab's. */
    private final RefreshTracker refreshes = new RefreshTracker();
    private final android.os.Handler statusHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable statusTick = this::checkProviderStatus;
    private String lastLaunchedAuthUrl = "";
    private boolean launchSignInRequested;
    private UsageProvider launchSignInProvider = UsageProvider.CODEX;
    /** Provider whose usage the dashboard shows; switched from the One UI bottom tabs. */
    private UsageProvider provider = UsageProvider.DEFAULT;
    /**
     * The Priority tab is showing instead of {@link #provider}'s dashboard. Only true while the tab
     * is turned on (Settings); {@link #provider} keeps the last provider for when it is left.
     */
    private boolean onPriority;
    private BottomTabLayout providerTabs;
    /** Menu slots in {@code res/menu/provider_tabs.xml}, filled in tab order. */
    private static final int[] TAB_SLOTS = {
            R.id.provider_tab_0, R.id.provider_tab_1, R.id.provider_tab_2, R.id.provider_tab_3,
            R.id.provider_tab_4, R.id.provider_tab_5, R.id.provider_tab_6, R.id.provider_tab_7,
            R.id.provider_tab_8, R.id.provider_tab_9, R.id.provider_tab_10, R.id.provider_tab_11,
            R.id.provider_tab_12, R.id.provider_tab_13, R.id.provider_tab_14,
            R.id.provider_tab_15, R.id.provider_tab_16, R.id.provider_tab_17,
            R.id.provider_tab_18, R.id.provider_tab_19, R.id.provider_tab_20,
            R.id.provider_tab_21, R.id.provider_tab_22, R.id.provider_tab_23,
            R.id.provider_tab_24};
    /** Providers currently shown in the tab slots, in order. */
    private List<UsageProvider> tabProviders = new ArrayList<>();
    /** Slot 0 holds the Priority tab, ahead of the providers. */
    private boolean tabPriority;
    /** Slots still in the tab menu; the layout inflates all of them. */
    private int menuSlots = TAB_SLOTS.length;
    private Ui.Header header;
    /** One UI 9 and Liquid Glass designs: a floating tab bar instead of the stock tabs. */
    private ProviderBar oneUi9Bar;
    /** The Liquid Glass design: Glassé's screens in place of the One UI views; null otherwise. */
    private GlassApp glass;
    /** The Material 3 Expressive dashboard, when that design is chosen. */
    private ExpressiveDashboard expressive;
    private final BroadcastReceiver authReceiver = new BroadcastReceiver() { // from class: dev.bennett.codexmeter.MainActivity.1
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            String action = intent == null ? null : intent.getAction();
            if (AppConstants.ACTION_OAUTH_READY.equals(action)) {
                String stringExtra = intent.getStringExtra(AppConstants.EXTRA_AUTH_URL);
                if (stringExtra != null && !stringExtra.isEmpty()) {
                    MainActivity.this.openAuthUrl(stringExtra);
                    return;
                }
                return;
            }
            if (AppConstants.ACTION_OAUTH_RESULT.equals(action)) {
                boolean booleanExtra = intent.getBooleanExtra(AppConstants.EXTRA_SUCCESS, false);
                String message = intent.getStringExtra(AppConstants.EXTRA_MESSAGE);
                MainActivity mainActivity = MainActivity.this;
                if (message == null) {
                    message = booleanExtra ? "Signed in." : "Sign-in failed.";
                }
                Toast.makeText(mainActivity, message, Toast.LENGTH_LONG).show();
                PhoneWearSync.pushAll(MainActivity.this);
                MainActivity.this.rebuild();
                return;
            }
            if (AppConstants.ACTION_USAGE_UPDATED.equals(action) || AppConstants.ACTION_RESET_CREDITS_UPDATED.equals(action)) {
                MainActivity.this.rebuild();
                return;
            }
            if (AppConstants.ACTION_RELEASES_UPDATED.equals(action)) {
                MainActivity.this.rebuild();
            }
        }
    };

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        this.appliedTheme = AppPreferences.getAppTheme(this);
        this.appliedMaterialYou = AppPreferences.isMaterialYouEnabled(this);
        boolean expressiveDesign = AppPreferences.isMaterialExpressiveDesign(this);
        if (expressiveDesign) {
            ExpressiveDashboard.applyTheme(this);
        } else {
            Ui.applySelectedTheme(this);
        }
        super.onCreate(bundle);
        Context wearApp = getApplicationContext();
        housekeeping(() -> PhoneWearSync.pushAll(wearApp));
        if (routeToOnboarding(getIntent())) {
            return;
        }
        if (bundle == null) {
            WhatsNewActivity.showOnce(this);
        }
        this.dark = Ui.isDark(this);
        if (AppPreferences.isLiquidGlassDesign(this)) {
            this.glass = new GlassApp(this, super::dispatchTouchEvent);
            this.glass.start(bundle);
            this.provider = ProviderPreferences.getSelected(this);
            this.onPriority = PriorityPrefs.isViewEnabled(this) && PriorityPrefs.isTabSelected(this);
            applyEnabledProviders();
            handleLaunchIntent(getIntent());
            rebuild();
            startupHousekeeping();
            return;
        }
        if (expressiveDesign) {
            this.expressive = new ExpressiveDashboard(this, this.dark);
            this.provider = ProviderPreferences.getSelected(this);
            this.onPriority = PriorityPrefs.isViewEnabled(this) && PriorityPrefs.isTabSelected(this);
            applyEnabledProviders();
            handleLaunchIntent(getIntent());
            rebuild();
            startupHousekeeping();
            return;
        }
        Ui.Page page = Ui.installPage(this, "Codex Meter", false,
                R.layout.activity_main_dashboard);
        this.content = page.content;
        this.header = page.header;
        if (page.oneUi9 != null) {
            this.oneUi9Bar = new OneUi9ProviderBar(page.oneUi9, this::selectProvider, this::selectPriority);
        }
        this.provider = ProviderPreferences.getSelected(this);
        this.onPriority = PriorityPrefs.isViewEnabled(this) && PriorityPrefs.isTabSelected(this);
        setUpProviderTabs();
        this.swipeRefresh = findViewById(R.id.dashboard_refresh);
        int refreshAccent = Ui.accent(this, this.dark);
        // OneUI's four-dot SwipeRefresh drawable indexes two palette entries while drawing.
        this.swipeRefresh.setColorSchemeColors(refreshAccent, refreshAccent);
        this.swipeRefresh.setProgressBackgroundColorSchemeColor(Ui.cardColor(this, this.dark));
        this.swipeRefresh.setOnRefreshListener(this::refreshFromPull);
        handleLaunchIntent(getIntent());
        rebuild();
        startupHousekeeping();
    }

    /**
     * JobScheduler, AppWidgetManager, Keystore and Wear calls are IPCs that took tens to hundreds
     * of milliseconds each on the main thread, at launch and every time the app went to the
     * background. They run in order on one background thread instead.
     */
    private static final java.util.concurrent.ExecutorService HOUSEKEEPING =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "housekeeping");
                t.setDaemon(true);
                return t;
            });

    static void housekeeping(Runnable work) {
        HOUSEKEEPING.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                android.util.Log.w("CodexMeter", "housekeeping failed", e);
            }
        });
    }

    private void startupHousekeeping() {
        Context app = getApplicationContext();
        housekeeping(() -> {
            WidgetUpgradeRepair.runIfNeeded(app);
            RefreshScheduler.schedulePeriodic(app);
            ReleaseUpdateScheduler.ensureScheduled(app);
            AppSessionHealth.check(app);
        });
    }

    // The bar's three buttons (Edit, Accounts, Settings) always fit, as in the other designs.
    @SuppressLint("AlwaysShowAction")
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_REORDER, 0, "Edit dashboard")
                .setIcon(R.drawable.ic_oui_edit_outline)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        // The account switcher, beside Settings: shown on a signed-in provider's tab
        menu.add(Menu.NONE, MENU_ACCOUNTS, 1, "Accounts")
                .setIcon(R.drawable.ic_oui_contact_outline)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(Menu.NONE, MENU_SETTINGS, 2, "Settings")
                .setIcon(R.drawable.ic_oui_settings_outline)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem edit = menu.findItem(MENU_REORDER);
        if (edit != null) {
            // Priority's Edit chooses and orders its sections, like Liquid Glass's Edit mode
            edit.setTitle(this.onPriority ? "Edit Priority" : "Edit dashboard");
        }
        MenuItem accounts = menu.findItem(MENU_ACCOUNTS);
        if (accounts != null) {
            accounts.setVisible(!this.onPriority && this.provider != null
                    && ProviderAccounts.isSignedIn(this, this.provider));
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_SETTINGS) {
            DiagnosticLog.info(this, "user", "settings_opened");
            Ui.startSecondaryActivity(this, SettingsActivity.class);
            return true;
        }
        if (item.getItemId() == MENU_ACCOUNTS) {
            View anchor = findViewById(MENU_ACCOUNTS);
            UsageProvider shown = this.provider;
            AccountSwitcher.showPopup(this, anchor != null ? anchor : getWindow().getDecorView(), shown,
                    () -> openProviderAccounts(shown));
            return true;
        }
        if (item.getItemId() == MENU_REORDER) {
            if (this.onPriority) {
                DiagnosticLog.info(this, "user", "priority_editor_opened");
                Ui.startSecondaryActivity(this, DashboardReorderActivity.priority(this, PriorityPage.build(this)));
                return true;
            }
            DiagnosticLog.info(this, "user", "dashboard_editor_opened");
            Ui.startSecondaryActivity(this, new Intent(this, DashboardReorderActivity.class)
                    .putExtra(DashboardReorderActivity.EXTRA_PROVIDER, this.provider.id));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override // android.app.Activity
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (routeToOnboarding(intent)) {
            return;
        }
        handleLaunchIntent(intent);
        rebuild();
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        UpdateNotificationManager.screenResumed(this, this::showsUpdateCard);
        Context health = getApplicationContext();
        housekeeping(() -> AppSessionHealth.check(health));
        refreshModelSpeed();
        refreshModelDiscovery();
        checkProviderStatus();
        UsageRefillAlerts.askForPermissionIfNeeded(this);
        if (this.glass != null) {
            this.glass.onResume();
            this.glass.applyTheme();
            applyEnabledProviders();
            handleLaunchIntent(getIntent());
            rebuild();
            return;
        }
        String appTheme = AppPreferences.getAppTheme(this);
        boolean zIsDark = Ui.isDark(this);
        boolean materialYou = AppPreferences.isMaterialYouEnabled(this);
        if (!appTheme.equals(this.appliedTheme) || zIsDark != this.dark
                || materialYou != this.appliedMaterialYou) {
            recreate();
        } else {
            applyEnabledProviders();
            handleLaunchIntent(getIntent());
            rebuild();
        }
    }

    @Override // android.app.Activity
    @SuppressLint({"UnspecifiedRegisterReceiverFlag"})
    protected void onStart() {
        super.onStart();
        RefreshEngagement.onForeground(this);
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(AppConstants.ACTION_OAUTH_READY);
        intentFilter.addAction(AppConstants.ACTION_OAUTH_RESULT);
        intentFilter.addAction(AppConstants.ACTION_USAGE_UPDATED);
        intentFilter.addAction(AppConstants.ACTION_RESET_CREDITS_UPDATED);
        intentFilter.addAction(AppConstants.ACTION_RELEASES_UPDATED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(this.authReceiver, intentFilter, "dev.bennett.codexmeter.permission.INTERNAL", null, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(this.authReceiver, intentFilter, "dev.bennett.codexmeter.permission.INTERNAL", null);
            }
            this.receiverRegistered = true;
        } catch (RuntimeException e) {
            this.receiverRegistered = false;
            AppPreferences.setSchedulerError(this, "App update receiver: " + safeMessage(e));
        }
        rebuild();
        if (this.launchSignInRequested) {
            this.launchSignInRequested = false;
            startOrContinueSignIn(this.launchSignInProvider);
        }
        refreshSelectedProviderIfStale();
        if (SecureTokenStore.isSignedIn(this)) {
            if (ProviderPreferences.getPendingSignIn(this) == UsageProvider.CODEX) {
                AppPreferences.setOAuthPending(this, false, "");
            }
            UsageSnapshot usageSnapshotLoadSnapshot = AppPreferences.loadSnapshot(this);
            if (AppPreferences.getRefreshOnLaunch(this)
                    && (usageSnapshotLoadSnapshot == null || System.currentTimeMillis() - usageSnapshotLoadSnapshot.fetchedAtMillis > 300000)) {
                RefreshScheduler.scheduleImmediate(this);
            }
        }
    }

    @Override // android.app.Activity
    protected void onStop() {
        RefreshEngagement.onBackground(this);
        if (AppPreferences.getAutomaticRefresh(this)) {
            Context app = getApplicationContext();
            housekeeping(() -> RefreshScheduler.schedulePeriodic(app));
        }
        if (this.receiverRegistered) {
            try {
                unregisterReceiver(this.authReceiver);
            } catch (IllegalArgumentException alreadyUnregistered) {
                // Nothing to undo.
            }
            this.receiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onPause() {
        UpdateNotificationManager.screenPaused(this);
        this.statusHandler.removeCallbacks(this.statusTick);
        if (this.glass != null) {
            this.glass.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (this.glass != null) {
            this.glass.save(out);
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (this.glass != null) {
            this.glass.onConfigurationChanged(config);
        }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        return this.glass != null ? this.glass.dispatchTouchEvent(ev) : super.dispatchTouchEvent(ev);
    }

    /** Liquid Glass: Settings opens as the glass Settings screen, not the One UI activity. */
    @Override
    @SuppressWarnings("deprecation")
    public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
        if (this.glass != null && this.glass.intercept(intent)) {
            return;
        }
        super.startActivityForResult(intent, requestCode, options);
    }

    /**
     * Liquid Glass draws its own theme, so a theme change (Settings › Appearance) redraws the
     * glass screens instead of rebuilding the activity.
     */
    @Override
    public void recreate() {
        if (this.glass != null) {
            this.glass.applyTheme();
            return;
        }
        super.recreate();
    }

    @Override
    public GlassApp glass() {
        return this.glass;
    }

    UsageProvider glassProvider() {
        return this.provider;
    }

    void glassSelectProvider(UsageProvider selected) {
        if (ProviderPreferences.getEnabled(this).contains(selected)) {
            selectProvider(selected);
        }
    }

    /** True while the Priority tab is showing. */
    boolean onPriorityTab() {
        return this.onPriority;
    }

    /**
     * The update card lives on the Priority page. Only with no Priority tab (turned off, or no
     * provider to cover) does it show on the provider dashboards instead, so it is never lost.
     */
    boolean updateCardOnDashboard() {
        return !priorityTabShown();
    }

    /** Whether the tab on screen carries the update card (see {@link #updateCardOnDashboard}). */
    private boolean showsUpdateCard() {
        boolean onTab = this.onPriority || updateCardOnDashboard();
        return this.glass != null ? this.glass.showsUpdate(onTab) : onTab;
    }

    /** The Priority tab is in the bar: turned on, and at least one provider to cover. */
    boolean priorityTabShown() {
        return PriorityPrefs.isViewEnabled(this) && !ProviderPreferences.getEnabled(this).isEmpty();
    }

    void glassRefresh() {
        refreshFromPull();
    }

    /** Shows the spinner exactly while the selected tab's provider has a refresh running. */
    private void showRefreshing() {
        long now = System.currentTimeMillis();
        setRefreshing(this.onPriority ? this.refreshes.anyRunning(now) : this.refreshes.running(this.provider.id, now));
    }

    private boolean alive() {
        return !isFinishing() && !isDestroyed();
    }

    private void setRefreshing(boolean refreshing) {
        if (this.swipeRefresh != null) {
            this.swipeRefresh.setRefreshing(refreshing);
        }
        if (this.glass != null) {
            this.glass.setRefreshing(refreshing);
        }
        if (this.expressive != null) {
            this.expressive.setRefreshing(refreshing);
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.glass != null) {
            this.glass.onDestroy();
        }
        this.executor.shutdownNow();
        this.lookups.shutdownNow();
        super.onDestroy();
    }

    private void handleLaunchIntent(Intent intent) {
        String glassPage = intent == null ? null : intent.getStringExtra(GlassApp.EXTRA_SETTINGS_PAGE);
        if (glassPage != null) {
            intent.removeExtra(GlassApp.EXTRA_SETTINGS_PAGE);
            if (this.glass != null) {
                this.glass.openSettings(glassPage, true);
            }
        }
        Intent glassIntent = Ui.intentExtra(intent, GlassApp.EXTRA_GLASS_INTENT);
        if (glassIntent != null) {
            intent.removeExtra(GlassApp.EXTRA_GLASS_INTENT);
            if (this.glass != null) {
                this.glass.intercept(glassIntent);
            }
        }
        String requestedProvider = intent == null ? null
                : intent.getStringExtra(EXTRA_PROVIDER);
        if (requestedProvider != null) {
            intent.removeExtra(EXTRA_PROVIDER);
            UsageProvider requested = UsageProvider.fromId(requestedProvider);
            if (this.glass != null) {
                // A tap that names a provider (the live notification) lands on its dashboard,
                // not on a glass Settings page left open.
                this.glass.showDashboard();
            }
            if ((requested != this.provider || this.onPriority)
                    && ProviderPreferences.getEnabled(this).contains(requested)) {
                this.provider = requested;
                setPriority(false);
                ProviderPreferences.setSelected(this, requested);
                if (this.providerTabs != null) {
                    this.providerTabs.setSelectedItem(tabId(requested));
                }
                if (this.oneUi9Bar != null) {
                    this.oneUi9Bar.update(ProviderPreferences.getEnabled(this), requested, priorityTabShown(), false);
                }
            }
        }
        if (intent != null && intent.getBooleanExtra("start_sign_in", false)) {
            this.launchSignInRequested = true;
            this.launchSignInProvider = UsageProvider.fromId(
                    intent.getStringExtra(EXTRA_SIGN_IN_PROVIDER));
            intent.removeExtra("start_sign_in");
            intent.removeExtra(EXTRA_SIGN_IN_PROVIDER);
        }
        Uri data = intent == null ? null : intent.getData();
        if (data != null && "codexmeter".equals(data.getScheme()) && "auth".equals(data.getHost())) {
            if (SecureTokenStore.isSignedIn(this)) {
                AppPreferences.setOAuthPending(this, false, "");
                RefreshScheduler.scheduleImmediate(this);
            }
            intent.setData(null);
        }
    }

    private boolean routeToOnboarding(Intent intent) {
        boolean oauthReturn = isOAuthReturnIntent(intent);
        boolean anySignedIn = false;
        for (UsageProvider candidate : UsageProvider.values()) {
            anySignedIn |= SecureTokenStore.isSignedIn(this, candidate);
        }
        int action = OnboardingFlow.launchAction(
                AppPreferences.isOnboardingComplete(this),
                anySignedIn,
                oauthReturn,
                AppPreferences.getOnboardingStep(this) > OnboardingFlow.STEP_WELCOME);
        if (action == OnboardingFlow.LAUNCH_MAIN_AND_COMPLETE) {
            // Existing signed-in installs predate onboarding and should not be interrupted.
            AppPreferences.completeOnboarding(this);
            return false;
        }
        if (action != OnboardingFlow.LAUNCH_ONBOARDING) {
            return false;
        }
        if (oauthReturn) {
            if (SecureTokenStore.isSignedIn(this)) {
                AppPreferences.setOAuthPending(this, false, "");
            }
            intent.setData(null);
        }
        // A new install starts on the design that suits the device; onboarding says so.
        AppPreferences.applyFirstRunDesignSuggestion(this);
        startActivity(new Intent(this, OnboardingActivity.class)
                .putExtra(OnboardingActivity.EXTRA_AUTH_RETURN, oauthReturn)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
        return true;
    }

    private static boolean isOAuthReturnIntent(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        return data != null
                && "codexmeter".equals(data.getScheme())
                && "auth".equals(data.getHost())
                && data.getPath() != null
                && data.getPath().startsWith("/complete");
    }

    private void setUpProviderTabs() {
        this.providerTabs = findViewById(R.id.provider_tabs);
        if (this.providerTabs == null) {
            return;
        }
        applyEnabledProviders();
        this.providerTabs.setOnMenuItemClickListener(this::onProviderTabClicked);
    }

    /** Tabs and the "More" grid both land here. */
    private boolean onProviderTabClicked(MenuItem item) {
        if (this.tabPriority && item.getItemId() == TAB_SLOTS[0]) {
            selectPriority();
            if (this.providerTabs != null) {
                this.providerTabs.setSelectedItem(item.getItemId());
            }
            return true;
        }
        UsageProvider selected = providerForTab(item.getItemId());
        if (selected != null) {
            selectProvider(selected);
            if (this.providerTabs != null) {
                this.providerTabs.setSelectedItem(item.getItemId());
            }
        }
        return true;
    }

    /**
     * Fills the tab slots with the Priority tab (when it is on) and the providers turned on in
     * Settings → Providers, in the order chosen there, and hides the tabs entirely when there is
     * only one. A tab turned off while selected falls back to the first provider still on.
     *
     * <p>Up to four tabs show side by side. With five or more, One UI's BottomTabLayout keeps
     * the first three as tabs and moves the rest into its stock "More" grid
     * ({@link ProviderTabs}). It counts hidden menu items when deciding, so unused slots are
     * removed from the menu, and the menu is re-inflated when the set of tabs changes.
     */
    private void applyEnabledProviders() {
        List<UsageProvider> enabled = ProviderPreferences.getEnabled(this);
        UsageProvider visible = UsageProvider.visibleSelection(this.provider, enabled);
        if (visible != this.provider) {
            this.provider = visible;
            ProviderPreferences.setSelected(this, visible);
        }
        boolean withPriority = priorityTabShown();
        if (this.onPriority && !withPriority) {
            // The tab was turned off while it was showing: back to the provider it came from.
            setPriority(false);
        }
        if (this.oneUi9Bar != null) {
            this.oneUi9Bar.update(enabled, this.provider, withPriority, this.onPriority);
            return;
        }
        if (this.providerTabs == null) {
            return;
        }
        if (!enabled.equals(this.tabProviders) || withPriority != this.tabPriority) {
            this.tabProviders = new ArrayList<>(enabled);
            this.tabPriority = withPriority;
            int offset = withPriority ? 1 : 0;
            int needed = Math.min(enabled.size() + offset, TAB_SLOTS.length);
            if (this.menuSlots < needed) {
                // Removed slots can't come back one by one, so start from a full menu again.
                for (int slot = 0; slot < this.menuSlots; slot++) {
                    this.providerTabs.removeMenuItem(TAB_SLOTS[slot]);
                }
                this.providerTabs.inflateMenu(R.menu.provider_tabs, this::onProviderTabClicked);
                this.menuSlots = TAB_SLOTS.length;
            }
            for (int slot = 0; slot < needed; slot++) {
                MenuItem item = this.providerTabs.findMenuItem(TAB_SLOTS[slot]);
                if (slot < offset) {
                    item.setTitle(PriorityPage.TITLE);
                    item.setIcon(R.drawable.ic_priority);
                    continue;
                }
                UsageProvider tabProvider = enabled.get(slot - offset);
                item.setTitle(tabProvider.displayName);
                item.setIcon(ProvidersActivity.iconRes(tabProvider));
            }
            for (int slot = this.menuSlots - 1; slot >= needed; slot--) {
                this.providerTabs.removeMenuItem(TAB_SLOTS[slot]);
            }
            this.menuSlots = needed;
        }
        clearStaleMoreTabTouch();
        this.providerTabs.setSelectedItem(this.onPriority ? TAB_SLOTS[0] : tabId(this.provider));
        this.providerTabs.setVisibility(ProviderTabs.showsBar(enabled.size() + (withPriority ? 1 : 0))
                ? View.VISIBLE : View.GONE);
    }

    /**
     * Stops an ordinary tab from opening the "More" grid. One UI's BottomTabLayout puts a touch
     * listener on its "More" tab, and TabLayout reuses tab views without clearing it, so after the
     * menu shrinks to four tabs or fewer a provider's tab could inherit that listener. Tapping it
     * then opened a "More" grid with nothing in it, which crashed.
     */
    private void clearStaleMoreTabTouch() {
        for (int i = 0; i < this.providerTabs.getTabCount(); i++) {
            com.google.android.material.tabs.TabLayout.Tab tab = this.providerTabs.getTabAt(i);
            if (tab != null && this.providerTabs.findMenuItem(tab.getId()) != null) {
                tab.view.setOnTouchListener(null);
            }
        }
    }

    /** Tab slot showing {@code provider}; slots follow the order from Settings → Providers. */
    private int tabId(UsageProvider provider) {
        int index = this.tabProviders.indexOf(provider) + (this.tabPriority ? 1 : 0);
        return TAB_SLOTS[Math.max(0, Math.min(index, TAB_SLOTS.length - 1))];
    }

    private UsageProvider providerForTab(int itemId) {
        int offset = this.tabPriority ? 1 : 0;
        for (int slot = offset; slot < TAB_SLOTS.length && slot - offset < this.tabProviders.size(); slot++) {
            if (TAB_SLOTS[slot] == itemId) {
                return this.tabProviders.get(slot - offset);
            }
        }
        return null;
    }

    private void selectProvider(UsageProvider selected) {
        if (selected == this.provider && !this.onPriority) {
            return;
        }
        DiagnosticLog.info(this, "user", "provider_selected", "provider", selected.id);
        this.provider = selected;
        ProviderPreferences.setSelected(this, selected);
        setPriority(false);
        // the account switcher shows only on a signed-in provider's tab
        invalidateOptionsMenu();
        showRefreshing();
        rebuild();
        refreshSelectedProviderIfStale();
        refreshModelSpeed();
        checkProviderStatus();
    }

    /** Shows the Priority tab (from any design's bar). */
    void selectPriority() {
        if (this.onPriority || !priorityTabShown()) {
            return;
        }
        DiagnosticLog.info(this, "user", "priority_selected");
        setPriority(true);
        showRefreshing();
        rebuild();
        refreshSelectedProviderIfStale();
        checkProviderStatus();
    }

    private void setPriority(boolean on) {
        if (this.onPriority != on) {
            this.onPriority = on;
            PriorityPrefs.setTabSelected(this, on);
            invalidateOptionsMenu();
        }
    }

    /**
     * Claude usage is never fetched in the background (its usage route rate-limits hard), so the
     * tab refreshes itself when opened with data older than a few minutes.
     */
    private void refreshSelectedProviderIfStale() {
        if (!this.onPriority) {
            refreshIfStale(this.provider);
            return;
        }
        // The Priority tab covers every signed-in provider, so each one's own rule applies.
        for (UsageProvider p : ProviderPreferences.getEnabled(this)) {
            refreshIfStale(p);
        }
    }

    /** Manage accounts: the provider's page in Settings (its accounts, Add account, Sign out). */
    void openProviderAccounts(UsageProvider target) {
        DiagnosticLog.info(this, "user", "manage_accounts_opened", "provider", target.id);
        if (this.glass != null) {
            this.glass.openSettings(GlassScreens.PREFIX + "provider:" + target.id, false);
            return;
        }
        Ui.startSecondaryActivity(this, ProviderAccountsActivity.intent(this, target));
    }

    /**
     * Another account of {@code switched} is showing (the account switcher): redraw with its saved
     * numbers, then refresh them if they're old.
     */
    void onAccountSwitched(UsageProvider switched) {
        invalidateOptionsMenu();
        rebuild();
        refreshIfStale(switched);
    }

    private void refreshIfStale(UsageProvider target) {
        if (!SecureTokenStore.isSignedIn(this, target) || !AppPreferences.getRefreshOnLaunch(this)) {
            return;
        }
        if (target == UsageProvider.CLAUDE_CODE ? ClaudeUsageApi.isStale(this)
                : target == UsageProvider.CURSOR ? CursorUsageApi.isStale(this)
                : ProviderUsageApi.handles(target) && ProviderUsageApi.isStale(this, target)) {
            refreshProvider(target, "tab");
        }
    }

    /** The large title names the selected provider ("Codex", "Cursor"), matching iOS. */
    private void applyProviderTitle() {
        if (this.header == null) {
            return;
        }
        String title = this.onPriority ? PriorityPage.TITLE : this.provider.displayName;
        CharSequence current = this.header.getTitle();
        if (current == null || !title.contentEquals(current)) {
            this.header.setTitle(title);
        }
    }

    public void rebuild() {
        if (this.glass != null) {
            this.glass.changed();
            return;
        }
        if (this.expressive != null) {
            this.expressive.render(this.provider, ProviderPreferences.getEnabled(this));
            return;
        }
        applyProviderTitle();
        if (this.content != null && this.onPriority) {
            this.content.removeAllViews();
            buildPriorityPage();
            return;
        }
        if (this.content != null && this.provider != UsageProvider.CODEX) {
            this.content.removeAllViews();
            buildProviderDashboard(this.provider);
            return;
        }
        if (this.content != null) {
            this.content.removeAllViews();
            GitHubRelease update = updateCardOnDashboard()
                    ? UpdatePreferences.availableUpdate(this) : null;
            if (update != null) {
                this.content.addView(buildUpdateCard(update));
                Ui.addSpacer(this.content, 20);
            }
            addStatusCard(UsageProvider.CODEX);
            if (DemoMode.isOn(this, UsageProvider.CODEX)) addDemoNotice();
            LinearLayout dashboard = buildUsageDashboard();
            if (dashboard.getChildCount() > 0) {
                this.content.addView(dashboard);
                Ui.addSpacer(this.content, 20);
            }
            boolean signedIn = SecureTokenStore.isSignedIn(this);
            if (!signedIn) {
                Button signIn = Ui.nativePrimaryButton(this,
                        ProviderPreferences.isSignInPending(this, UsageProvider.CODEX)
                                ? "Continue sign-in" : "Sign in with ChatGPT");
                signIn.setOnClickListener(view -> startOrContinueSignIn());
                this.content.addView(signIn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60)));
                addExploreDemoButton(UsageProvider.CODEX);
                Ui.addSpacer(this.content, 20);
            }
            if (signedIn && dashboard.getChildCount() == 0) {
                TextView empty = Ui.text(this,
                        "No dashboard items are available. Refresh usage or choose items in "
                                + "Settings → Dashboard → Edit dashboard.",
                        14.0f, Ui.secondaryText(this.dark));
                empty.setGravity(Gravity.CENTER);
                this.content.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            }
        }
    }

    /**
     * Fetches the newest models' public OpenRouter speed for every signed-in provider when due, so
     * the Priority tab can warn about a significant slowdown; redraws only when Priority shows.
     */
    void refreshModelSpeed() {
        if (this.lookups.isShutdown()) {
            return;
        }
        List<UsageProvider> targets = new ArrayList<>();
        for (UsageProvider p : ProviderPreferences.getEnabled(this)) {
            if (ModelSpeedStore.isVisible(this, p) && SecureTokenStore.isSignedIn(this, p)) {
                targets.add(p);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        Context app = getApplicationContext();
        try {
            this.lookups.execute(() -> {
                boolean changed = false;
                for (UsageProvider p : targets) {
                    changed |= ModelSpeedStore.refreshIfDue(app, p);
                }
                if (changed) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed() && onPriorityTab()) {
                            rebuild();
                        }
                    });
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Closing.
        }
    }

    /** Checks the public model catalogs on their own clock (at most every 30 minutes on open). */
    void refreshModelDiscovery() {
        if (this.lookups.isShutdown()) {
            return;
        }
        Context app = getApplicationContext();
        try {
            this.lookups.execute(() -> {
                if (ModelDiscoveryStore.refreshIfDue(app, true)) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            rebuild();
                        }
                    });
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Closing.
        }
    }

    /**
     * Asks the selected provider's official status feed again when {@link StatusPollPolicy}
     * allows (about every 5 minutes while the dashboard is open), and redraws if it changed.
     */
    private void checkProviderStatus() {
        this.statusHandler.removeCallbacks(this.statusTick);
        UsageProvider target = this.provider;
        // The Priority view covers every signed-in tab, so their feeds are kept fresh too. Each
        // feed still follows StatusPollPolicy, and providers that share a feed share its fetch.
        List<UsageProvider> watched = new ArrayList<>();
        if (target != null) {
            watched.add(target);
        }
        if (PriorityPrefs.isViewEnabled(this)) {
            for (UsageProvider p : ProviderPreferences.getEnabled(this)) {
                if (!watched.contains(p) && SecureTokenStore.isSignedIn(this, p)) {
                    watched.add(p);
                }
            }
        }
        if (!this.lookups.isShutdown()) {
            Context app = getApplicationContext();
            try {
                this.lookups.execute(() -> {
                    boolean changed = false;
                    for (UsageProvider p : watched) {
                        if (ProviderStatusSources.forProvider(p) != null) {
                            changed |= ProviderStatusStore.refreshIfDue(app, p, true);
                        }
                    }
                    if (changed) {
                        runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) {
                                rebuild();
                            }
                        });
                    }
                    refreshPrioritySummary(app);
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                return;
            }
        }
        this.statusHandler.postDelayed(this.statusTick, StatusPollPolicy.FOREGROUND_INTERVAL_MS);
    }

    /**
     * The Priority view's items across the signed-in tabs, from facts already on the device.
     * Status older than the poll policy's longest backoff is left out rather than shown stale.
     */
    List<PriorityView.Item> priorityItems() {
        long now = System.currentTimeMillis();
        List<PriorityView.ProviderFacts> facts = new ArrayList<>();
        // Every provider turned on, whichever design (and tab bar) is showing.
        List<UsageProvider> providers = ProviderPreferences.getEnabled(this);
        for (UsageProvider p : providers) {
            if (p == null || !SecureTokenStore.isSignedIn(this, p)) {
                continue;
            }
            ProviderStatus status = ProviderStatusStore.load(this, p);
            if (status != null && now - status.checkedAtMillis > StatusPollPolicy.MAX_BACKOFF_MS) {
                status = null;
            }
            facts.add(new PriorityView.ProviderFacts(p.displayName, status,
                    ModelSpeedStore.slowdowns(this, p, now),
                    ProviderPreferences.loadSnapshot(this, p)));
        }
        String pace = UsagePacePreferences.isEnabled(this)
                ? UsagePacePreferences.getSensitivity(this) : UsagePace.OFF;
        return PriorityView.build(facts, now, pace);
    }

    /** Asks for the optional written summary when it is on and due; never blocks the dashboard. */
    private void refreshPrioritySummary(Context app) {
        if (!PriorityPrefs.isViewEnabled(app) || !PrioritySummary.isEnabled(app)) {
            return;
        }
        java.util.concurrent.atomic.AtomicReference<List<PriorityView.Item>> items =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(1);
        runOnUiThread(() -> {
            items.set(priorityItems());
            ready.countDown();
        });
        try {
            if (!ready.await(5, java.util.concurrent.TimeUnit.SECONDS) || items.get() == null
                    || !PriorityView.needsAttention(items.get())) {
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (PrioritySummary.refreshIfDue(app, items.get())) {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    rebuild();
                }
            });
        }
    }

    /**
     * The Priority tab in the One UI designs: the same content as {@link GlassCards#priorityPage},
     * drawn with the One UI cards (meters keep their wave).
     */
    private void buildPriorityPage() {
        GitHubRelease update = UpdatePreferences.availableUpdate(this);
        if (update != null) {
            this.content.addView(buildUpdateCard(update));
            Ui.addSpacer(this.content, 20);
        }
        PriorityPage page = PriorityPage.build(this);
        if (!page.signedInAnywhere()) {
            TextView empty = Ui.text(this,
                    "Sign in to a provider to see the limits to watch here.",
                    14.0f, Ui.secondaryText(this.dark));
            empty.setGravity(Gravity.CENTER);
            this.content.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        if (page.allClear()) {
            TextView clear = Ui.text(this, page.emptyLine(), 14.0f, Ui.secondaryText(this.dark));
            clear.setGravity(Gravity.CENTER);
            this.content.addView(clear, new LinearLayout.LayoutParams(-1, -2));
            Ui.addSpacer(this.content, 20);
        }
        // the sections in the order Edit mode saved; the hidden ones are already empty
        for (String key : PriorityPrefs.sectionOrder(this)) {
            switch (key) {
                case "alerts":
                    // like Liquid Glass: what kind of alert over the card, then the alert itself
                    for (PriorityView.Item alert : page.alerts) {
                        this.content.addView(sectionLabel(alert.kind == PriorityView.Kind.DOWNTIME
                                ? "Official incident" : "Performance warning", 10));
                        LinearLayout card = Ui.card(this, this.dark);
                        TextView title = Ui.text(this, alert.title, 16, alert.kind == PriorityView.Kind.DOWNTIME
                                ? Ui.danger(this.dark) : Ui.warning(this.dark));
                        title.setTypeface(Ui.mediumTypeface(this));
                        card.addView(title);
                        if (!alert.detail.isEmpty()) {
                            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, -2);
                            dp.setMargins(0, Ui.dp(this, 4), 0, 0);
                            card.addView(Ui.text(this, alert.detail, 13, Ui.secondaryText(this.dark)), dp);
                        }
                        this.content.addView(card);
                        Ui.addSpacer(this.content, 20);
                    }
                    break;
                case "news":
                    addNotesCard(PriorityPage.NEWS, page.news);
                    break;
                case "watch": {
                    boolean inverted = false;
                    if (!page.watch.isEmpty()) {
                        this.content.addView(sectionLabel("Limits to watch", 10));
                        for (PriorityPage.Limit l : page.watch) {
                            this.content.addView(buildMetricCard(l.provider, l.title(), l.snapshot, l.window, inverted));
                            Ui.addSpacer(this.content, 20);
                            inverted = !inverted;
                        }
                    }
                    break;
                }
                case "used_up":
                    addUsedUpCard(page);
                    break;
                case "ready":
                    addNotesCard(PriorityPage.READY, page.ready);
                    break;
                case "coming_up":
                    addNotesCard(PriorityPage.COMING_UP, page.comingUp);
                    break;
                case "models":
                    addNotesCard(PriorityPage.NEW_MODELS, page.models);
                    break;
                default:
                    break;
            }
        }
    }

    /**
     * The used-up limits on Priority: the Used up header, then one grouped list of each limit and
     * when it resets, soonest first. Nothing when none is used up.
     */
    private void addUsedUpCard(PriorityPage page) {
        if (page.usedUp.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        LinearLayout group = priorityGroup(PriorityPage.USED_UP);
        for (PriorityPage.Limit l : page.usedUp) {
            addPriorityRow(group, valueRow(l.title(), l.resetText(this, now)));
        }
        finishPriorityGroup(group);
    }

    /**
     * A titled list on Priority, drawn like Liquid Glass's grouped lists: the header over the card,
     * the rows inside it with a divider between each. Nothing when the list is empty.
     * Dismissible rows (Recent activity, New models) work the same in every list and every design:
     * swipe a row away or touch and hold it for Dismiss, and Dismiss all when the list has more
     * than one; see {@link PriorityPage#dismiss}.
     */
    private void addNotesCard(String heading, List<PriorityNote> notes) {
        if (notes.isEmpty()) {
            return;
        }
        LinearLayout group = priorityGroup(heading);
        int dismissible = PriorityNote.dismissible(notes);
        for (PriorityNote n : notes) {
            if (n.dismissible()) {
                // two lines, like Liquid Glass and Material 3 Expressive: what it is, then its fact
                String[] lines = n.lines();
                LinearLayout two = new LinearLayout(this);
                two.setOrientation(LinearLayout.VERTICAL);
                two.setGravity(Gravity.CENTER_VERTICAL);
                two.addView(Ui.text(this, lines[0], 16, Ui.mainText(this.dark)));
                LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(-1, -2);
                second.setMargins(0, Ui.dp(this, 2), 0, 0);
                two.addView(Ui.text(this, lines[1], 13, Ui.secondaryText(this.dark)), second);
                // a tall touch target, so the swipe and the hold are easy to start
                two.setMinimumHeight(Ui.dp(this, 66));
                two.setBackgroundColor(Ui.cardColor(this, this.dark));
                SwipeDismiss.attach(two, () -> {
                    PriorityPage.dismiss(this, n);
                    rebuild();
                }, dismissible > 1 ? () -> {
                    PriorityPage.dismissAll(this, notes);
                    rebuild();
                } : null);
                addPriorityRow(group, two);
            } else {
                addPriorityRow(group, valueRow(n.title, n.value));
            }
        }
        finishPriorityGroup(group);
    }

    /** A Priority list's header, then the card its rows go in; see {@link #finishPriorityGroup}. */
    private LinearLayout priorityGroup(String heading) {
        this.content.addView(sectionLabel(heading, 10));
        return Ui.cardGroup(this, this.dark);
    }

    private void finishPriorityGroup(LinearLayout group) {
        this.content.addView(group);
        Ui.addSpacer(this.content, 20);
    }

    /** One row of a Priority list, with a divider above it unless it is the first. */
    private void addPriorityRow(LinearLayout group, View row) {
        if (group.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(Ui.divider(this.dark));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 0.5f)));
            lp.setMargins(Ui.dp(this, 22), 0, Ui.dp(this, 22), 0);
            group.addView(line, lp);
        }
        row.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22), Ui.dp(this, 10));
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** A label and its value on one line ("Cursor · Monthly", "Resets Dec 1"). */
    private LinearLayout valueRow(String title, String value) {
        LinearLayout row = Ui.horizontal(this, Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 54));
        row.addView(Ui.text(this, title, 16, Ui.mainText(this.dark)), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView when = Ui.text(this, value, 14, Ui.secondaryText(this.dark));
        when.setGravity(Gravity.END);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.setMargins(Ui.dp(this, 12), 0, 0, 0);
        row.addView(when, wp);
        return row;
    }

    /** A small label over a group of cards, or at the top of a card. */
    private TextView sectionLabel(String text, int sideMarginDp) {
        TextView label = Ui.text(this, text, 14, Ui.accent(this, this.dark));
        label.setTypeface(Ui.mediumTypeface(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, sideMarginDp), 0, Ui.dp(this, sideMarginDp),
                Ui.dp(this, sideMarginDp > 0 ? 8 : 0));
        label.setLayoutParams(lp);
        return label;
    }

    /** An official incident on one of the provider's components; nothing for "unknown". */
    private void addStatusCard(UsageProvider target) {
        ProviderStatus status = ProviderStatusStore.load(this, target);
        if (status == null || !status.shouldShowCard()) {
            return;
        }
        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, status.headline(target.displayName), 17,
                status.state.severity >= ProviderStatus.State.PARTIAL_OUTAGE.severity
                        ? Ui.danger(this.dark) : Ui.warning(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        String detail = status.detail();
        String checked = "From the official status page · "
                + UsageFormat.updated(status.checkedAtMillis, System.currentTimeMillis())
                        .replace("Updated", "checked");
        TextView body = Ui.text(this, detail.isEmpty() ? checked : detail + "\n" + checked, 13,
                Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.setMargins(0, Ui.dp(this, 6), 0, 0);
        card.addView(body, bodyParams);
        if (!status.pageUrl.isEmpty()) {
            card.setOnClickListener(view -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(status.pageUrl)));
                } catch (android.content.ActivityNotFoundException ignored) {
                    // No browser; the card still shows the status.
                }
            });
        }
        this.content.addView(card);
        Ui.addSpacer(this.content, 20);
    }

    private LinearLayout buildUpdateCard(GitHubRelease release) {
        boolean returnToStable = UpdateChannel.isReturnToStable(release,
                UpdatePreferences.installedVersion(this));
        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, returnToStable
                        ? "Return to Codex Meter " + release.version
                        : "Codex Meter " + release.version + " is ready", 18,
                Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        TextView summary = Ui.text(this,
                returnToStable
                        ? "You are back on the stable channel. The stable APK installs in place "
                        + "over this alpha build after checksum verification."
                        : release.prerelease
                        ? "A signed alpha release is available. The APK will be checksum-verified "
                        + "before Android asks you to approve installation."
                        : "A signed GitHub release is available. The APK will be checksum-verified "
                        + "before Android asks you to approve installation.",
                13, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
        summaryParams.setMargins(0, Ui.dp(this, 7), 0, Ui.dp(this, 14));
        card.addView(summary, summaryParams);
        Button update = Ui.nativePrimaryButton(this, "Review update");
        update.setOnClickListener(view -> startActivity(new Intent(this, UpdateActivity.class)
                .putExtra(UpdateActivity.EXTRA_VERSION, release.version)));
        card.addView(update, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60)));
        return card;
    }

    private void addHeader() {
        TextView textViewText = Ui.text(this, "Your Codex allowance at a glance.", 15.0f, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(Ui.dp(this, 4.0f), Ui.dp(this, 4.0f), 0, Ui.dp(this, 2.0f));
        this.content.addView(textViewText, layoutParams);
    }

    /** Codex's Edit dashboard choices, read through the same per-provider API as the others. */
    private boolean codexShows(Context context, String key) {
        return ProviderPreferences.isDashboardSectionVisible(context, UsageProvider.CODEX, key);
    }

    private LinearLayout buildUsageDashboard() {
        UsageSnapshot snapshot = AppPreferences.loadSnapshot(this);
        boolean signedIn = SecureTokenStore.isSignedIn(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        if (!signedIn) {
            return column;
        }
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
            if (codexShows(this, DashboardSections.FIVE_HOUR) && snapshot.fiveHour != null) {
                available.add(DashboardSections.FIVE_HOUR);
            }
            if (codexShows(this, DashboardSections.WEEKLY) && snapshot.weekly != null) {
                available.add(DashboardSections.WEEKLY);
            }
            if (codexShows(this, DashboardSections.MONTHLY) && snapshot.monthly != null) {
                available.add(DashboardSections.MONTHLY);
            }
            // Accounts without workspace spend controls never see this card.
            if (codexShows(this, DashboardSections.SPEND_CONTROL) && snapshot.spendControl != null) {
                available.add(DashboardSections.SPEND_CONTROL);
            }
            if (AppPreferences.showDashboardAdditionalLimits(this)) {
                for (String key : limitsByKey.keySet()) {
                    if (codexShows(this, key)) {
                        available.add(key);
                    }
                }
            }
            // Zero, near-zero, and negative balances are always hidden regardless of settings.
            if (codexShows(this, DashboardSections.USAGE_CREDITS) && snapshot.usageCredits != null
                    && snapshot.usageCredits.shouldDisplay()) {
                available.add(DashboardSections.USAGE_CREDITS);
            }
            // Usage history only appears once at least one window can feed a burn chart.
            if (codexShows(this, DashboardSections.USAGE_HISTORY)
                    && snapshot.fetchedAtMillis > 0L
                    && (snapshot.fiveHour != null || snapshot.weekly != null
                            || snapshot.monthly != null)) {
                available.add(DashboardSections.USAGE_HISTORY);
            }
        }
        // Zero available resets always hide the card, even when the Edit dashboard switch is on.
        if (codexShows(this, DashboardSections.RESET_CREDITS) && shouldShowResetCreditsCard(snapshot)) {
            available.add(DashboardSections.RESET_CREDITS);
        }
        boolean inverted = false;
        for (String key : DashboardSections.resolveOrder(
                ProviderPreferences.getDashboardOrder(this, UsageProvider.CODEX), available)) {
            if (DashboardSections.FIVE_HOUR.equals(key)) {
                addDashboardCard(column, buildMetricCard(
                        "5-hour", snapshot, snapshot.fiveHour, inverted));
                inverted = !inverted;
            } else if (DashboardSections.WEEKLY.equals(key)) {
                addDashboardCard(column, buildMetricCard(
                        "Weekly", snapshot, snapshot.weekly, inverted));
                inverted = !inverted;
            } else if (DashboardSections.MONTHLY.equals(key)) {
                addDashboardCard(column, buildMetricCard(
                        "Monthly", snapshot, snapshot.monthly, inverted));
                inverted = !inverted;
            } else if (DashboardSections.SPEND_CONTROL.equals(key)) {
                addDashboardCard(column, buildSpendControlCard(snapshot));
            } else if (DashboardSections.USAGE_CREDITS.equals(key)) {
                addDashboardCard(column, buildUsageCreditsCard(snapshot.usageCredits));
            } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                addDashboardCard(column, buildUsageHistoryCard(UsageProvider.CODEX));
            } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                addDashboardCard(column, buildResetCreditsCard(UsageProvider.CODEX));
            } else {
                List<UsageLimit> group = limitsByKey.get(key);
                if (group == null) {
                    continue;
                }
                for (UsageLimit limit : group) {
                    if (limit.primary != null) {
                        addDashboardCard(column, buildMetricCard(
                                limitTitle(limit) + " · " + cadenceLabel(limit.primary),
                                snapshot, limit.primary, inverted));
                        inverted = !inverted;
                    }
                    if (limit.secondary != null) {
                        addDashboardCard(column, buildMetricCard(
                                limitTitle(limit) + " · " + cadenceLabel(limit.secondary),
                                snapshot, limit.secondary, inverted));
                        inverted = !inverted;
                    }
                }
            }
        }
        return column;
    }

    private void addDashboardCard(LinearLayout column, View card) {
        if (column.getChildCount() > 0) {
            Ui.addSpacer(column, 20);
        }
        column.addView(card);
    }

    private LinearLayout buildMetricCard(String label, UsageSnapshot snapshot, UsageWindow window,
            boolean invertedWave) {
        return buildMetricCard(this.provider, label, snapshot, window, invertedWave);
    }

    private LinearLayout buildMetricCard(UsageProvider owner, String label, UsageSnapshot snapshot,
            UsageWindow window, boolean invertedWave) {
        LinearLayout card = Ui.card(this, this.dark);
        card.setPadding(0, 0, 0, 0);
        card.setMinimumHeight(Ui.dp(this, 103.0f));
        long now = System.currentTimeMillis();
        String reset = UsageFormat.reset(this, window, WidgetOptions.RESET_RELATIVE,
                snapshot.fetchedAtMillis, now);
        long resetAt = window.effectiveResetAtMillis(snapshot.fetchedAtMillis);
        if (window.showsResetCountdown() && resetAt > 0L && resetAt <= now) {
            // The saved numbers are from before this window reset. Show it refilled until the
            // next refresh confirms, instead of the old value next to "Resets now".
            window = new UsageWindow(0, window.windowSeconds, 0L, 0L);
            reset = "Reset passed · refresh to update";
        }
        UsagePace.Assessment pace = UsagePacePreferences.assess(this, owner, snapshot,
                window, now);
        UsageWaveView wave = new UsageWaveView(this);
        wave.setUsage(label, reset, UsageFormat.estimatedRemaining(pace),
                window.remainingPercent(),
                window.windowSeconds >= 86_400L
                        ? R.drawable.ic_oui_calendar_week : R.drawable.ic_oui_time,
                invertedWave, pace.accelerated);
        card.addView(wave, new LinearLayout.LayoutParams(-1, Ui.dp(this, 103.0f)));
        return card;
    }

    private LinearLayout buildUsageHistoryCard(UsageProvider target) {
        LinearLayout card = Ui.card(this, this.dark);
        card.setPadding(Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 12));
        UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(this, target);
        long now = System.currentTimeMillis();
        TextView title = Ui.text(this, "Usage history", 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        card.addView(title, titleParams);

        // Windows still waiting for usage data would only render a blank "Waiting for usage
        // data" chart, so they are dropped from the card until the provider reports them.
        // Longer windows come first and the 5-hour chart sits at the bottom.
        boolean hasCharts = false;
        if (snapshot != null && snapshot.fetchedAtMillis > 0L) {
            hasCharts |= addBurnChart(card, target, snapshot, "Weekly", snapshot.weekly,
                    UsageHistory.WEEKLY, now);
            hasCharts |= addBurnChart(card, target, snapshot, "Monthly", snapshot.monthly,
                    UsageHistory.MONTHLY, now);
            hasCharts |= addBurnChart(card, target, snapshot, "5-hour", snapshot.fiveHour,
                    UsageHistory.FIVE_HOUR, now);
        }

        if (!hasCharts) {
            TextView waiting = Ui.text(this,
                    "Charts appear once " + target.vendorName
                            + " reports your 5-hour, weekly, or monthly usage windows.",
                    12, Ui.secondaryText(this.dark));
            LinearLayout.LayoutParams waitingParams = new LinearLayout.LayoutParams(-1, -2);
            waitingParams.setMargins(Ui.dp(this, 10), Ui.dp(this, 8),
                    Ui.dp(this, 10), Ui.dp(this, 8));
            card.addView(waiting, waitingParams);
        }

        Button open = Ui.button(this, "View history", false, this.dark);
        open.setOnClickListener(view -> UsageHistoryActivity.open(this, target));
        LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 54));
        openParams.setMargins(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), 0);
        card.addView(open, openParams);
        return card;
    }

    private boolean addBurnChart(LinearLayout card, UsageProvider target,
            UsageSnapshot snapshot, String label, UsageWindow window, String historyKind,
            long now) {
        if (window == null) return false;
        UsageBurnChartView chart = new UsageBurnChartView(this);
        chart.setData(label, window,
                ProviderPreferences.loadUsageHistory(this, target, historyKind),
                snapshot.fetchedAtMillis,
                UsagePacePreferences.assess(this, target, snapshot, window, now));
        card.addView(chart, new LinearLayout.LayoutParams(-1, Ui.dp(this, 126)));
        return true;
    }

    private LinearLayout buildUsageCreditsCard(UsageCredits credits) {
        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, "Usage credits", 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        card.addView(buildIconDetailRow(R.drawable.ic_oui_credit_card_outline,
                usageCreditBalance(credits), usageCreditsSummary(credits)));
        return card;
    }

    /**
     * Workspace spend-control card: the per-member monthly credit allocation OpenAI reports under
     * {@code spend_control.individual_limit}. Distinct from purchased usage credits and banked
     * reset credits, and only built when the snapshot carries one.
     */
    private LinearLayout buildSpendControlCard(UsageSnapshot snapshot) {
        SpendControl control = snapshot.spendControl;
        long now = System.currentTimeMillis();
        LinearLayout card = Ui.card(this, this.dark);
        LinearLayout header = Ui.horizontal(this, Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "Monthly credit limit", 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1.0f));
        String percentUsed = UsageFormat.spendControlPercentUsed(control);
        if (!percentUsed.isEmpty()) {
            TextView percent = Ui.text(this, percentUsed, 14.0f, Ui.secondaryText(this.dark));
            percent.setTypeface(Ui.mediumTypeface(this));
            LinearLayout.LayoutParams percentParams = new LinearLayout.LayoutParams(-2, -2);
            percentParams.setMargins(Ui.dp(this, 12), 0, 0, 0);
            header.addView(percent, percentParams);
        }
        card.addView(header, new LinearLayout.LayoutParams(-1, -2));
        card.addView(buildIconDetailRow(R.drawable.ic_oui_calendar_month,
                UsageFormat.spendControlUsage(this, control),
                UsageFormat.spendControlRemaining(this, control),
                control.reached ? Ui.danger(this.dark) : Ui.secondaryText(this.dark)));

        int remaining = control.effectiveRemainingPercent();
        if (remaining >= 0) {
            ProgressBar bar = Ui.progress(this, this.dark);
            bar.setProgress(remaining);
            if (control.reached) {
                bar.setProgressTintList(ColorStateList.valueOf(Ui.danger(this.dark)));
            }
            LinearLayout.LayoutParams barParams =
                    (LinearLayout.LayoutParams) bar.getLayoutParams();
            barParams.setMargins(0, Ui.dp(this, 14), 0, 0);
            card.addView(bar, barParams);
        }

        String footer = control.sourceLabel();
        if (control.showsResetCountdown()) {
            footer += " · " + UsageFormat.resetAt(this,
                    control.effectiveResetAtMillis(snapshot.fetchedAtMillis),
                    WidgetOptions.RESET_BOTH, now);
        }
        TextView note = Ui.text(this, footer, 12, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.setMargins(0, Ui.dp(this, 10), 0, 0);
        card.addView(note, noteParams);
        return card;
    }

    /** Left-aligned icon + value + summary row used inside the credit dashboard cards. */
    private LinearLayout buildIconDetailRow(int icon, String value, String summary) {
        return buildIconDetailRow(icon, value, summary, Ui.secondaryText(this.dark));
    }

    private LinearLayout buildIconDetailRow(int icon, String value, String summary,
            int summaryColor) {
        LinearLayout row = Ui.horizontal(this, Gravity.CENTER_VERTICAL);
        ImageView image = new ImageView(this);
        image.setImageResource(icon);
        image.setImageTintList(ColorStateList.valueOf(Ui.mainText(this.dark)));
        row.addView(image, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView valueText = Ui.text(this, value, 17.0f, Ui.mainText(this.dark));
        valueText.setTypeface(Ui.mediumTypeface(this));
        labels.addView(valueText);
        if (summary != null && !summary.isEmpty()) {
            TextView summaryText = Ui.text(this, summary, 13.0f, summaryColor);
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-2, -2);
            summaryParams.setMargins(0, Ui.dp(this, 2), 0, 0);
            labels.addView(summaryText, summaryParams);
        }
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        labelParams.setMargins(Ui.dp(this, 16), 0, 0, 0);
        row.addView(labels, labelParams);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.setMargins(0, Ui.dp(this, 12), 0, 0);
        row.setLayoutParams(rowParams);
        return row;
    }

    static String usageCreditBalance(UsageCredits credits) {
        if (credits.unlimited) {
            return "Unlimited";
        }
        if (credits.balance.isEmpty()) {
            return credits.hasCredits ? "Credits available" : "No purchased credits";
        }
        try {
            BigDecimal amount = new BigDecimal(credits.balance.replace(",", ""));
            NumberFormat format = NumberFormat.getNumberInstance(Locale.getDefault());
            format.setMaximumFractionDigits(2);
            return format.format(amount) + " credits";
        } catch (NumberFormatException ignored) {
            return credits.balance;
        }
    }

    static String usageCreditsSummary(UsageCredits credits) {
        if (credits.unlimited) {
            return "Usage-credit balance is not capped";
        }
        if (credits.balance.isEmpty() && !credits.hasCredits) {
            return "Purchase credits in ChatGPT Codex";
        }
        return "Purchased Codex usage-credit balance";
    }

    static String cadenceLabel(UsageWindow window) {
        long seconds = window.windowSeconds;
        if (seconds >= 432_000L && seconds <= 777_600L) {
            return "Weekly";
        }
        if (seconds >= 2_419_200L && seconds <= 2_678_400L) {
            return "Monthly";
        }
        if (seconds >= 10_800L && seconds <= 28_800L) {
            long hours = Math.max(1L, Math.round(seconds / 3600.0d));
            return hours + "-hour";
        }
        if (seconds == 86_400L) {
            return "Daily";
        }
        if (seconds % 86_400L == 0L) {
            long days = seconds / 86_400L;
            return days + "-day";
        }
        if (seconds % 3_600L == 0L) {
            long hours = seconds / 3_600L;
            return hours + "-hour";
        }
        return "Usage";
    }

    /**
     * A limit's name in a dashboard's Edit list. A limit with one window is one card, so its row
     * names the window as the card does ("Claude and GPT models · Weekly").
     */
    static String limitEditTitle(UsageLimit limit) {
        String name = limit.displayName();
        if (limit.primary == null || limit.secondary != null) {
            return name;
        }
        String cadence = cadenceLabel(limit.primary);
        return name.toLowerCase(java.util.Locale.ROOT).contains(cadence.toLowerCase(java.util.Locale.ROOT))
                ? name : name + " · " + cadence;
    }

    static String limitTitle(UsageLimit limit) {
        if (limit.limitReached) {
            return limit.displayName() + " (limit reached)";
        }
        if (!limit.allowed) {
            return limit.displayName() + " (unavailable)";
        }
        return limit.displayName();
    }

    private LinearLayout buildUsageCard() {
        LinearLayout linearLayoutCard = Ui.card(this, this.dark);
        linearLayoutCard.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 10.0f));
        AuthTokens tokens = SecureTokenStore.load(this);
        UsageSnapshot snapshot = AppPreferences.loadSnapshot(this);
        boolean signedIn = tokens != null;

        LinearLayout account = Ui.horizontal(this, Gravity.CENTER_VERTICAL);
        ImageView avatar = new ImageView(this);
        avatar.setImageResource(R.drawable.codex_profile_avatar);
        Ui.makeAvatar(avatar);
        account.addView(avatar, new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f)));
        LinearLayout identity = new LinearLayout(this);
        identity.setOrientation(LinearLayout.VERTICAL);
        String titleText = signedIn ? "ChatGPT account" : "Not connected";
        TextView title = Ui.text(this, titleText, 18.0f, Ui.mainText(this.dark));
        title.setSingleLine(true);
        identity.addView(title);
        TextView subtitle = Ui.text(this, signedIn && !tokens.email.isEmpty() ? tokens.email : (signedIn ? "Connected" : "Sign in to view your usage"), 14.0f, Ui.secondaryText(this.dark));
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(subtitle);
        LinearLayout.LayoutParams identityParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        identityParams.setMargins(Ui.dp(this, 20.0f), 0, Ui.dp(this, 10.0f), 0);
        account.addView(identity, identityParams);
        if (signedIn && snapshot != null) {
            String plan = UsageFormat.planLabel(snapshot.planType);
            TextView badge = Ui.text(this, plan.isEmpty() ? "Codex" : plan, 14.0f, Ui.mainText(this.dark));
            badge.setTypeface(Ui.mediumTypeface(this));
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(Ui.dp(this, 13.0f), Ui.dp(this, 6.0f), Ui.dp(this, 13.0f), Ui.dp(this, 6.0f));
            badge.setBackground(Ui.pillBackground(this, this.dark));
            account.addView(badge);
        }
        linearLayoutCard.addView(account, new LinearLayout.LayoutParams(-1, Ui.dp(this, 55.0f)));

        View divider = new View(this);
        divider.setBackgroundColor(Ui.divider(this.dark));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 1.0f));
        dividerParams.setMargins(0, Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f));
        linearLayoutCard.addView(divider, dividerParams);

        LinearLayout linearLayoutHorizontal = Ui.horizontal(this, 16);
        if (!signedIn) {
            Button button = Ui.button(this, AppPreferences.isOAuthPending(this) ? "Continue sign-in" : "Sign in with ChatGPT", true, this.dark);
            button.setOnClickListener(new View.OnClickListener() { // from class: dev.bennett.codexmeter.MainActivity.3
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.startOrContinueSignIn();
                }
            });
            linearLayoutHorizontal.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(this, 50.0f), 1.0f));
        } else {
            final Button refreshButton = Ui.button(this, "Refresh", true, this.dark);
            refreshButton.setCompoundDrawables(null, null, null, null);
            refreshButton.setOnClickListener(new View.OnClickListener() { // from class: dev.bennett.codexmeter.MainActivity.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.refreshNow(refreshButton);
                }
            });
            linearLayoutHorizontal.addView(refreshButton, new LinearLayout.LayoutParams(0, Ui.dp(this, 60.0f), 1.0f));
            Button signOutButton = Ui.button(this, "Sign out", false, this.dark);
            signOutButton.setCompoundDrawables(null, null, null, null);
            LinearLayout.LayoutParams signOutParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 60.0f), 1.0f);
            signOutParams.setMargins(Ui.dp(this, 10.0f), 0, 0, 0);
            linearLayoutHorizontal.addView(signOutButton, signOutParams);
            signOutButton.setOnClickListener(new View.OnClickListener() { // from class: dev.bennett.codexmeter.MainActivity.5
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.confirmSignOut();
                }
            });
        }
        linearLayoutCard.addView(linearLayoutHorizontal, new LinearLayout.LayoutParams(-1, Ui.dp(this, 74.0f)));
        return linearLayoutCard;
    }

    private void addUsageRow(LinearLayout linearLayout, String label, UsageWindow usageWindow) {
        LinearLayout linearLayoutHorizontal = Ui.horizontal(this, 80);
        linearLayoutHorizontal.addView(Ui.text(this, label, 13.0f, Ui.secondaryText(this.dark)), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView textViewText = Ui.text(this, usageWindow == null ? "Unavailable" : usageWindow.remainingPercent() + "% left", 20.0f, Ui.mainText(this.dark));
        textViewText.setTypeface(Ui.mediumTypeface(this));
        linearLayoutHorizontal.addView(textViewText);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 6.0f));
        linearLayout.addView(linearLayoutHorizontal, layoutParams);
        ProgressBar progressBarProgress = Ui.progress(this, this.dark);
        progressBarProgress.setProgress(usageWindow == null ? 0 : usageWindow.remainingPercent());
        linearLayout.addView(progressBarProgress);
        View viewText = Ui.text(this, usageWindow == null ? "Reset time unavailable" : UsageFormat.reset(this, usageWindow, "both", System.currentTimeMillis()), 11.0f, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, -2);
        barParams.setMargins(0, Ui.dp(this, 5.0f), 0, Ui.dp(this, 13.0f));
        linearLayout.addView(viewText, barParams);
    }

    /** The Reset credits card, shared by Codex reset credits and Claude Code saved resets. */
    private LinearLayout buildResetCreditsCard(UsageProvider target) {
        boolean claude = target == UsageProvider.CLAUDE_CODE;
        boolean signedIn = SecureTokenStore.isSignedIn(this, target);
        long now = System.currentTimeMillis();
        ClaudeSavedResets saved = claude ? ProviderPreferences.loadSavedResets(this, target)
                : null;
        ResetCreditsSnapshot credits = ProviderPreferences.loadResetCredits(this, target, now);
        int available = credits == null ? 0 : credits.availableCount;
        long nextExpiry = credits == null ? 0L : credits.nextExpiryMillis(now);
        // Claude only: Anthropic can hold a reset until you reach a usage limit.
        boolean usableNow = !claude || (saved != null && saved.usableGrant(now) != null);

        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, "Reset credits", 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        card.addView(buildIconDetailRow(R.drawable.ic_oui_battery,
                signedIn && saved != null ? saved.availableTitle(now)
                        : resetCreditsTitle(signedIn, available),
                resetCreditsSummary(signedIn, available, nextExpiry, now)));

        if (signedIn) {
            card.setOnClickListener(view -> openResetCredits(target));
            // Claude Code has several kinds of reset; its screen lets the person pick one.
            Button button = Ui.nativePrimaryButton(this, available <= 0 ? "No resets available"
                    : claude ? "Choose a reset" : "Use 1 reset");
            button.setEnabled(available > 0 && (claude || usableNow));
            button.setOnClickListener(view -> openResetCredits(target));
            LinearLayout.LayoutParams buttonParams =
                    new LinearLayout.LayoutParams(-1, Ui.dp(this, 60.0f));
            buttonParams.setMargins(0, Ui.dp(this, 16.0f), 0, 0);
            card.addView(button, buttonParams);
        }
        return card;
    }

    private static String resetCreditsTitle(boolean signedIn, int available) {
        if (!signedIn) {
            return "Reset credits";
        }
        if (available <= 0) {
            return "No resets available";
        }
        if (available == 1) {
            return "1 reset available";
        }
        return available + " resets available";
    }

    String resetCreditsSummary(boolean signedIn, int available, long nextExpiry,
            long now) {
        if (!signedIn) {
            return "Sign in to view reset credits";
        }
        if (nextExpiry > 0L) {
            return "Next expires " + UsageFormat.absolute(this, nextExpiry, now)
                    + " · " + UsageFormat.relative(nextExpiry, now);
        }
        if (available > 0) {
            return "Expiration details unavailable";
        }
        return "Earn credits from ChatGPT Codex";
    }

    private void openResetCredits(UsageProvider target) {
        Ui.startSecondaryActivity(this, ResetCreditActivity.intent(this, target));
    }

    /**
     * Prefer the detailed reset-credits cache; fall back to the usage-endpoint summary count.
     * Unknown inventory never surfaces an empty card.
     */
    boolean shouldShowResetCreditsCard(UsageSnapshot snapshot) {
        ResetCreditsSnapshot credits = AppPreferences.loadResetCredits(this);
        if (credits != null) {
            return credits.shouldDisplay();
        }
        return snapshot != null
                && ResetCreditsSnapshot.shouldDisplayCount(snapshot.resetCreditsAvailable);
    }

    private LinearLayout buildWidgetCard() {
        String summary;
        LinearLayout linearLayoutCard = Ui.card(this, this.dark);
        int length = AppWidgetManager.getInstance(this).getAppWidgetIds(new ComponentName(this, (Class<?>) CodexUsageWidget.class)).length + SamsungLockWidgetSupport.countAll(this);
        if (length == 0) {
            summary = "Add Codex Meter widgets";
        } else {
            summary = length + " widget" + (length == 1 ? "" : "s") + " active";
        }
        TextView textViewText = Ui.text(this, summary, 16.0f, Ui.mainText(this.dark));
        textViewText.setTypeface(Ui.mediumTypeface(this));
        linearLayoutCard.addView(textViewText);
        View viewText = Ui.text(this, "Home and Galaxy lock-screen widgets use two battery-style dials for 5-hour and weekly usage remaining, with One UI Home handling the native frame and blur.", 13.0f, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, Ui.dp(this, 7.0f), 0, Ui.dp(this, 15.0f));
        linearLayoutCard.addView(viewText, layoutParams);
        LinearLayout linearLayoutHorizontal = Ui.horizontal(this, 16);
        Button button = Ui.button(this, "Add widget", true, this.dark);
        button.setOnClickListener(new View.OnClickListener() { // from class: dev.bennett.codexmeter.MainActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.requestPinWidget();
            }
        });
        linearLayoutHorizontal.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(this, 50.0f), 1.0f));
        Button customizeButton = Ui.button(this, "Customize", false, this.dark);
        LinearLayout.LayoutParams customizeParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 50.0f), 1.0f);
        customizeParams.setMargins(Ui.dp(this, 10.0f), 0, 0, 0);
        linearLayoutHorizontal.addView(customizeButton, customizeParams);
        customizeButton.setOnClickListener(new View.OnClickListener() { // from class: dev.bennett.codexmeter.MainActivity.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Ui.startSecondaryActivity(MainActivity.this, SettingsActivity.class);
            }
        });
        linearLayoutCard.addView(linearLayoutHorizontal);
        return linearLayoutCard;
    }

    private LinearLayout buildOperationCard() {
        LinearLayout linearLayoutCard = Ui.card(this, this.dark);
        TextView textViewText = Ui.text(this, "Automatic refresh every " + AppPreferences.getRefreshMinutes(this) + " minutes", 15.0f, Ui.mainText(this.dark));
        textViewText.setTypeface(Ui.mediumTypeface(this));
        linearLayoutCard.addView(textViewText);
        TextView note = Ui.text(this, "Manual refreshes run immediately. Scheduled work follows Android battery and network policy, and another update is requested after the next known reset. Cached values remain visible offline.", 13.0f, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, Ui.dp(this, 7.0f), 0, 0);
        linearLayoutCard.addView(note, layoutParams);
        String schedulerError = AppPreferences.getSchedulerError(this);
        if (!schedulerError.isEmpty()) {
            TextView errorText = Ui.text(this, schedulerError, 12.0f, Ui.danger(this.dark));
            LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(-1, -2);
            errorParams.setMargins(0, Ui.dp(this, 10.0f), 0, 0);
            linearLayoutCard.addView(errorText, errorParams);
        }
        return linearLayoutCard;
    }

    public void startOrContinueSignIn() {
        startOrContinueSignIn(UsageProvider.CODEX);
    }

    public void startOrContinueSignIn(UsageProvider target) {
        DiagnosticLog.info(this, "user", "sign_in_requested",
                "provider", target.id,
                "already_signed_in", SecureTokenStore.isSignedIn(this, target));
        if (SecureTokenStore.isSignedIn(this, target)) {
            if (ProviderPreferences.isSignInPending(this, target)) {
                AppPreferences.setOAuthPending(this, false, "");
            }
            rebuild();
            return;
        }
        launchSignIn(target);
    }

    /**
     * Opens the provider's sign-in even while a (dead) sign-in is saved. A successful sign-in
     * replaces the saved tokens in place, so usage history and settings are kept.
     */
    void launchSignIn(UsageProvider target) {
        String status;
        if (ProviderCatalog.get(target).usesSignInScreen()) {
            SignInActivity.start(this, target);
            return;
        }
        try {
            startForegroundService(new Intent(this, (Class<?>) OAuthService.class)
                    .setAction(OAuthService.ACTION_START)
                    .putExtra(OAuthService.EXTRA_PROVIDER, target.id)
                    .putExtra(OAuthService.EXTRA_REAUTHENTICATE,
                            SecureTokenStore.isSignedIn(this, target)));
            if (ProviderPreferences.isSignInPending(this, target)) {
                status = "Resuming secure " + target.vendorName + " sign-in…";
            } else {
                status = "Opening secure " + target.vendorName + " sign-in…";
            }
            Toast.makeText(this, status, Toast.LENGTH_SHORT).show();
        } catch (RuntimeException e) {
            DiagnosticLog.error(this, "auth", "sign_in_service_start_failed", e);
            AppPreferences.setOAuthPending(this, false, "");
            Toast.makeText(this, "Could not start sign-in: " + safeMessage(e), Toast.LENGTH_LONG).show();
        }
    }

    public void openAuthUrl(String url) {
        if (!url.equals(this.lastLaunchedAuthUrl) || hasWindowFocus()) {
            this.lastLaunchedAuthUrl = url;
            try {
                startActivity(new Intent("android.intent.action.VIEW", Uri.parse(url)));
            } catch (RuntimeException e) {
                Toast.makeText(this, "No browser is available to complete sign-in.", Toast.LENGTH_LONG).show();
            }
        }
    }

    public void refreshNow(Button button) {
        DiagnosticLog.info(this, "user", "manual_refresh_requested", "source", "button");
        button.setEnabled(false);
        button.setText(R.string.refreshing);
        final Context applicationContext = getApplicationContext();
        this.executor.execute(new Runnable() { // from class: dev.bennett.codexmeter.MainActivity.9
            @Override // java.lang.Runnable
            public void run() {
                try {
                    RefreshScheduler.scheduleAtNextReset(applicationContext, UsageApi.refreshAndCache(applicationContext));
                    WidgetRenderer.updateAll(applicationContext);
                    MainActivity.this.runOnUiThread(new Runnable() { // from class: dev.bennett.codexmeter.MainActivity.9.1
                        @Override // java.lang.Runnable
                        public void run() {
                            DiagnosticLog.info(applicationContext, "user",
                                    "manual_refresh_finished", "source", "button");
                            Toast.makeText(MainActivity.this, "Usage updated.", Toast.LENGTH_SHORT).show();
                            MainActivity.this.rebuild();
                        }
                    });
                } catch (Exception e) {
                    DiagnosticLog.error(applicationContext, "user", "manual_refresh_failed", e,
                            "source", "button");
                    AppPreferences.setLastError(applicationContext, MainActivity.safeMessage(e));
                    WidgetRenderer.updateAll(applicationContext);
                    MainActivity.this.runOnUiThread(new Runnable() { // from class: dev.bennett.codexmeter.MainActivity.9.2
                        @Override // java.lang.Runnable
                        public void run() {
                            Toast.makeText(MainActivity.this, MainActivity.safeMessage(e), Toast.LENGTH_LONG).show();
                            MainActivity.this.rebuild();
                        }
                    });
                }
            }
        });
    }

    private void refreshFromPull() {
        if (this.onPriority) {
            refreshPriority();
            return;
        }
        if (this.provider != UsageProvider.CODEX) {
            if (!SecureTokenStore.isSignedIn(this, this.provider)) {
                showRefreshing();
                Toast.makeText(this, this.provider.signInLabel() + " to refresh usage.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            refreshProvider(this.provider, "pull");
            return;
        }
        DiagnosticLog.info(this, "user", "manual_refresh_requested", "source", "pull");
        if (!SecureTokenStore.isSignedIn(this)) {
            DiagnosticLog.warn(this, "user", "manual_refresh_rejected",
                    "source", "pull", "reason", "signed_out");
            showRefreshing();
            Toast.makeText(this, "Sign in from Settings to refresh usage.", Toast.LENGTH_SHORT).show();
            Ui.startSecondaryActivity(this, SettingsActivity.class);
            return;
        }
        refreshCodex("pull");
    }

    /** A pull on the Priority tab refreshes every signed-in provider it covers, side by side. */
    private void refreshPriority() {
        boolean any = false;
        for (UsageProvider p : ProviderPreferences.getEnabled(this)) {
            if (!SecureTokenStore.isSignedIn(this, p)) {
                continue;
            }
            any = true;
            if (p == UsageProvider.CODEX) {
                DiagnosticLog.info(this, "user", "manual_refresh_requested", "source", "priority");
                refreshCodex("priority");
            } else {
                refreshProvider(p, "priority");
            }
        }
        showRefreshing();
        if (!any) {
            Toast.makeText(this, "Sign in to a provider to refresh usage.", Toast.LENGTH_SHORT).show();
        }
        checkProviderStatus();
    }

    private void refreshCodex(String source) {
        final RefreshTracker.Run run = this.refreshes.begin(UsageProvider.CODEX.id, System.currentTimeMillis());
        showRefreshing();
        if (run == null) {
            return; // a refresh is already running; this pull joins it
        }
        final Context applicationContext = getApplicationContext();
        this.executor.execute(() -> {
            try {
                RefreshScheduler.scheduleAtNextReset(applicationContext, UsageApi.refreshAndCache(applicationContext));
                WidgetRenderer.updateAll(applicationContext);
                runOnUiThread(() -> {
                    DiagnosticLog.info(applicationContext, "user",
                            "manual_refresh_finished", "source", source);
                    this.refreshes.end(run);
                    if (alive()) {
                        showRefreshing();
                        rebuild();
                    }
                });
            } catch (Exception e) {
                DiagnosticLog.error(applicationContext, "user", "manual_refresh_failed", e,
                        "source", source);
                AppPreferences.setLastError(applicationContext, safeMessage(e));
                WidgetRenderer.updateAll(applicationContext);
                runOnUiThread(() -> {
                    this.refreshes.end(run);
                    if (alive()) {
                        showRefreshing();
                        Toast.makeText(this, safeMessage(e), Toast.LENGTH_LONG).show();
                        rebuild();
                    }
                });
            }
        });
    }

    public void confirmSignOut() {
        AlertDialog dialog = new AppDialog(this).setTitle("Sign out?").setMessage("This removes encrypted ChatGPT tokens and cached usage from this device.").setNegativeButton("Cancel", (DialogInterface.OnClickListener) null).setPositiveButton("Sign out", new DialogInterface.OnClickListener() { // from class: dev.bennett.codexmeter.MainActivity.10
            @Override // android.content.DialogInterface.OnClickListener
            public void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.signOut();
            }
        }).create();
        dialog.show();
    }

    public void signOut() {
        Context app = getApplicationContext();
        // Off the main thread: another Codex account taking its place waits for a running refresh.
        housekeeping(() -> {
            ProviderAccountSlots.signOutActive(app, UsageProvider.CODEX);
            runOnUiThread(this::rebuild);
        });
    }

    /** "Explore demo": sample usage for the signed-out Codex, Claude Code and Cursor tabs. */
    public void enterDemo() {
        try {
            List<UsageProvider> demo = DemoMode.enter(this);
            if (!demo.isEmpty()) {
                this.provider = demo.get(0);
                PriorityPrefs.setTabSelected(this, false);
            }
        } catch (Exception exception) {
            DiagnosticLog.error(this, "user", "demo_enter_failed", exception);
            Toast.makeText(this, "Could not open the demo.", Toast.LENGTH_SHORT).show();
        }
        rebuild();
    }

    /** Removes the sample usage; real accounts stay signed in. */
    public void leaveDemo() {
        DemoMode.leave(this);
        rebuild();
    }

    /** "Explore demo" under a One UI sign-in button, for the providers demo mode covers. */
    private void addExploreDemoButton(UsageProvider target) {
        if (!DemoMode.PROVIDERS.contains(target)) return;
        Ui.addSpacer(this.content, 12);
        Button demo = Ui.button(this, "Explore demo", false, this.dark);
        demo.setOnClickListener(view -> enterDemo());
        this.content.addView(demo, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
    }

    /** One UI's demo banner: says the tab is sample data and offers Leave demo. */
    private void addDemoNotice() {
        TextView note = Ui.text(this, "Demo data. Sign in from Settings, Providers to see your "
                + "own usage.", 14.0f, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 8));
        this.content.addView(note, noteParams);
        Button leave = Ui.button(this, "Leave demo", false, this.dark);
        leave.setOnClickListener(view -> leaveDemo());
        this.content.addView(leave, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        Ui.addSpacer(this.content, 20);
    }

    /**
     * Dashboard for providers other than Codex. It reuses the Codex metric cards; widgets,
     * Now Bar, Wear, alerts, and burn history remain Codex-only for now.
     */
    private void buildProviderDashboard(UsageProvider target) {
        GitHubRelease update = updateCardOnDashboard()
                ? UpdatePreferences.availableUpdate(this) : null;
        if (update != null) {
            this.content.addView(buildUpdateCard(update));
            Ui.addSpacer(this.content, 20);
        }
        addStatusCard(target);
        boolean signedIn = SecureTokenStore.isSignedIn(this, target);
        if (!signedIn) {
            this.content.addView(buildProviderIntroCard(target));
            Ui.addSpacer(this.content, 20);
            Button signIn = Ui.nativePrimaryButton(this,
                    ProviderPreferences.isSignInPending(this, target)
                            ? "Continue sign-in" : target.signInLabel());
            signIn.setOnClickListener(view -> startOrContinueSignIn(target));
            this.content.addView(signIn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60)));
            addExploreDemoButton(target);
            return;
        }
        if (DemoMode.isOn(this, target)) addDemoNotice();
        UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(this, target);
        String error = ProviderPreferences.getLastError(this, target);
        if (!error.isEmpty()) {
            TextView errorText = Ui.text(this, error, 13.0f, Ui.danger(this.dark));
            LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(-1, -2);
            errorParams.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 14));
            this.content.addView(errorText, errorParams);
            if (target == UsageProvider.CLAUDE_CODE
                    && ClaudeUsageApi.SIGN_IN_AGAIN_MESSAGE.equals(error)) {
                // Signing in again replaces the dead token in place; history and settings stay.
                Button again = Ui.nativePrimaryButton(this, "Sign in with Claude again");
                again.setOnClickListener(view -> launchSignIn(target));
                LinearLayout.LayoutParams againParams =
                        new LinearLayout.LayoutParams(-1, Ui.dp(this, 56));
                againParams.setMargins(0, 0, 0, Ui.dp(this, 16));
                this.content.addView(again, againParams);
            }
        }
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        boolean inverted = false;
        boolean anyUsage = false;
        if (snapshot != null) {
            Map<String, UsageLimit> limitsByKey = new LinkedHashMap<>();
            for (UsageLimit limit : snapshot.additionalLimits) {
                limitsByKey.put(DashboardSections.limitKey(limit), limit);
            }
            List<String> available = new ArrayList<>();
            List<String> sections = new ArrayList<>(
                    DashboardSections.providerSections(snapshot, null));
            // Saved resets hide whenever none are left, like Codex reset credits.
            ClaudeSavedResets savedResets = target == UsageProvider.CLAUDE_CODE
                    ? ProviderPreferences.loadSavedResets(this, target) : null;
            if (savedResets != null && savedResets.shouldDisplay(System.currentTimeMillis())) {
                sections.add(DashboardSections.RESET_CREDITS);
            }
            for (String key : sections) {
                if (DashboardSections.USAGE_HISTORY.equals(key)
                        && (snapshot.fetchedAtMillis <= 0L || (snapshot.fiveHour == null
                                && snapshot.weekly == null && snapshot.monthly == null))) {
                    continue;
                }
                if (ProviderPreferences.isDashboardSectionVisible(this, target, key)) {
                    available.add(key);
                }
            }
            anyUsage = snapshot.fiveHour != null || snapshot.weekly != null
                    || snapshot.monthly != null || !snapshot.additionalLimits.isEmpty()
                    || (snapshot.usageCredits != null && snapshot.usageCredits.shouldDisplay());
            for (String key : DashboardSections.resolveOrder(
                    ProviderPreferences.getDashboardOrder(this, target), available)) {
                if (DashboardSections.FIVE_HOUR.equals(key)) {
                    addDashboardCard(column, buildMetricCard(cadenceLabel(snapshot.fiveHour),
                            snapshot, snapshot.fiveHour, inverted));
                    inverted = !inverted;
                } else if (DashboardSections.WEEKLY.equals(key)) {
                    addDashboardCard(column, buildMetricCard(
                            ProviderCatalog.meterTitle(target, "Weekly"),
                            snapshot, snapshot.weekly, inverted));
                    inverted = !inverted;
                } else if (DashboardSections.MONTHLY.equals(key)) {
                    addDashboardCard(column, buildMetricCard(
                            ProviderCatalog.meterTitle(target, "Monthly"),
                            snapshot, snapshot.monthly, inverted));
                    inverted = !inverted;
                } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                    addDashboardCard(column, buildUsageHistoryCard(target));
                } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                    addDashboardCard(column, buildResetCreditsCard(target));
                } else {
                    UsageLimit limit = limitsByKey.get(key);
                    if (limit == null) continue;
                    // Cursor's pools all share the billing cycle, so the name says enough.
                    boolean cadence = target != UsageProvider.CURSOR;
                    if (limit.primary != null) {
                        addDashboardCard(column, buildMetricCard(cadence
                                        ? limitTitle(limit) + " · " + cadenceLabel(limit.primary)
                                        : limit.displayName(),
                                snapshot, limit.primary, inverted));
                        inverted = !inverted;
                    }
                    if (limit.secondary != null) {
                        addDashboardCard(column, buildMetricCard(cadence
                                        ? limitTitle(limit) + " · " + cadenceLabel(limit.secondary)
                                        : limit.displayName(),
                                snapshot, limit.secondary, inverted));
                        inverted = !inverted;
                    }
                }
            }
        }
        if (target == UsageProvider.OPENCODE_FREE && snapshot != null) {
            addDashboardCard(column, buildOpenCodeFreeCard());
            anyUsage = true;
        }
        if (!anyUsage) {
            TextView empty = Ui.text(this, "Pull down to load your " + target.displayName
                    + " usage.", 14.0f, Ui.secondaryText(this.dark));
            empty.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams emptyParams = new LinearLayout.LayoutParams(-1, -2);
            emptyParams.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            column.addView(empty, emptyParams);
        }
        if (snapshot != null && snapshot.usageCredits != null
                && snapshot.usageCredits.shouldDisplay()) {
            addDashboardCard(column, buildProviderBalanceCard(target, snapshot.usageCredits));
        }
        this.content.addView(column);
    }

    /** OpenCode Free has no meter: only when its daily limit resets ({@link OpenCodeFree}). */
    private LinearLayout buildOpenCodeFreeCard() {
        long now = System.currentTimeMillis();
        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, OpenCodeFree.CARD_TITLE, 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        card.addView(buildIconDetailRow(R.drawable.ic_oui_calendar_month,
                UsageFormat.resetAt(this, OpenCodeFree.nextResetMillis(now), "both", now),
                OpenCodeFree.EXPLANATION));
        return card;
    }

    /** Balance card for providers that report credits or a dollar balance. */
    private LinearLayout buildProviderBalanceCard(UsageProvider target, UsageCredits credits) {
        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, "Balance", 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        card.addView(buildIconDetailRow(R.drawable.ic_oui_credit_card_outline,
                credits.unlimited ? "Unlimited" : credits.balance,
                "Credit balance on your " + target.vendorName + " account"));
        return card;
    }

    private LinearLayout buildProviderIntroCard(UsageProvider target) {
        LinearLayout card = Ui.card(this, this.dark);
        TextView title = Ui.text(this, target.displayName, 18, Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        String limits = target == UsageProvider.CURSOR
                ? " usage and when it refreshes, plus any extra spend on top of your plan."
                : target == UsageProvider.CLAUDE_CODE
                        ? " 5-hour and weekly limits, plus any model-only allocation your plan "
                                + "has."
                        : ": " + ProviderCatalog.get(target).meters.toLowerCase(Locale.ROOT) + ".";
        TextView summary = Ui.text(this, "See your " + target.displayName
                        + limits + " Sign in with the "
                        + target.accountName + " account you use in " + target.displayName
                        + ". Your tokens stay encrypted on this device.",
                13, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
        summaryParams.setMargins(0, Ui.dp(this, 7), 0, 0);
        card.addView(summary, summaryParams);
        return card;
    }

    private void refreshProvider(UsageProvider target, String source) {
        DiagnosticLog.info(this, "user", "manual_refresh_requested", "source", source,
                "provider", target.id);
        final RefreshTracker.Run run = this.refreshes.begin(target.id, System.currentTimeMillis());
        showRefreshing();
        if (run == null) {
            return; // already refreshing this provider
        }
        final Context applicationContext = getApplicationContext();
        this.executor.execute(() -> {
            String failure = null;
            try {
                if (target == UsageProvider.CLAUDE_CODE) {
                    ClaudeUsageApi.refreshAndCache(applicationContext);
                } else if (target == UsageProvider.CURSOR) {
                    CursorUsageApi.refreshAndCache(applicationContext);
                } else if (ProviderUsageApi.handles(target)) {
                    ProviderUsageApi.refreshAndCache(applicationContext, target);
                }
                WidgetRenderer.updateAll(applicationContext);
            } catch (Exception e) {
                failure = safeMessage(e);
            }
            final String message = failure;
            runOnUiThread(() -> {
                this.refreshes.end(run);
                if (!alive()) {
                    return;
                }
                showRefreshing();
                if (message != null && !"tab".equals(source)) {
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                }
                rebuild();
            });
        });
    }

    public void requestPinWidget() {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(this);
        ComponentName componentName = new ComponentName(this, (Class<?>) CodexUsageWidget.class);
        if (appWidgetManager.isRequestPinAppWidgetSupported()) {
            appWidgetManager.requestPinAppWidget(componentName, null, null);
            Toast.makeText(this, "Choose a size and place the widget on your home screen.", Toast.LENGTH_LONG).show();
        } else {
            AlertDialog dialog = new AppDialog(this).setTitle("Add from your launcher").setMessage("Long-press an empty area of the home screen, open Widgets, then choose Codex Meter.").setPositiveButton("OK", (DialogInterface.OnClickListener) null).create();
            dialog.show();
        }
    }

    public static String safeMessage(Exception exc) {
        String message = exc.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "The operation failed.";
        }
        return message.length() > 240 ? message.substring(0, 240) : message;
    }

    private static String safeMessage(RuntimeException runtimeException) {
        String message = runtimeException.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return runtimeException.getClass().getSimpleName();
        }
        return message.length() > 200 ? message.substring(0, 200) : message;
    }
}
