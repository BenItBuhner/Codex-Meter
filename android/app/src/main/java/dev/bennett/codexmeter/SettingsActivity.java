package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceListCorners;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;
import dev.bennett.codexmeter.wear.PhoneWearSync;
import dev.oneuiproject.oneui.preference.HorizontalRadioPreference;
import java.math.BigDecimal;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Settings built from the One UI Design Library preference components used by its sample app. */
public final class SettingsActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    static final String EXTRA_PAGE = "settings_page";
    private static final String PAGE_ROOT = "root";
    private static final String PAGE_ACCOUNTS = "accounts";
    private static final String PAGE_APPEARANCE = "appearance";
    private static final String PAGE_REFRESH_USAGE = "refresh_usage";
    private static final String PAGE_RESET_CREDITS = "reset_credits";
    private static final String PAGE_NOTIFICATIONS = "notifications";
    private static final String PAGE_NOW_BAR = "now_bar";
    private static final String PAGE_APP_SESSIONS = "app_sessions";
    private static final String PAGE_UPDATES = "updates";
    private static final String PAGE_TRANSFER = "transfer";
    private static final String PAGE_PRIVACY = "privacy";
    private static final String PAGE_DIAGNOSTICS = "diagnostics";

    static Intent diagnosticsIntent(Context context) {
        return new Intent(context, SettingsActivity.class)
                .putExtra(EXTRA_PAGE, PAGE_DIAGNOSTICS);
    }

    // finish() has already run; overrideActivityTransition (API 34) must be set before the transition starts.
    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle bundle) {
        Ui.applySelectedTheme(this);
        super.onCreate(bundle);
        AppPreferences.setAppStyle(this, WidgetOptions.SURFACE_ONE_UI);
        String page = normalizePage(getIntent().getStringExtra(EXTRA_PAGE));
        if (AppPreferences.isLiquidGlassDesign(this)) {
            // Liquid Glass Settings are glass screens in the main activity.
            startActivity(new Intent(this, MainActivity.class)
                    .putExtra(GlassApp.EXTRA_SETTINGS_PAGE, page)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        if (AppPreferences.isMaterialExpressiveDesign(this)) {
            // Material 3 Expressive draws the same preferences with Material views.
            this.expressive = new ExpressiveSettings(this, page, pageTitle(page));
            return;
        }
        Ui.installSettingsPage(this, pageTitle(page));
        if (bundle == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.settings_fragment, SettingsFragment.newInstance(page))
                    .commit();
        }
    }

    private ExpressiveSettings expressive;

    @Override
    protected void onResume() {
        super.onResume();
        if (PAGE_UPDATES.equals(normalizePage(getIntent().getStringExtra(EXTRA_PAGE)))) {
            // Check now here shows the update on this page; no notification on top of it.
            UpdateNotificationManager.screenResumed(this, () -> true);
        }
        if (this.expressive != null) {
            // Values can change on pages opened from here; draw after the fragment's own onResume.
            getWindow().getDecorView().post(this.expressive::render);
        }
    }

    @Override
    protected void onPause() {
        UpdateNotificationManager.screenPaused(this);
        super.onPause();
    }

    static String normalizePage(String page) {
        if (PAGE_ACCOUNTS.equals(page)
                || PAGE_APPEARANCE.equals(page)
                || PAGE_REFRESH_USAGE.equals(page)
                || PAGE_RESET_CREDITS.equals(page)
                || PAGE_NOTIFICATIONS.equals(page)
                || PAGE_NOW_BAR.equals(page)
                || PAGE_APP_SESSIONS.equals(page)
                || PAGE_UPDATES.equals(page)
                || PAGE_PRIVACY.equals(page)) {
            return page;
        }
        // Backup & transfer and Diagnostics are sections of Privacy & data now.
        if (PAGE_TRANSFER.equals(page) || PAGE_DIAGNOSTICS.equals(page)) {
            return PAGE_PRIVACY;
        }
        return PAGE_ROOT;
    }

    static String pageTitle(String page) {
        switch (page) {
            case PAGE_ACCOUNTS:
                return "Accounts";
            case PAGE_APPEARANCE:
                return "Appearance";
            case PAGE_REFRESH_USAGE:
                return "Dashboard";
            case PAGE_RESET_CREDITS:
                return "Reset credits";
            case PAGE_NOTIFICATIONS:
                return "Notifications";
            case PAGE_NOW_BAR:
                return "Live notification";
            case PAGE_APP_SESSIONS:
                return "While using AI apps";
            case PAGE_UPDATES:
                return "Updates";
            case PAGE_PRIVACY:
                return "Privacy & data";
            case PAGE_ROOT:
            default:
                return "Settings";
        }
    }

    // One UI's lint detector only associates this fragment with preferences_settings.xml.
    // This fragment intentionally loads one of several page-specific preference resources.
    @SuppressLint("FindPreferenceKeyNotFound")
    // The settings pages still ask for permissions and documents with request codes and
    // onActivityResult; moving them to registerForActivityResult is its own change.
    @SuppressWarnings("deprecation")
    public static final class SettingsFragment extends PreferenceFragmentCompat {
        private static final String ARG_PAGE = "page";
        private static final int REQUEST_EXPORT_TRANSFER = 9201;
        private static final int REQUEST_IMPORT_TRANSFER = 9202;
        private static final int REQUEST_EXPORT_DIAGNOSTICS = 9203;

        private String page = PAGE_ROOT;
        private Preference expiryTimesPreference;
        private Preference permissionPreference;
        private Preference testNotificationPreference;
        private PreferenceCategory notificationResetCreditCategory;
        private PreferenceCategory notificationTroubleshootingCategory;
        private ListPreference notificationStylePreference;
        private SwitchPreferenceCompat nowBarMonitorPreference;
        private SwitchPreferenceCompat nowBarAutoStartPreference;
        private SwitchPreferenceCompat nowBarAcceleratedPreference;
        private ListPreference nowBarDisplayModePreference;
        private ListPreference nowBarPercentModePreference;
        private ListPreference usagePaceSensitivityPreference;
        private Preference nowBarPermissionPreference;
        private SwitchPreferenceCompat automaticUpdatePreference;
        private ListPreference updateChannelPreference;
        private ListPreference updateIntervalPreference;
        private SwitchPreferenceCompat notifyUpdatePreference;
        private boolean pendingExportAppSettings;
        private boolean pendingExportNotifications;
        private boolean pendingExportNowBar;
        private boolean pendingExportAuthentication;
        private SettingsTransfer.Document pendingImportDocument;

        static SettingsFragment newInstance(String page) {
            SettingsFragment fragment = new SettingsFragment();
            Bundle arguments = new Bundle();
            arguments.putString(ARG_PAGE, normalizePage(page));
            fragment.setArguments(arguments);
            return fragment;
        }

        @Override
        public void onCreatePreferences(Bundle bundle, String rootKey) {
            getPreferenceManager().setSharedPreferencesName("codex_meter_settings_v1");
            page = normalizePage(getArguments() == null
                    ? null : getArguments().getString(ARG_PAGE));
            switch (page) {
                case PAGE_ACCOUNTS:
                    addPreferencesFromResource(R.xml.preferences_settings_accounts);
                    bindAccounts();
                    break;
                case PAGE_APPEARANCE:
                    addPreferencesFromResource(R.xml.preferences_settings_appearance);
                    bindAppearance();
                    break;
                case PAGE_REFRESH_USAGE:
                    addPreferencesFromResource(R.xml.preferences_settings_refresh_usage);
                    bindRefresh();
                    bindUsagePace();
                    bindModelSpeed();
                    bindPriority();
                    break;
                case PAGE_RESET_CREDITS:
                    addPreferencesFromResource(R.xml.preferences_settings_reset_credits);
                    bindResetCredits();
                    break;
                case PAGE_NOTIFICATIONS:
                    addPreferencesFromResource(R.xml.preferences_settings_notifications);
                    bindNotifications();
                    break;
                case PAGE_NOW_BAR:
                    addPreferencesFromResource(R.xml.preferences_settings_now_bar);
                    bindNowBar();
                    break;
                case PAGE_APP_SESSIONS:
                    addPreferencesFromResource(R.xml.preferences_settings_app_sessions);
                    bindAppSessions();
                    break;
                case PAGE_UPDATES:
                    addPreferencesFromResource(R.xml.preferences_settings_updates);
                    bindUpdates();
                    break;
                case PAGE_PRIVACY:
                    addPreferencesFromResource(R.xml.preferences_settings_privacy);
                    bindTransfer();
                    bindDiagnostics();
                    break;
                case PAGE_ROOT:
                default:
                    addPreferencesFromResource(R.xml.preferences_settings);
                    bindRoot();
                    break;
            }
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
                return;
            }
            Uri uri = data.getData();
            if (requestCode == REQUEST_EXPORT_TRANSFER) {
                finishExport(uri);
            } else if (requestCode == REQUEST_IMPORT_TRANSFER) {
                beginImport(uri);
            } else if (requestCode == REQUEST_EXPORT_DIAGNOSTICS) {
                finishDiagnosticExport(uri);
            }
        }

        @Override
        public void onViewCreated(View view, Bundle bundle) {
            super.onViewCreated(view, bundle);
            if (AppPreferences.isOneUi9Design(requireContext())
                    || AppPreferences.isLiquidGlassDesign(requireContext())) {
                // One UI 9 and Liquid Glass: the list runs edge to edge under the floating toolbar and fades, so
                // it has no backdrop of its own and no rounded list edges; each row group keeps
                // its own card.
                view.setBackgroundColor(Color.TRANSPARENT);
                PreferenceListCorners.drop(this);
            } else {
                view.setBackgroundColor(Ui.background(requireContext(), Ui.isDark(requireContext())));
            }
        }

        /** The live monitor's summary follows its real state: the service posts, reposts and stops it later. */
        private final android.content.SharedPreferences.OnSharedPreferenceChangeListener nowBarChanged =
                (prefs, key) -> updateNowBarSummary();

        @Override
        public void onStart() {
            super.onStart();
            NowBarManager.addStateListener(requireContext(), nowBarChanged);
        }

        @Override
        public void onStop() {
            NowBarManager.removeStateListener(requireContext(), nowBarChanged);
            super.onStop();
        }

        @Override
        public void onResume() {
            super.onResume();
            if (PAGE_ROOT.equals(page)) {
                updateRootSummaries();
            } else if (PAGE_ACCOUNTS.equals(page)) {
                bindAccounts();
            } else if (PAGE_NOTIFICATIONS.equals(page)) {
                updatePermissionSummary();
            } else if (PAGE_NOW_BAR.equals(page)) {
                if (!NowBarManager.refreshActiveNotificationContract(requireContext())) {
                    Toast.makeText(requireContext(),
                            "Could not refresh the live notification, so the monitor was stopped.",
                            Toast.LENGTH_LONG).show();
                }
                updateNowBarSummary();
            } else if (PAGE_APP_SESSIONS.equals(page)) {
                updateAppSessions();
            } else if (PAGE_UPDATES.equals(page)) {
                updateUpdateSummary();
            } else if (PAGE_PRIVACY.equals(page)) {
                updateDiagnosticSummary();
            } else if (PAGE_RESET_CREDITS.equals(page)) {
                updateResetStatus();
            }
        }

        private void bindRoot() {
            findPreference("settings_providers").setOnPreferenceClickListener(preference -> {
                Ui.startSecondaryActivity(requireActivity(), ProvidersActivity.class);
                return true;
            });
            bindPageLink("settings_appearance", PAGE_APPEARANCE);
            bindPageLink("settings_refresh_usage", PAGE_REFRESH_USAGE);
            bindPageLink("settings_reset_credits", PAGE_RESET_CREDITS);
            bindPageLink("settings_notifications", PAGE_NOTIFICATIONS);
            bindPageLink("settings_now_bar", PAGE_NOW_BAR);
            findPreference("settings_lock_widgets").setOnPreferenceClickListener(preference -> {
                Ui.startSecondaryActivity(requireActivity(), LockWidgetsActivity.class);
                return true;
            });
            bindPageLink("settings_updates", PAGE_UPDATES);
            bindPageLink("settings_privacy", PAGE_PRIVACY);
            findPreference("about_codex_meter").setOnPreferenceClickListener(preference -> {
                Ui.startSecondaryActivity(requireActivity(), AboutActivity.class);
                return true;
            });
            updateRootSummaries();
        }

        private void bindPageLink(String key, String targetPage) {
            findPreference(key).setOnPreferenceClickListener(preference -> {
                DiagnosticLog.info(requireContext(), "user", "settings_page_opened",
                        "page", targetPage);
                startActivity(new Intent(requireContext(), SettingsActivity.class)
                        .putExtra(EXTRA_PAGE, targetPage));
                return true;
            });
        }

        private void bindDiagnostics() {
            SwitchPreferenceCompat enabled = findPreference("diagnostic_logging_enabled");
            enabled.setPersistent(false);
            enabled.setChecked(DiagnosticLog.isEnabled(requireContext()));
            enabled.setOnPreferenceChangeListener((preference, value) -> {
                boolean loggingEnabled = (Boolean) value;
                DiagnosticLog.setEnabled(requireContext(), loggingEnabled);
                enabled.setChecked(loggingEnabled);
                updateDiagnosticSummary();
                Toast.makeText(requireContext(), loggingEnabled
                                ? "Diagnostic tracing enabled."
                                : "Diagnostic tracing disabled. Saved logs were kept.",
                        Toast.LENGTH_LONG).show();
                return true;
            });
            findPreference("export_diagnostic_logs").setOnPreferenceClickListener(preference -> {
                launchDiagnosticExport();
                return true;
            });
            findPreference("clear_diagnostic_logs").setOnPreferenceClickListener(preference -> {
                new AppDialog(requireContext())
                        .setTitle("Clear diagnostic logs?")
                        .setMessage("This permanently deletes all saved diagnostic events.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Clear", (dialog, which) -> {
                            DiagnosticLog.clear(requireContext());
                            updateDiagnosticSummary();
                            Toast.makeText(requireContext(), "Diagnostic logs cleared.",
                                    Toast.LENGTH_SHORT).show();
                        })
                        .show();
                return true;
            });
            updateDiagnosticSummary();
        }

        private void updateDiagnosticSummary() {
            if (!PAGE_PRIVACY.equals(page) || getContext() == null) {
                return;
            }
            boolean enabled = DiagnosticLog.isEnabled(requireContext());
            SwitchPreferenceCompat toggle = findPreference("diagnostic_logging_enabled");
            if (toggle != null) {
                toggle.setChecked(enabled);
            }
            DiagnosticLog.Stats stats = DiagnosticLog.stats(requireContext());
            Preference status = findPreference("diagnostic_log_status");
            status.setSummary((enabled ? "Tracing on" : "Tracing off")
                    + " · " + DiagnosticLog.formatBytes(stats.bytes)
                    + (stats.files == 1 ? " in 1 file" : " across " + stats.files + " files"));
            findPreference("export_diagnostic_logs").setEnabled(stats.hasLogs());
            findPreference("clear_diagnostic_logs").setEnabled(stats.hasLogs());
        }

        private void launchDiagnosticExport() {
            DiagnosticLog.Stats stats = DiagnosticLog.stats(requireContext());
            if (!stats.hasLogs()) {
                Toast.makeText(requireContext(), "There are no diagnostic logs to export.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/x-ndjson")
                    .putExtra(Intent.EXTRA_TITLE, "codex-meter-diagnostics-" + stamp + ".jsonl");
            try {
                startActivityForResult(create, REQUEST_EXPORT_DIAGNOSTICS);
            } catch (RuntimeException exception) {
                DiagnosticLog.error(requireContext(), "diagnostics", "export_picker_failed",
                        exception);
                Toast.makeText(requireContext(),
                        "No file picker is available to export diagnostic logs.",
                        Toast.LENGTH_LONG).show();
            }
        }

        private void finishDiagnosticExport(Uri uri) {
            try {
                DiagnosticLog.export(requireContext(), uri);
                updateDiagnosticSummary();
                Toast.makeText(requireContext(),
                        "Diagnostic logs exported. Review the file before sharing it.",
                        Toast.LENGTH_LONG).show();
            } catch (Exception exception) {
                DiagnosticLog.error(requireContext(), "diagnostics", "export_failed", exception);
                Toast.makeText(requireContext(),
                        "Could not export diagnostic logs: " + MainActivity.safeMessage(exception),
                        Toast.LENGTH_LONG).show();
            }
        }

        /** Settings › Providers' summary: how many tabs are on and how many accounts are connected. */
        static String providersSummary(Context context) {
            int connected = 0;
            for (UsageProvider provider : UsageProvider.values()) {
                if (ProviderAccounts.isSignedIn(context, provider)) connected++;
            }
            int on = ProviderPreferences.getEnabled(context).size();
            return on + " on · " + (connected == 0 ? "none signed in" : connected + " signed in");
        }

        private void updateRootSummaries() {
            if (!PAGE_ROOT.equals(page) || getContext() == null) return;
            Context context = requireContext();
            findPreference("settings_providers").setSummary(providersSummary(context));
            String theme = AppPreferences.getAppTheme(context);
            String themeLabel = WidgetOptions.THEME_SYSTEM.equals(theme)
                    ? "System default"
                    : WidgetOptions.THEME_DARK.equals(theme) ? "Dark" : "Light";
            findPreference("settings_appearance").setSummary(themeLabel
                    + " · " + designLabel(context));

            findPreference("settings_refresh_usage").setSummary(refreshSummary(context));
            findPreference("settings_reset_credits").setSummary(resetCreditsSummary(context));

            findPreference("settings_notifications").setSummary(
                    ResetAlertPreferences.enabled(context)
                            ? metricLabel(ResetAlertPreferences.getMetric(context))
                            + " at " + ResetAlertPreferences.getThreshold(context) + "%"
                            : "Off");
            findPreference("settings_now_bar").setSummary(nowBarRootSummary(context));

            int lockWidgets = SamsungLockWidgetSupport.placedWidgets(requireContext()).size();
            findPreference("settings_lock_widgets").setSummary(lockWidgets == 0
                    ? "None placed · choose providers for One UI lock widgets"
                    : (lockWidgets == 1 ? "1 widget" : lockWidgets + " widgets")
                            + " · choose providers and meters");

            GitHubRelease availableUpdate = UpdatePreferences.availableUpdate(requireContext());
            String channelSuffix = UpdateChannel.isAlpha(
                    UpdatePreferences.channel(requireContext())) ? " · Alpha channel" : "";
            findPreference("settings_updates").setSummary((availableUpdate != null
                    ? "v" + availableUpdate.version + " available"
                    : UpdatePreferences.automaticChecks(requireContext())
                    ? "Automatic · " + UpdateCheckFrequency.label(
                    UpdatePreferences.checkIntervalHours(requireContext()))
                    : "Automatic checks off") + channelSuffix);
        }

        /** "Automatic · every 2 hours now" or "Every 15 minutes". */
        private static String refreshSummary(Context context) {
            boolean automatic = AppPreferences.getAutomaticRefresh(context);
            int minutes = automatic ? RefreshScheduler.effectiveRefreshMinutes(context)
                    : AppPreferences.getRefreshMinutes(context);
            String every = minutes < 60 ? "every " + minutes + " minutes"
                    : minutes == 60 ? "every hour" : "every " + (minutes / 60) + " hours";
            return automatic ? "Automatic · " + every + " now"
                    : Character.toUpperCase(every.charAt(0)) + every.substring(1);
        }

        /** "Codex 2 · Claude Code none", only for the signed-in providers that have resets. */
        private static String resetCreditsSummary(Context context) {
            long now = System.currentTimeMillis();
            List<String> parts = new ArrayList<>();
            if (SecureTokenStore.isSignedIn(context, UsageProvider.CODEX)) {
                ResetCreditsSnapshot credits = AppPreferences.loadResetCredits(context);
                parts.add("Codex " + (credits == null ? "not checked"
                        : credits.availableCount <= 0 ? "none"
                        : String.valueOf(credits.availableCount)));
            }
            if (SecureTokenStore.isSignedIn(context, UsageProvider.CLAUDE_CODE)) {
                ClaudeSavedResets saved = ProviderPreferences.loadSavedResets(context,
                        UsageProvider.CLAUDE_CODE);
                int count = saved == null ? -1 : saved.availableCount(now);
                parts.add("Claude Code " + (saved == null ? "not checked"
                        : count <= 0 ? "none" : String.valueOf(count)));
            }
            return parts.isEmpty() ? "For Codex and Claude Code"
                    : android.text.TextUtils.join(" · ", parts);
        }

        /** What starts the Now Bar: "On now", or the automatic triggers that are on. */
        private static String nowBarRootSummary(Context context) {
            if (NowBarManager.isActive(context)) return "Showing now";
            List<String> triggers = new ArrayList<>();
            if (AppSessionPreferences.isEnabled(context)) triggers.add("in AI apps");
            if (NowBarPreferences.isAutoStartEnabled(context)) {
                triggers.add("at " + NowBarPreferences.getThreshold(context) + "%");
            }
            if (NowBarPreferences.isAcceleratedStartEnabled(context)) {
                triggers.add("when usage is fast");
            }
            if (triggers.isEmpty()) return "Start it yourself";
            String joined = triggers.size() == 1 ? triggers.get(0)
                    : android.text.TextUtils.join(", ", triggers.subList(0, triggers.size() - 1))
                            + " and " + triggers.get(triggers.size() - 1);
            return "Starts " + joined;
        }

        private static String metricLabel(String metric) {
            if ("five_hour".equals(metric)) return "5-hour";
            if ("weekly".equals(metric)) return "Weekly";
            return "Both limits";
        }

        /** "25% remaining on either limit": the one low-allowance level, as a phrase. */
        static String lowAllowanceLabel(Context context) {
            String metric = ResetAlertPreferences.getMetric(context);
            String scope = "five_hour".equals(metric) ? "the 5-hour limit"
                    : "weekly".equals(metric) ? "the weekly limit" : "either limit";
            int threshold = ResetAlertPreferences.getThreshold(context);
            return threshold >= 100 ? "any level on " + scope
                    : threshold + "% remaining on " + scope;
        }

        /**
         * Settings → Accounts: one card with the connected accounts in tab order, each as
         * "email · plan", and "Add account" as its last row. Tapping a connected row offers
         * sign out.
         */
        private void bindAccounts() {
            PreferenceCategory accounts = findPreference("accounts");
            if (accounts == null) return;
            Context context = requireContext();
            boolean dark = Ui.isDark(context);
            accounts.removeAll();
            for (UsageProvider provider : ProviderPreferences.getOrder(context)) {
                if (!ProviderAccounts.isSignedIn(context, provider)) continue;
                Preference row = new Preference(context);
                row.setKey("account_" + provider.id);
                row.setTitle(provider.displayName);
                row.setSummary(ProviderAccounts.summary(context, provider));
                row.setIcon(tinted(context, ProvidersActivity.iconRes(provider), dark));
                row.setOnPreferenceClickListener(preference -> {
                    confirmSignOut(provider);
                    return true;
                });
                accounts.addPreference(row);
            }
            Preference add = new Preference(context);
            add.setKey("account_add");
            add.setTitle("Add account");
            if (accounts.getPreferenceCount() == 0) {
                add.setSummary("Codex, Claude Code, Cursor, Copilot and more");
            }
            add.setIcon(tinted(context, R.drawable.ic_oui_add, dark));
            add.setOnPreferenceClickListener(preference -> {
                DiagnosticLog.info(context, "user", "add_account_opened");
                Ui.startSecondaryActivity(requireActivity(), AddAccountActivity.class);
                return true;
            });
            accounts.addPreference(add);
        }

        private static android.graphics.drawable.Drawable tinted(Context context, int res,
                boolean dark) {
            android.graphics.drawable.Drawable icon = androidx.core.content.ContextCompat
                    .getDrawable(context, res);
            if (icon == null) return null;
            icon = icon.mutate();
            icon.setTint(Ui.mainText(dark));
            return icon;
        }

        private void confirmSignOut(UsageProvider provider) {
            new AppDialog(requireContext())
                    .setTitle("Sign out of " + provider.accountName + "?")
                    .setMessage("This removes encrypted " + provider.accountName
                            + " tokens and cached " + provider.displayName
                            + " usage from this device. Other accounts stay signed in.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Sign out", (dialogInterface, which) -> {
                        Context app = requireContext().getApplicationContext();
                        android.app.Activity host = requireActivity();
                        MainActivity.housekeeping(() -> {
                            ProviderAccountSlots.signOutActive(app, provider);
                            host.runOnUiThread(() -> {
                                Toast.makeText(app, "Signed out of " + provider.accountName
                                        + ".", Toast.LENGTH_SHORT).show();
                                if (isAdded()) bindAccounts();
                            });
                        });
                    })
                    .create()
                    .show();
        }

        private void bindAppearance() {
            String selected = AppPreferences.getAppTheme(requireContext());
            boolean useSystem = WidgetOptions.THEME_SYSTEM.equals(selected);
            HorizontalRadioPreference theme = findPreference("app_theme");
            SwitchPreferenceCompat system = findPreference("theme_system_ui");
            SwitchPreferenceCompat materialYou = findPreference("material_you");
            system.setEnabled(true);
            // Keep "system" persisted while previewing the currently effective light/dark mode.
            theme.setPersistent(false);
            theme.setDividerEnabled(false);
            theme.setTouchEffectEnabled(false);
            theme.setValue(useSystem
                    ? (Ui.isDark(requireContext()) ? WidgetOptions.THEME_DARK : WidgetOptions.THEME_LIGHT)
                    : selected);
            theme.setEnabled(!useSystem);
            system.setChecked(useSystem);
            theme.setOnPreferenceChangeListener((preference, value) -> {
                AppPreferences.setAppTheme(requireContext(), String.valueOf(value));
                requireActivity().recreate();
                return true;
            });
            system.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                String current = Ui.isDark(requireContext()) ? WidgetOptions.THEME_DARK : WidgetOptions.THEME_LIGHT;
                AppPreferences.setAppTheme(requireContext(), enabled ? WidgetOptions.THEME_SYSTEM : current);
                // Liquid Glass redraws in place instead of recreating the activity, so this page is
                // not built again: unlock Light and Dark here, or they stay greyed out.
                theme.setValue(current);
                theme.setEnabled(!enabled);
                requireActivity().recreate();
                return true;
            });
            // Wallpaper colors (Android's dynamic color) only tints One UI and Material 3
            // Expressive, and needs Android 12: Liquid Glass keeps its own palette, so hide it there.
            materialYou.setVisible(android.os.Build.VERSION.SDK_INT >= 31
                    && !AppPreferences.isLiquidGlassDesign(requireContext()));
            materialYou.setPersistent(false);
            materialYou.setChecked(AppPreferences.isMaterialYouEnabled(requireContext()));
            materialYou.setOnPreferenceChangeListener((preference, value) -> {
                AppPreferences.setMaterialYouEnabled(requireContext(), (Boolean) value);
                WidgetRenderer.updateAll(requireContext());
                requireActivity().recreate();
                return true;
            });
            bindDesign();
            bindGlassLook();
        }

        private void bindDesign() {
            ListPreference design = findPreference("app_design_ui");
            design.setPersistent(false);
            if (!AppPreferences.isOneUi95Available()) {
                hideDesign(design, DesignIds.ONE_UI_9_5);
            }
            design.setValue(AppPreferences.getDesign(requireContext()));
            design.setSummary(designLabel(requireContext()));
            design.setOnPreferenceChangeListener((preference, value) -> {
                String choice = String.valueOf(value);
                if (choice.equals(AppPreferences.getDesign(requireContext()))) {
                    return false;
                }
                AppPreferences.setDesign(requireContext(), choice);
                // Widgets take the design's look (Material 3 Expressive's surface, Liquid Glass's glass).
                WidgetRenderer.updateAll(requireContext());
                design.setValue(choice);
                design.setSummary(designLabel(requireContext()));
                // Restart the whole app so every page is built fresh with the new design. setDesign
                // commits synchronously; posting lets the choice dialog finish closing first.
                Activity activity = requireActivity();
                getListView().post(() -> restartForDesign(activity));
                return false;
            });
        }

        /** Takes one design out of the App design list (One UI 9.5 while it is internal). */
        private static void hideDesign(ListPreference design, String id) {
            CharSequence[] entries = design.getEntries();
            CharSequence[] values = design.getEntryValues();
            java.util.List<CharSequence> keptEntries = new java.util.ArrayList<>();
            java.util.List<CharSequence> keptValues = new java.util.ArrayList<>();
            for (int i = 0; i < values.length; i++) {
                if (!id.contentEquals(values[i])) {
                    keptEntries.add(entries[i]);
                    keptValues.add(values[i]);
                }
            }
            design.setEntries(keptEntries.toArray(new CharSequence[0]));
            design.setEntryValues(keptValues.toArray(new CharSequence[0]));
        }

        /** The name of the current design, as Settings → Appearance lists it. */
        static String designLabel(Context context) {
            return DesignIds.label(AppPreferences.getDesign(context));
        }

        /**
         * Liquid Glass's own settings: its tint, haptics and Duo layout. Hidden in the
         * other designs.
         */
        private void bindGlassLook() {
            Context context = requireContext();
            PreferenceCategory category = findPreference("glass_look_category");
            if (category == null) {
                return;
            }
            boolean glass = AppPreferences.isLiquidGlassDesign(context);
            category.setVisible(glass);
            SeekBarPreference tint = findPreference(AppPreferences.KEY_GLASS_TINT);
            tint.setVisible(glass);
            tint.setSummary("From ultra clear to fully tinted");
            tint.setValue(AppPreferences.getGlassTintLevel(context));
            ListPreference haptics = findPreference(AppPreferences.KEY_HAPTICS);
            if (haptics != null) {
                haptics.setValue(AppPreferences.getHaptics(context));
                haptics.setOnPreferenceChangeListener((preference, value) -> {
                    AppPreferences.setHaptics(requireContext(), String.valueOf(value));
                    AppHaptics.apply(requireContext());
                    AppHaptics.tick(getView());
                    return true;
                });
            }
            ListPreference duo = findPreference(AppPreferences.KEY_GLASS_DUO_MODE);
            if (duo != null) {
                duo.setPersistent(false);
                duo.setValue(AppPreferences.getGlassDuoMode(context));
                duo.setSummary(duoSummary(AppPreferences.getGlassDuoMode(context)));
                duo.setOnPreferenceChangeListener((preference, value) -> {
                    String mode = String.valueOf(value);
                    AppPreferences.setGlassDuoMode(requireContext(), mode);
                    duo.setSummary(duoSummary(mode));
                    return true;
                });
            }
        }

        /** What the Duo layout choice does, under its row. */
        private static String duoSummary(String mode) {
            switch (mode) {
                case "off":
                    return "Off: the top bar and the bottom tab bar stay where they are";
                case "always":
                    return "On every screen, phones included: Back, the toolbar and the tabs stand in a column on the right edge";
                default:
                    return "On wide screens, such as an unfolded Galaxy Z Fold, Back, the toolbar and the tabs stand in a column on the right edge";
            }
        }

        /** Relaunches the app on Settings → Appearance in a fresh process. */
        // finish() has already run; overrideActivityTransition (API 34) must be set before the transition starts.
        @SuppressWarnings("deprecation")
        private static void restartForDesign(Activity activity) {
            Intent main = new Intent(activity, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            if (AppPreferences.isLiquidGlassDesign(activity)) {
                // Liquid Glass Settings live in the main activity: open it at Appearance.
                activity.startActivity(main.putExtra(GlassApp.EXTRA_SETTINGS_PAGE, PAGE_APPEARANCE));
            } else {
                Intent settings = new Intent(activity, SettingsActivity.class);
                Intent appearance = new Intent(activity, SettingsActivity.class)
                        .putExtra(EXTRA_PAGE, PAGE_APPEARANCE);
                activity.startActivities(new Intent[] {main, settings, appearance});
            }
            activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            activity.finishAffinity();
            Runtime.getRuntime().exit(0);
        }

        private void bindRefresh() {
            findPreference("dashboard_reorder_ui").setOnPreferenceClickListener(preference -> {
                pickDashboardToEdit();
                return true;
            });

            SwitchPreferenceCompat onLaunch = findPreference("refresh_on_launch");
            onLaunch.setEnabled(true);
            onLaunch.setChecked(AppPreferences.getRefreshOnLaunch(requireContext()));
            onLaunch.setOnPreferenceChangeListener((preference, value) -> {
                AppPreferences.setRefreshOnLaunch(requireContext(), (Boolean) value);
                return true;
            });

            // One list holds both the mode and the manual interval.
            ListPreference schedule = findPreference("refresh_schedule_ui");
            schedule.setPersistent(false);
            schedule.setValue(AppPreferences.getAutomaticRefresh(requireContext()) ? "automatic"
                    : String.valueOf(AppPreferences.getRefreshMinutes(requireContext())));
            schedule.setSummary(refreshSummary(requireContext()));
            schedule.setOnPreferenceChangeListener((preference, value) -> {
                String choice = String.valueOf(value);
                boolean automatic = "automatic".equals(choice);
                AppPreferences.setAutomaticRefresh(requireContext(), automatic);
                if (!automatic) {
                    AppPreferences.setRefreshMinutes(requireContext(), Integer.parseInt(choice));
                }
                RefreshScheduler.schedulePeriodic(requireContext());
                PhoneWearSync.pushSettings(requireContext());
                schedule.setValue(choice);
                schedule.setSummary(refreshSummary(requireContext()));
                return false;
            });
        }

        /** Edit dashboard: straight to the only tab, or ask which tab's cards to edit. */
        private void pickDashboardToEdit() {
            Context context = requireContext();
            List<UsageProvider> tabs = ProviderPreferences.getEnabled(context);
            if (tabs.size() <= 1) {
                openDashboardEditor(tabs.isEmpty()
                        ? ProviderPreferences.getSelected(context) : tabs.get(0));
                return;
            }
            String[] names = new String[tabs.size()];
            for (int i = 0; i < tabs.size(); i++) names[i] = tabs.get(i).displayName;
            new AppDialog(context)
                    .setTitle("Edit which dashboard?")
                    .setItems(names, (dialog, which) -> openDashboardEditor(tabs.get(which)))
                    .setNegativeButton("Cancel", null)
                    .show();
        }

        private void openDashboardEditor(UsageProvider provider) {
            Ui.startSecondaryActivity(requireActivity(),
                    new Intent(requireActivity(), DashboardReorderActivity.class).putExtra(
                            DashboardReorderActivity.EXTRA_PROVIDER, provider.id));
        }

        /** Providers with banked resets, in the order their sections appear. */
        private static final UsageProvider[] RESET_PROVIDERS = {
                UsageProvider.CODEX, UsageProvider.CLAUDE_CODE};

        /**
         * Reset credits: one section per provider with banked resets, all from the same
         * template. Rows that only matter once their switch is on stay hidden until then.
         */
        private void bindResetCredits() {
            for (UsageProvider provider : RESET_PROVIDERS) {
                bindResetSection(provider);
            }
            updateResetStatus();
        }

        private static String resetKey(UsageProvider provider, String row) {
            return "reset_" + provider.id + "_" + row;
        }

        private void bindResetSection(UsageProvider provider) {
            Context context = getPreferenceManager().getContext();
            PreferenceCategory section = new PreferenceCategory(context);
            section.setKey(resetKey(provider, "section"));
            section.setTitle(provider.displayName);
            section.setIconSpaceReserved(false);
            getPreferenceScreen().addPreference(section);

            Preference status = new Preference(context);
            status.setKey(resetKey(provider, "status"));
            status.setTitle("Your resets");
            status.setIconSpaceReserved(false);
            status.setOnPreferenceClickListener(preference -> {
                if (!SecureTokenStore.isSignedIn(requireContext(), provider)) return true;
                Ui.startSecondaryActivity(requireActivity(),
                        ResetCreditActivity.intent(requireContext(), provider));
                return true;
            });
            section.addPreference(status);

            SwitchPreferenceCompat expiry = new SwitchPreferenceCompat(context);
            expiry.setKey(resetKey(provider, "expiry"));
            expiry.setTitle("Use before they expire");
            expiry.setPersistent(false);
            expiry.setIconSpaceReserved(false);
            section.addPreference(expiry);
            ListPreference lead = new ListPreference(context);
            lead.setKey(resetKey(provider, "expiry_lead"));
            lead.setTitle("When to use it");
            lead.setDialogTitle("When to use it");
            lead.setEntries(R.array.settings_reset_auto_lead_entries);
            lead.setEntryValues(R.array.settings_reset_auto_lead_values);
            lead.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            lead.setPersistent(false);
            lead.setIconSpaceReserved(false);
            section.addPreference(lead);

            SwitchPreferenceCompat low = new SwitchPreferenceCompat(context);
            low.setKey(resetKey(provider, "low"));
            low.setTitle("Use when running low");
            low.setPersistent(false);
            low.setIconSpaceReserved(false);
            section.addPreference(low);
            ListPreference threshold = new ListPreference(context);
            threshold.setKey(resetKey(provider, "threshold"));
            threshold.setTitle("Use when remaining reaches");
            threshold.setDialogTitle("Use when remaining reaches");
            threshold.setEntries(R.array.settings_reset_auto_threshold_entries);
            threshold.setEntryValues(R.array.settings_reset_auto_threshold_values);
            threshold.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            threshold.setPersistent(false);
            threshold.setIconSpaceReserved(false);
            section.addPreference(threshold);
            ListPreference fiveHourWait = waitPreference(context, provider, false);
            section.addPreference(fiveHourWait);
            ListPreference weeklyWait = waitPreference(context, provider, true);
            section.addPreference(weeklyWait);
            Preference refillWait = new Preference(context);
            refillWait.setKey(resetKey(provider, "refill_wait"));
            refillWait.setTitle("Waiting for a refill");
            refillWait.setIconSpaceReserved(false);
            refillWait.setVisible(false);
            section.addPreference(refillWait);

            if (provider == UsageProvider.CLAUDE_CODE) {
                Preference check = new Preference(context);
                check.setKey(resetKey(provider, "check"));
                check.setTitle("Check with Anthropic");
                check.setSummary(CHECK_SUMMARY);
                check.setIconSpaceReserved(false);
                section.addPreference(check);
                bindClaudeResetCheck(check);
            }

            expiry.setChecked(ResetAlertPreferences.expiryAutoUseEnabled(context, provider));
            lead.setValue(String.valueOf(
                    ResetAlertPreferences.expiryAutoUseLeadMillis(context, provider)));
            lead.setVisible(expiry.isChecked());
            expiry.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                ResetAlertPreferences.setExpiryAutoUseEnabled(requireContext(), provider, enabled);
                lead.setVisible(enabled);
                rescheduleResetAutoUse(provider);
                return true;
            });
            lead.setOnPreferenceChangeListener((preference, value) -> {
                ResetAlertPreferences.setExpiryAutoUseLeadMillis(requireContext(), provider,
                        Long.parseLong(String.valueOf(value)));
                rescheduleResetAutoUse(provider);
                return true;
            });

            low.setChecked(ResetAlertPreferences.lowUsageAutoUseEnabled(context, provider));
            threshold.setValue(String.valueOf(
                    ResetAlertPreferences.lowUsageAutoUseThreshold(context, provider)));
            threshold.setVisible(low.isChecked());
            fiveHourWait.setVisible(low.isChecked());
            weeklyWait.setVisible(low.isChecked());
            low.setOnPreferenceChangeListener((preference, value) -> {
                if (!(Boolean) value) {
                    ResetAlertPreferences.setLowUsageAutoUseEnabled(requireContext(), provider,
                            false);
                    threshold.setVisible(false);
                    fiveHourWait.setVisible(false);
                    weeklyWait.setVisible(false);
                    updateResetStatus();
                    return true;
                }
                new AppDialog(requireContext())
                        .setTitle("Use resets automatically?")
                        .setMessage("Codex Meter will spend one banked reset when your 5-hour "
                                + "or weekly limit reaches the level you choose. It checks "
                                + "after each refresh and waits instead when that limit "
                                + "refills on its own soon (15 minutes unless you change it "
                                + "below). Used resets cannot be undone.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Turn on", (dialog, which) -> {
                            ResetAlertPreferences.setLowUsageAutoUseEnabled(requireContext(),
                                    provider, true);
                            low.setChecked(true);
                            threshold.setVisible(true);
                            fiveHourWait.setVisible(true);
                            weeklyWait.setVisible(true);
                            updateResetStatus();
                        })
                        .show();
                return false;
            });
            threshold.setOnPreferenceChangeListener((preference, value) -> {
                ResetAlertPreferences.setLowUsageAutoUseThreshold(requireContext(), provider,
                        Integer.parseInt(String.valueOf(value)));
                return true;
            });
        }

        /** "Wait for a weekly refill": the running-low rule's wait for one limit. */
        private ListPreference waitPreference(Context context, UsageProvider provider,
                boolean weekly) {
            int[] options = weekly ? ResetCreditLowUsageAutoUse.WEEKLY_WAIT_OPTIONS
                    : ResetCreditLowUsageAutoUse.FIVE_HOUR_WAIT_OPTIONS;
            String[] entries = new String[options.length];
            String[] values = new String[options.length];
            for (int index = 0; index < options.length; index++) {
                entries[index] = ResetCreditLowUsageAutoUse.waitLabel(options[index]);
                values[index] = String.valueOf(options[index]);
            }
            String title = weekly ? "Wait for a weekly refill"
                    : "Wait for a 5-hour refill";
            ListPreference wait = new ListPreference(context);
            wait.setKey(resetKey(provider, weekly ? "wait_weekly" : "wait_five_hour"));
            wait.setTitle(title);
            wait.setDialogTitle(title);
            wait.setEntries(entries);
            wait.setEntryValues(values);
            wait.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            wait.setPersistent(false);
            wait.setIconSpaceReserved(false);
            wait.setValue(String.valueOf(
                    ResetAlertPreferences.lowUsageWaitMinutes(context, provider, weekly)));
            wait.setOnPreferenceChangeListener((preference, value) -> {
                ResetAlertPreferences.setLowUsageWaitMinutes(requireContext(), provider, weekly,
                        Integer.parseInt(String.valueOf(value)));
                return true;
            });
            return wait;
        }

        /**
         * "Your weekly limit refills on its own tomorrow at 9:00 AM, so no reset was used.":
         * shown while a running-low use is held back for a limit that hasn't refilled yet.
         */
        static String refillWaitSummary(Context context,
                ResetAlertPreferences.RefillWait wait, long nowMillis) {
            return "Your " + wait.windowLabel + " limit refills on its own "
                    + UsageFormat.absolute(context, wait.resetAtMillis, nowMillis)
                    + ", so no reset was used.";
        }

        private void rescheduleResetAutoUse(UsageProvider provider) {
            if (provider == UsageProvider.CLAUDE_CODE) {
                ClaudeResetExpiryReceiver.schedule(requireContext());
            } else {
                ResetNotificationManager.onResetCreditExpiryAutoApplySettingsChanged(
                        requireContext(), AppPreferences.loadResetCredits(requireContext()));
            }
        }

        private void updateResetStatus() {
            Context context = requireContext();
            long now = System.currentTimeMillis();
            // Only providers the user is signed in to get a section, so a Claude-only account
            // doesn't open on an empty Codex block. Signed in to none: all of them, to sign in.
            boolean none = true;
            for (UsageProvider provider : RESET_PROVIDERS) {
                if (SecureTokenStore.isSignedIn(context, provider)) none = false;
            }
            for (UsageProvider provider : RESET_PROVIDERS) {
                boolean signedIn = SecureTokenStore.isSignedIn(context, provider);
                Preference section = findPreference(resetKey(provider, "section"));
                if (section != null) section.setVisible(signedIn || none);
                Preference refillWait = findPreference(resetKey(provider, "refill_wait"));
                if (refillWait != null) {
                    ResetAlertPreferences.RefillWait wait = signedIn
                            && ResetAlertPreferences.lowUsageAutoUseEnabled(context, provider)
                            ? ResetAlertPreferences.refillWait(context, provider, now) : null;
                    refillWait.setVisible(wait != null);
                    if (wait != null) refillWait.setSummary(refillWaitSummary(context, wait, now));
                }
                Preference status = findPreference(resetKey(provider, "status"));
                if (status == null) continue;
                if (provider == UsageProvider.CLAUDE_CODE) {
                    status.setSummary(claudeResetStatus(context, now));
                } else {
                    ResetCreditsSnapshot credits = AppPreferences.loadResetCredits(context);
                    status.setSummary(!signedIn ? "Sign in to view reset credits"
                            : credits == null ? "Not checked yet. Refresh the Codex tab."
                            : resetStatus(context, credits.availableCount,
                                    credits.nextExpiryMillis(now), now));
                }
            }
        }

        /** "Check with Anthropic": one fresh request, then the server's answer in a dialog. */
        private void bindClaudeResetCheck(Preference check) {
            check.setOnPreferenceClickListener(preference -> {
                Context context = requireContext().getApplicationContext();
                if (!SecureTokenStore.isSignedIn(context, UsageProvider.CLAUDE_CODE)) {
                    Toast.makeText(context, "Sign in to Claude Code first.",
                            Toast.LENGTH_SHORT).show();
                    return true;
                }
                preference.setEnabled(false);
                preference.setSummary("Checking\u2026");
                new Thread(() -> {
                    String report = ClaudeResetApi.check(context);
                    if (getActivity() == null) return;
                    requireActivity().runOnUiThread(() -> {
                        if (!isAdded()) return;
                        preference.setEnabled(true);
                        preference.setSummary(CHECK_SUMMARY);
                        updateResetStatus();
                        new AppDialog(requireContext())
                                .setTitle("Claude Code resets")
                                .setMessage(report)
                                .setPositiveButton("Close", null)
                                .setNeutralButton("Copy", (dialog, which) -> {
                                    android.content.ClipboardManager clipboard =
                                            (android.content.ClipboardManager) requireContext()
                                                    .getSystemService(Context.CLIPBOARD_SERVICE);
                                    if (clipboard != null) {
                                        clipboard.setPrimaryClip(android.content.ClipData
                                                .newPlainText("Claude Code resets", report));
                                    }
                                })
                                .show();
                    });
                }, "claude-reset-check").start();
                return true;
            });
        }

        private static final String CHECK_SUMMARY =
                "Ask Anthropic now and show what it reports";

        private static String claudeResetStatus(Context context, long now) {
            if (!SecureTokenStore.isSignedIn(context, UsageProvider.CLAUDE_CODE)) {
                return "Sign in to view reset credits";
            }
            ClaudeSavedResets saved = ProviderPreferences.loadSavedResets(context,
                    UsageProvider.CLAUDE_CODE);
            if (ClaudeSavedResets.needsClaudeCodeSignIn(ProviderPreferences.getGrantedScope(
                    context, UsageProvider.CLAUDE_CODE))) {
                return "Sign out of Claude Code and sign in again to turn on resets";
            }
            if (saved == null) {
                return "Not checked yet. Tap Check with Anthropic below.";
            }
            if (!saved.eligible && saved.availableCount(now) <= 0) {
                return "Anthropic is not offering resets to this account here"
                        + (saved.ineligibleReason.isEmpty() ? ""
                                : " (" + saved.ineligibleReason.replace('_', ' ') + ")");
            }
            ResetCreditsSnapshot credits = saved.toResetCreditsSnapshot(now);
            String status = resetStatus(context, credits.availableCount,
                    credits.nextExpiryMillis(now), now);
            if (credits.availableCount > 0) {
                status = status.replaceFirst("^\\d+ resets? available", saved.availableTitle(now));
            }
            if (credits.availableCount > 0 && saved.usableGrant(now) == null) {
                status += "\n" + saved.unavailableMessage(now);
            }
            return status;
        }

        private static String resetStatus(Context context, int available, long nextExpiry,
                long now) {
            String count = available <= 0 ? "No resets available"
                    : available == 1 ? "1 reset available" : available + " resets available";
            if (available <= 0 || nextExpiry <= 0L) return count;
            return count + " · Next expires " + UsageFormat.absolute(context, nextExpiry, now);
        }

        private void bindPriority() {
            SwitchPreferenceCompat view = findPreference("priority_view_ui");
            EditTextPreference name = findPreference("priority_name_ui");
            SwitchPreferenceCompat written = findPreference("priority_written_summary_ui");
            if (view == null || name == null || written == null) {
                return;
            }
            Context context = requireContext();
            view.setPersistent(false);
            view.setChecked(PriorityPrefs.isViewEnabled(context));
            name.setPersistent(false);
            name.setText(PrioritySummary.name(context));
            name.setSummary(nameSummary(PrioritySummary.name(context)));
            written.setPersistent(false);
            written.setChecked(PrioritySummary.isEnabled(context));
            written.setSummary("Off unless you turn it on. Asks an OpenCode free model, about once or "
                    + "twice a day, to word the summary from the card types, provider names and states "
                    + "only: never your name, prompts, code, usage numbers or sign-ins. OpenCode "
                    + "currently keeps its free models for its own app, so you may keep seeing the "
                    + "summary written on this phone.");
            name.setVisible(view.isChecked());
            written.setVisible(view.isChecked());
            view.setOnPreferenceChangeListener((preference, value) -> {
                boolean on = (Boolean) value;
                PriorityPrefs.setViewEnabled(requireContext(), on);
                name.setVisible(on);
                written.setVisible(on);
                return true;
            });
            name.setOnPreferenceChangeListener((preference, value) -> {
                String text = String.valueOf(value).trim();
                PrioritySummary.setName(requireContext(), text);
                name.setSummary(nameSummary(text));
                return true;
            });
            written.setOnPreferenceChangeListener((preference, value) -> {
                PrioritySummary.setEnabled(requireContext(), (Boolean) value);
                return true;
            });
        }

        private static String nameSummary(String name) {
            return name == null || name.isEmpty() ? "Optional. Stays on this phone."
                    : name + " · stays on this phone";
        }

        private void bindModelSpeed() {
            SwitchPreferenceCompat speed = findPreference("model_speed_reference_ui");
            if (speed == null) {
                return;
            }
            speed.setPersistent(false);
            speed.setChecked(ModelSpeedStore.isVisible(requireContext(), UsageProvider.CODEX)
                    || ModelSpeedStore.isVisible(requireContext(), UsageProvider.CLAUDE_CODE)
                    || ModelSpeedStore.isVisible(requireContext(), UsageProvider.GROK));
            speed.setOnPreferenceChangeListener((preference, value) -> {
                boolean on = (Boolean) value;
                for (UsageProvider p : new UsageProvider[] {UsageProvider.CODEX,
                        UsageProvider.CLAUDE_CODE, UsageProvider.GROK}) {
                    ModelSpeedStore.setHidden(requireContext(), p, !on);
                }
                return true;
            });
        }

        private void bindUsagePace() {
            SwitchPreferenceCompat enabled = findPreference("usage_pace_enabled_ui");
            enabled.setPersistent(false);
            enabled.setChecked(UsagePacePreferences.isEnabled(requireContext()));

            usagePaceSensitivityPreference = findPreference("usage_pace_sensitivity_ui");
            usagePaceSensitivityPreference.setPersistent(false);
            usagePaceSensitivityPreference.setValue(
                    UsagePacePreferences.getSensitivity(requireContext()));
            usagePaceSensitivityPreference.setVisible(
                    UsagePacePreferences.isEnabled(requireContext()));

            enabled.setOnPreferenceChangeListener((preference, value) -> {
                boolean isEnabled = (Boolean) value;
                UsagePacePreferences.setEnabled(requireContext(), isEnabled);
                usagePaceSensitivityPreference.setVisible(isEnabled);
                updateNowBarAcceleratedEnabledState();
                NowBarManager.onPaceSettingsChanged(requireContext());
                return true;
            });
            usagePaceSensitivityPreference.setOnPreferenceChangeListener((preference, value) -> {
                String sensitivity = UsagePace.normalizeSensitivity(String.valueOf(value));
                UsagePacePreferences.setSensitivity(requireContext(), sensitivity);
                usagePaceSensitivityPreference.setValue(sensitivity);
                updateNowBarAcceleratedEnabledState();
                NowBarManager.onPaceSettingsChanged(requireContext());
                return true;
            });
        }

        private void bindUpdates() {
            updateChannelPreference = findPreference("update_channel_ui");
            updateChannelPreference.setPersistent(false);
            updateChannelPreference.setValue(UpdatePreferences.channel(requireContext()));
            updateChannelPreference.setOnPreferenceChangeListener((preference, value) -> {
                String channel = UpdateChannel.normalize(String.valueOf(value));
                if (channel.equals(UpdatePreferences.channel(requireContext()))) {
                    return true;
                }
                if (UpdateChannel.ALPHA.equals(channel)) {
                    new AppDialog(requireContext())
                            .setTitle("Switch to the alpha channel?")
                            .setMessage("Alpha builds ship faster with less testing and may be "
                                    + "unstable. They use the same signing key and version code "
                                    + "as stable releases, so switching back to stable later is "
                                    + "one in-place install with no uninstalling or data loss.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Use alpha", (dialog, which) ->
                                    applyUpdateChannel(UpdateChannel.ALPHA))
                            .show();
                    return false;
                }
                applyUpdateChannel(UpdateChannel.STABLE);
                return true;
            });

            automaticUpdatePreference = findPreference("automatic_update_checks_ui");
            automaticUpdatePreference.setPersistent(false);
            automaticUpdatePreference.setChecked(UpdatePreferences.automaticChecks(requireContext()));
            automaticUpdatePreference.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                UpdatePreferences.setAutomaticChecks(requireContext(), enabled);
                if (enabled) {
                    ReleaseUpdateScheduler.ensureScheduled(requireContext());
                } else {
                    ReleaseUpdateScheduler.cancel(requireContext());
                    if (notifyUpdatePreference != null) {
                        notifyUpdatePreference.setChecked(false);
                    }
                }
                updateAutomaticUpdateEnabledState();
                updateAutomaticUpdateSummary();
                return true;
            });

            updateIntervalPreference = findPreference("update_check_interval_ui");
            updateIntervalPreference.setPersistent(false);
            updateIntervalPreference.setValue(
                    String.valueOf(UpdatePreferences.checkIntervalHours(requireContext())));
            updateIntervalPreference.setOnPreferenceChangeListener((preference, value) -> {
                int hours = UpdateCheckFrequency.normalize(Integer.parseInt(String.valueOf(value)));
                UpdatePreferences.setCheckIntervalHours(requireContext(), hours);
                updateIntervalPreference.setValue(String.valueOf(hours));
                ReleaseUpdateScheduler.ensureScheduled(requireContext());
                updateAutomaticUpdateSummary();
                return true;
            });

            notifyUpdatePreference = findPreference("notify_update_available_ui");
            notifyUpdatePreference.setPersistent(false);
            notifyUpdatePreference.setChecked(
                    UpdatePreferences.notifyUpdatesEnabled(requireContext()));
            notifyUpdatePreference.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                if (enabled && !ensureUpdateNotificationPermission()) {
                    return false;
                }
                UpdatePreferences.setNotifyUpdatesEnabled(requireContext(), enabled);
                if (enabled) {
                    UpdateNotificationManager.ensureChannel(requireContext());
                    UpdateNotificationManager.onReleasesUpdated(requireContext());
                }
                return true;
            });

            findPreference("check_for_updates").setOnPreferenceClickListener(preference -> {
                startActivity(new Intent(requireContext(), UpdateActivity.class)
                        .putExtra(UpdateActivity.EXTRA_FORCE_CHECK, true));
                return true;
            });
            findPreference("release_history").setOnPreferenceClickListener(preference -> {
                Ui.startSecondaryActivity(requireActivity(), ReleaseHistoryActivity.class);
                return true;
            });
            updateAutomaticUpdateEnabledState();
            updateAutomaticUpdateSummary();
            updateUpdateSummary();
        }

        private void applyUpdateChannel(String channel) {
            UpdatePreferences.setChannel(requireContext(), channel);
            if (updateChannelPreference != null) {
                updateChannelPreference.setValue(channel);
            }
            updateUpdateSummary();
            startActivity(new Intent(requireContext(), UpdateActivity.class)
                    .putExtra(UpdateActivity.EXTRA_FORCE_CHECK, true));
        }

        private void updateAutomaticUpdateEnabledState() {
            boolean enabled = UpdatePreferences.automaticChecks(requireContext());
            if (updateIntervalPreference != null) {
                updateIntervalPreference.setEnabled(enabled);
            }
            if (notifyUpdatePreference != null) {
                notifyUpdatePreference.setEnabled(enabled);
                if (!enabled) {
                    notifyUpdatePreference.setChecked(false);
                }
            }
        }

        private void updateAutomaticUpdateSummary() {
            if (automaticUpdatePreference == null || getContext() == null) {
                return;
            }
            if (!UpdatePreferences.automaticChecks(requireContext())) {
                automaticUpdatePreference.setSummary("Automatic GitHub release checks are off");
                return;
            }
            automaticUpdatePreference.setSummary(UpdateCheckFrequency.summary(
                    UpdatePreferences.checkIntervalHours(requireContext())));
        }

        private boolean ensureUpdateNotificationPermission() {
            if (Build.VERSION.SDK_INT >= 33
                    && requireContext().checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8603);
                Toast.makeText(requireContext(),
                        "Allow notifications, then enable update alerts again.",
                        Toast.LENGTH_LONG).show();
                return false;
            }
            NotificationManager manager = (NotificationManager) requireContext()
                    .getSystemService(NOTIFICATION_SERVICE);
            if (manager != null && manager.areNotificationsEnabled()) {
                return true;
            }
            Toast.makeText(requireContext(),
                    "Enable app notifications, then turn on update alerts again.",
                    Toast.LENGTH_LONG).show();
            return false;
        }

        private void updateUpdateSummary() {
            if (getContext() == null) {
                return;
            }
            if (automaticUpdatePreference != null) {
                automaticUpdatePreference.setChecked(
                        UpdatePreferences.automaticChecks(requireContext()));
            }
            if (updateIntervalPreference != null) {
                updateIntervalPreference.setValue(
                        String.valueOf(UpdatePreferences.checkIntervalHours(requireContext())));
            }
            if (notifyUpdatePreference != null) {
                notifyUpdatePreference.setChecked(
                        UpdatePreferences.notifyUpdatesEnabled(requireContext()));
            }
            if (updateChannelPreference != null) {
                updateChannelPreference.setValue(UpdatePreferences.channel(requireContext()));
            }
            updateAutomaticUpdateEnabledState();
            updateAutomaticUpdateSummary();
        }

        private void bindNotifications() {
            notificationResetCreditCategory =
                    findPreference("notification_reset_credit_category");
            notificationTroubleshootingCategory =
                    findPreference("notification_troubleshooting_category");
            SwitchPreferenceCompat allow = findPreference("notifications_allowed_ui");
            allow.setEnabled(true);
            allow.setChecked(ResetAlertPreferences.enabled(requireContext()));
            allow.setOnPreferenceChangeListener((preference, value) -> {
                setNotificationsEnabled((Boolean) value);
                return true;
            });
            notificationStylePreference = findPreference("notification_style_ui");
            String currentStyle = ResetAlertPreferences.getStyle(requireContext());
            notificationStylePreference.setValue(ResetAlertPreferences.STYLE_OFF.equals(currentStyle)
                    ? ResetAlertPreferences.STYLE_NOTIFICATION : currentStyle);
            notificationStylePreference.setEnabled(ResetAlertPreferences.enabled(requireContext()));
            notificationStylePreference.setOnPreferenceChangeListener((preference, value) -> {
                String style = String.valueOf(value);
                saveAlert(style, ResetAlertPreferences.getMetric(requireContext()),
                        ResetAlertPreferences.getThreshold(requireContext()));
                return true;
            });

            ListPreference metric = findPreference("notification_metric_ui");
            metric.setValue(ResetAlertPreferences.getMetric(requireContext()));
            metric.setOnPreferenceChangeListener((preference, value) -> {
                saveAlert(ResetAlertPreferences.getStyle(requireContext()), String.valueOf(value),
                        ResetAlertPreferences.getThreshold(requireContext()));
                return true;
            });

            ListPreference threshold = findPreference("notification_threshold_ui");
            threshold.setValue(String.valueOf(ResetAlertPreferences.getThreshold(requireContext())));
            threshold.setOnPreferenceChangeListener((preference, value) -> {
                saveAlert(ResetAlertPreferences.getStyle(requireContext()),
                        ResetAlertPreferences.getMetric(requireContext()), Integer.parseInt(String.valueOf(value)));
                return true;
            });

            SwitchPreferenceCompat newModels = findPreference("new_models_ui");
            if (newModels != null) {
                newModels.setPersistent(false);
                newModels.setChecked(ModelDiscoveryStore.notifyEnabled(requireContext()));
                newModels.setOnPreferenceChangeListener((preference, value) -> {
                    ModelDiscoveryStore.setNotifyEnabled(requireContext(), (Boolean) value);
                    return true;
                });
            }

            SwitchPreferenceCompat unexpectedRefills = findPreference("unexpected_refills_ui");
            unexpectedRefills.setPersistent(false);
            unexpectedRefills.setChecked(ResetAlertPreferences.unexpectedRefillsEnabled(requireContext()));
            unexpectedRefills.setOnPreferenceChangeListener((preference, value) -> {
                ResetAlertPreferences.setUnexpectedRefillsEnabled(requireContext(), (Boolean) value);
                return true;
            });

            SwitchPreferenceCompat resetCreditIncreases = findPreference("reset_credit_increases_ui");
            resetCreditIncreases.setPersistent(false);
            resetCreditIncreases.setChecked(ResetAlertPreferences.resetCreditIncreasesEnabled(requireContext()));
            resetCreditIncreases.setOnPreferenceChangeListener((preference, value) -> {
                ResetAlertPreferences.setResetCreditIncreasesEnabled(requireContext(), (Boolean) value);
                return true;
            });

            SwitchPreferenceCompat resetCreditExpiry =
                    findPreference("reset_credit_expiry_ui");
            resetCreditExpiry.setPersistent(false);
            resetCreditExpiry.setChecked(
                    ResetAlertPreferences.resetCreditExpiryEnabled(requireContext()));
            resetCreditExpiry.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                ResetAlertPreferences.setResetCreditExpiryEnabled(requireContext(), enabled);
                expiryTimesPreference.setEnabled(enabled);
                scheduleResetCreditExpiryReminders();
                return true;
            });

            expiryTimesPreference = findPreference("reset_credit_expiry_times_ui");
            expiryTimesPreference.setEnabled(
                    ResetAlertPreferences.resetCreditExpiryEnabled(requireContext()));
            expiryTimesPreference.setOnPreferenceClickListener(preference -> {
                showExpiryReminderTimesDialog();
                return true;
            });
            updateExpiryTimesSummary();

            permissionPreference = findPreference("notification_permission");
            permissionPreference.setOnPreferenceClickListener(preference -> {
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName()));
                return true;
            });
            testNotificationPreference = findPreference("notification_test");
            testNotificationPreference.setOnPreferenceClickListener(preference -> {
                boolean sent = ResetNotificationManager.sendTestNotification(requireContext());
                Toast.makeText(requireContext(), sent
                        ? "Test notification sent."
                        : "Enable notifications and allow permission first.",
                        sent ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                return true;
            });
            updatePermissionSummary();
            updateNotificationEnabledState();
        }

        private void updateNotificationEnabledState() {
            boolean enabled = ResetAlertPreferences.enabled(requireContext());
            if (notificationStylePreference != null) {
                notificationStylePreference.setEnabled(enabled);
            }
            if (notificationResetCreditCategory != null) {
                notificationResetCreditCategory.setVisible(enabled);
            }
            if (notificationTroubleshootingCategory != null) {
                notificationTroubleshootingCategory.setVisible(enabled);
            }
            Preference newModelsCategory = findPreference("notification_new_models_category");
            if (newModelsCategory != null) {
                newModelsCategory.setVisible(enabled);
            }
        }

        private void showExpiryReminderTimesDialog() {
            List<Long> leadTimes = ResetAlertPreferences.getResetCreditExpiryLeadTimes(
                    requireContext());
            AlertDialog.Builder builder = new AppDialog(requireContext())
                    .setTitle("Reminder times")
                    .setNeutralButton("Add", (dialog, which) ->
                            showAddExpiryReminderDialog())
                    .setNegativeButton("Done", null);
            if (leadTimes.isEmpty()) {
                builder.setMessage("No reminder times are configured. Add one to choose how "
                        + "long before expiry Codex Meter should notify you.");
            } else {
                String[] labels = new String[leadTimes.size()];
                for (int i = 0; i < leadTimes.size(); i++) {
                    labels[i] = formatLeadTime(leadTimes.get(i))
                            + " before expiry — tap to remove";
                }
                builder.setItems(labels, (dialog, which) -> {
                    List<Long> updated = new ArrayList<>(leadTimes);
                    long removed = updated.remove(which);
                    saveExpiryLeadTimes(updated);
                    Toast.makeText(requireContext(),
                            formatLeadTime(removed) + " reminder removed.",
                            Toast.LENGTH_SHORT).show();
                });
            }
            builder.show();
        }

        private void showAddExpiryReminderDialog() {
            GlassApp glass = GlassApp.of(requireContext());
            if (glass != null) {
                showGlassReminderSheet(glass);
                return;
            }
            boolean dark = Ui.isDark(requireContext());
            LinearLayout container = new LinearLayout(requireContext());
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(Ui.dp(requireContext(), 24), Ui.dp(requireContext(), 8),
                    Ui.dp(requireContext(), 24), 0);
            TextView explanation = Ui.text(requireContext(),
                    "Notify me this long before each available reset credit expires.",
                    14.0f, Ui.secondaryText(dark));
            container.addView(explanation, new LinearLayout.LayoutParams(-1, -2));

            LinearLayout inputRow = Ui.horizontal(requireContext(), 12);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.setMargins(0, Ui.dp(requireContext(), 16), 0, 0);
            EditText amount = new EditText(requireContext());
            amount.setHint("Amount");
            amount.setSingleLine(true);
            amount.setTextColor(Ui.mainText(dark));
            amount.setHintTextColor(Ui.secondaryText(dark));
            amount.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            inputRow.addView(amount, new LinearLayout.LayoutParams(0,
                    Ui.dp(requireContext(), 54), 1.0f));
            String[] units = {"Minutes", "Hours", "Days", "Weeks"};
            Spinner unit = Ui.spinner(requireContext(), units, dark);
            unit.setSelection(1);
            LinearLayout.LayoutParams unitParams = new LinearLayout.LayoutParams(
                    Ui.dp(requireContext(), 142), Ui.dp(requireContext(), 54));
            unitParams.setMargins(Ui.dp(requireContext(), 8), 0, 0, 0);
            inputRow.addView(unit, unitParams);
            container.addView(inputRow, rowParams);

            AlertDialog dialog = new AppDialog(requireContext())
                    .setTitle("Add reminder time")
                    .setView(container)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Add", null)
                    .create();
            dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(view -> {
                        Long leadTime = parseLeadTime(amount.getText().toString(),
                                unit.getSelectedItemPosition());
                        if (leadTime == null) {
                            amount.setError("Enter a time from 1 minute to 1 year, "
                                    + "in whole minutes.");
                            return;
                        }
                        List<Long> updated = new ArrayList<>(
                                ResetAlertPreferences.getResetCreditExpiryLeadTimes(
                                        requireContext()));
                        if (!updated.contains(leadTime)) updated.add(leadTime);
                        saveExpiryLeadTimes(updated);
                        dialog.dismiss();
                    }));
            dialog.show();
        }

        /** Liquid Glass: the same reminder time, picked with − and + and a unit, in a sheet. */
        private void showGlassReminderSheet(GlassApp glass) {
            dev.bennett.codexmeter.glass.GlassModel.Dialog sheet =
                    new dev.bennett.codexmeter.glass.GlassModel.Dialog();
            dev.bennett.codexmeter.glass.GlassModel.Amount amount =
                    new dev.bennett.codexmeter.glass.GlassModel.Amount();
            sheet.title = "Add reminder time";
            sheet.message = "Notify me this long before each available reset credit expires.";
            amount.units = new String[] {"Minutes", "Hours", "Days", "Weeks"};
            amount.unit = 1;
            amount.onValue = value -> {
                amount.value = value;
                amount.note = null;
                glass.changed();
            };
            amount.onUnit = unit -> {
                amount.unit = unit;
                amount.note = null;
                glass.changed();
            };
            sheet.amount = amount;
            sheet.buttons.add(new dev.bennett.codexmeter.glass.GlassModel.Dialog.Button("Cancel",
                    dev.bennett.codexmeter.glass.GlassModel.Dialog.CANCEL, () -> glass.closeDialog(sheet)));
            sheet.buttons.add(new dev.bennett.codexmeter.glass.GlassModel.Dialog.Button("Add",
                    dev.bennett.codexmeter.glass.GlassModel.Dialog.PROMINENT, () -> {
                        Long leadTime = parseLeadTime(String.valueOf(amount.value), amount.unit);
                        if (leadTime == null) {
                            amount.note = "Enter a time from 1 minute to 1 year.";
                            amount.error = true;
                            glass.changed();
                            return;
                        }
                        List<Long> updated = new ArrayList<>(
                                ResetAlertPreferences.getResetCreditExpiryLeadTimes(requireContext()));
                        if (!updated.contains(leadTime)) updated.add(leadTime);
                        saveExpiryLeadTimes(updated);
                        glass.closeDialog(sheet);
                    }));
            sheet.onClose = () -> glass.closeDialog(sheet);
            glass.showDialog(sheet);
        }

        private Long parseLeadTime(String amount, int unitPosition) {
            long[] unitMillis = {
                    TimeUnit.MINUTES.toMillis(1),
                    TimeUnit.HOURS.toMillis(1),
                    TimeUnit.DAYS.toMillis(1),
                    TimeUnit.DAYS.toMillis(7)
            };
            if (amount == null || amount.trim().isEmpty()
                    || unitPosition < 0 || unitPosition >= unitMillis.length) {
                return null;
            }
            try {
                char decimalSeparator = DecimalFormatSymbols.getInstance()
                        .getDecimalSeparator();
                String normalized = decimalSeparator == '.'
                        ? amount.trim() : amount.trim().replace(decimalSeparator, '.');
                long value = new BigDecimal(normalized)
                        .multiply(BigDecimal.valueOf(unitMillis[unitPosition]))
                        .longValueExact();
                return value >= ResetCreditExpiryReminder.MIN_LEAD_TIME_MS
                        && value <= ResetCreditExpiryReminder.MAX_LEAD_TIME_MS
                        && value % ResetCreditExpiryReminder.MIN_LEAD_TIME_MS == 0L
                        ? value : null;
            } catch (ArithmeticException | NumberFormatException exception) {
                return null;
            }
        }

        private void saveExpiryLeadTimes(List<Long> leadTimes) {
            ResetAlertPreferences.setResetCreditExpiryLeadTimes(requireContext(), leadTimes);
            updateExpiryTimesSummary();
            scheduleResetCreditExpiryReminders();
        }

        private void updateExpiryTimesSummary() {
            if (expiryTimesPreference == null) return;
            List<Long> leadTimes = ResetAlertPreferences.getResetCreditExpiryLeadTimes(
                    requireContext());
            if (leadTimes.isEmpty()) {
                expiryTimesPreference.setSummary("No reminder times configured");
                return;
            }
            List<String> labels = new ArrayList<>();
            for (Long leadTime : leadTimes) labels.add(formatLeadTime(leadTime));
            expiryTimesPreference.setSummary(String.join(", ", labels) + " before expiry");
        }

        private String formatLeadTime(long millis) {
            if (millis % TimeUnit.DAYS.toMillis(7) == 0L) {
                long weeks = millis / TimeUnit.DAYS.toMillis(7);
                return weeks + " week" + (weeks == 1 ? "" : "s");
            }
            if (millis % TimeUnit.DAYS.toMillis(1) == 0L) {
                long days = millis / TimeUnit.DAYS.toMillis(1);
                return days + " day" + (days == 1 ? "" : "s");
            }
            if (millis % TimeUnit.HOURS.toMillis(1) == 0L) {
                long hours = millis / TimeUnit.HOURS.toMillis(1);
                return hours + " hour" + (hours == 1 ? "" : "s");
            }
            long minutes = millis / TimeUnit.MINUTES.toMillis(1);
            return minutes + " minute" + (minutes == 1 ? "" : "s");
        }

        private void scheduleResetCreditExpiryReminders() {
            ResetNotificationManager.onResetCreditExpirySettingsChanged(requireContext(),
                    AppPreferences.loadResetCredits(requireContext()));
        }

        private void bindNowBar() {
            nowBarDisplayModePreference = findPreference("now_bar_display_mode_ui");
            nowBarDisplayModePreference.setPersistent(false);
            nowBarDisplayModePreference.setValue(
                    NowBarPreferences.getDisplayMode(requireContext()));
            nowBarDisplayModePreference.setOnPreferenceChangeListener((preference, value) -> {
                String mode = NowBarDisplayMode.normalize(String.valueOf(value));
                NowBarPreferences.setDisplayMode(requireContext(), mode);
                nowBarDisplayModePreference.setValue(mode);
                if (NowBarManager.isActive(requireContext())
                        && !NowBarManager.repostActive(requireContext())) {
                    Toast.makeText(requireContext(),
                            "Could not refresh this display mode, so the monitor was stopped.",
                            Toast.LENGTH_LONG).show();
                }
                updateNowBarSummary();
                PhoneWearSync.pushSettings(requireContext());
                return true;
            });

            nowBarPercentModePreference = findPreference("now_bar_percent_mode_ui");
            nowBarPercentModePreference.setPersistent(false);
            nowBarPercentModePreference.setValue(
                    NowBarPreferences.getPercentMode(requireContext()));
            nowBarPercentModePreference.setOnPreferenceChangeListener((preference, value) -> {
                String mode = NowBarPercentMode.normalize(String.valueOf(value));
                NowBarPreferences.setPercentMode(requireContext(), mode);
                nowBarPercentModePreference.setValue(mode);
                if (NowBarManager.isActive(requireContext())
                        && !NowBarManager.applyPercentModeChange(requireContext())) {
                    Toast.makeText(requireContext(),
                            "Could not refresh the percentage mode, so the monitor was stopped.",
                            Toast.LENGTH_LONG).show();
                }
                updateNowBarSummary();
                PhoneWearSync.pushSettings(requireContext());
                return true;
            });

            nowBarMonitorPreference = findPreference("now_bar_monitor_ui");
            nowBarMonitorPreference.setPersistent(false);
            nowBarMonitorPreference.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                if (!enabled) {
                    NowBarManager.stop(requireContext(), true);
                    updateNowBarSummary();
                    PhoneWearSync.pushSettings(requireContext());
                    return true;
                }
                if (!ensureNotificationPermission()) return false;
                boolean started = NowBarManager.start(requireContext());
                if (!started) {
                    Toast.makeText(requireContext(),
                            "None of your signed-in accounts has usage limits to show yet. "
                                    + "Refresh your usage, then try again.",
                            Toast.LENGTH_LONG).show();
                }
                updateNowBarSummary();
                PhoneWearSync.pushSettings(requireContext());
                return started;
            });

            nowBarAutoStartPreference = findPreference("now_bar_auto_start_ui");
            nowBarAutoStartPreference.setPersistent(false);
            nowBarAutoStartPreference.setChecked(
                    NowBarPreferences.isAutoStartEnabled(requireContext()));
            nowBarAutoStartPreference.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                if (enabled && !ensureNotificationPermission()) return false;
                saveNowBarAutoStart(enabled, NowBarPreferences.getMetric(requireContext()),
                        NowBarPreferences.getThreshold(requireContext()));
                return true;
            });

            nowBarAcceleratedPreference = findPreference("now_bar_accelerated_ui");
            nowBarAcceleratedPreference.setPersistent(false);
            nowBarAcceleratedPreference.setChecked(
                    NowBarPreferences.isAcceleratedStartEnabled(requireContext()));
            nowBarAcceleratedPreference.setOnPreferenceChangeListener((preference, value) -> {
                boolean enabled = (Boolean) value;
                if (enabled && !ensureNotificationPermission()) return false;
                NowBarPreferences.setAcceleratedStartEnabled(requireContext(), enabled);
                if (enabled) NowBarPreferences.clearSuppression(requireContext());
                NowBarManager.onPaceSettingsChanged(requireContext());
                updateNowBarSummary();
                return true;
            });

            Preference preview = findPreference("now_bar_preview");
            preview.setVisible((requireContext().getApplicationInfo().flags
                    & ApplicationInfo.FLAG_DEBUGGABLE) != 0);
            preview.setOnPreferenceClickListener(preference -> {
                if (!ensureNotificationPermission()) return true;
                boolean started = NowBarManager.startPreview(requireContext());
                Toast.makeText(requireContext(), started
                        ? "Sample Live Update started for 20 minutes."
                        : "Allow notifications first.",
                        started ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                updateNowBarSummary();
                return true;
            });

            nowBarPermissionPreference = findPreference("now_bar_permission");
            nowBarPermissionPreference.setOnPreferenceClickListener(preference -> {
                if (!NowBarManager.canPostNotifications(requireContext())) {
                    startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE,
                                    requireContext().getPackageName()));
                    return true;
                }
                // AUTO deliberately keeps this screen reachable: a false promotion result can
                // mean either user-disabled access or an OEM policy denial. The API cannot
                // distinguish them, and routing by the Samsung fallback would prevent users
                // from enabling Android Live Updates here.
                if (Build.VERSION.SDK_INT >= 36
                        && NowBarDisplayMode.usesAndroidLiveUpdate(
                        NowBarPreferences.getDisplayMode(requireContext()))) {
                    Intent promotion = new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName());
                    try {
                        startActivity(promotion);
                        return true;
                    } catch (RuntimeException ignored) {
                    }
                }
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName()));
                return true;
            });
            Preference setupHelp = findPreference("now_bar_setup_help");
            setupHelp.setVisible("samsung".equalsIgnoreCase(Build.MANUFACTURER));
            setupHelp.setOnPreferenceClickListener(preference -> {
                showSamsungNowBarHelp();
                return true;
            });
            bindAppSessionsRow();
            updateNowBarAutoStartEnabledState();
            updateNowBarSummary();
        }

        /**
         * Now Bar → "While using AI apps": nothing when off, the matched apps when on, or what
         * still needs doing.
         */
        static String appSessionsSummary(Context context) {
            if (!AppSessionPreferences.isEnabled(context)) return "";
            if (!AppSessionPreferences.isDetectionAllowed(context)) {
                return "Needs app detection access";
            }
            List<String> names = new ArrayList<>();
            for (UsageProvider provider : ProviderPreferences.getOrder(context)) {
                if (!ProviderAccounts.isSignedIn(context, provider)) continue;
                for (String packageName : appsFor(context, provider)) {
                    if (AppSessionPreferences.isAppOn(context, packageName)
                            && isInstalled(context, packageName)) {
                        names.add(appLabel(context, packageName));
                    }
                }
            }
            return names.isEmpty() ? "No matched apps installed"
                    : android.text.TextUtils.join(", ", names);
        }

        /**
         * The Now Bar row is a One UI switch-with-arrow: the switch turns AI app sessions on
         * or off right here, and the rest of the row opens the app list.
         */
        private void bindAppSessionsRow() {
            SwitchPreferenceCompat row = findPreference("now_bar_app_sessions");
            if (row == null) return;
            row.setPersistent(false);
            row.setChecked(AppSessionPreferences.isEnabled(requireContext()));
            row.setOnPreferenceChangeListener((preference, value) -> {
                boolean changed = setAppSessionsEnabled((Boolean) value);
                updateNowBarSummary();
                return changed;
            });
            // SeslSwitchPreferenceScreen does not toggle on a row tap, so the tap only opens.
            bindPageLink("now_bar_app_sessions", PAGE_APP_SESSIONS);
        }

        /** Turns AI app sessions on or off; returns false when notifications block it. */
        private boolean setAppSessionsEnabled(boolean on) {
            if (on && !ensureNotificationPermission()) return false;
            AppSessionPreferences.setEnabled(requireContext(), on);
            DiagnosticLog.info(requireContext(), "user", "app_sessions_toggled", "on", on);
            if (on) {
                if (!AppSessionPreferences.isDetectionAllowed(requireContext())) {
                    showAppDetectionDisclosure();
                }
            } else {
                NowBarManager.endAppSession(requireContext());
                // Off means off: stop listening too, not just ignore what arrives.
                AppSessionService.disableIfRunning();
            }
            return true;
        }

        private void bindAppSessions() {
            SwitchPreferenceCompat enabled = findPreference("app_sessions_enabled_ui");
            enabled.setPersistent(false);
            enabled.setOnPreferenceChangeListener((preference, value) -> {
                boolean on = (Boolean) value;
                if (!setAppSessionsEnabled(on)) return false;
                enabled.setChecked(on);
                updateAppSessions();
                return true;
            });
            findPreference("app_sessions_access").setOnPreferenceClickListener(preference -> {
                showAppDetectionDisclosure();
                return true;
            });
            updateAppSessions();
        }

        /**
         * The AI apps page: the main switch, app detection, then one "Apps" card listing every
         * matched app (each row names the dashboard it shows) and a single "Add an app" row.
         */
        private void updateAppSessions() {
            if (getContext() == null) return;
            Context context = requireContext();
            boolean on = AppSessionPreferences.isEnabled(context);
            boolean allowed = AppSessionPreferences.isDetectionAllowed(context);
            SwitchPreferenceCompat enabled = findPreference("app_sessions_enabled_ui");
            PreferenceCategory apps = findPreference("app_sessions_apps");
            if (enabled == null || apps == null) return;
            enabled.setChecked(on);
            Preference access = findPreference("app_sessions_access");
            access.setSummary(allowed ? "Allowed" : "Needs access · tap to allow");
            access.setVisible(on || allowed);
            apps.removeAll();
            boolean dark = Ui.isDark(context);
            List<UsageProvider> signedIn = new ArrayList<>();
            java.util.Map<String, String> added = AppSessionPreferences.getAdded(context);
            for (UsageProvider provider : ProviderPreferences.getOrder(context)) {
                if (!ProviderAccounts.isSignedIn(context, provider)) continue;
                signedIn.add(provider);
                UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(context, provider);
                boolean nothingToShow = snapshot != null && snapshot.fiveHour == null
                        && snapshot.longWindow() == null;
                for (String packageName : appsFor(context, provider)) {
                    // Official apps that aren't on this phone stay out of the list; apps the user
                    // added stay in it (marked Not installed) so they can still be removed.
                    boolean installed = isInstalled(context, packageName);
                    if (!installed && !added.containsKey(packageName)) continue;
                    SwitchPreferenceCompat row = new SwitchPreferenceCompat(context);
                    row.setKey("app_sessions_app_" + packageName);
                    row.setPersistent(false);
                    row.setTitle(appLabel(context, packageName));
                    StringBuilder summary = new StringBuilder(provider.displayName);
                    if (!installed) summary.append(" · Not installed");
                    if (nothingToShow) summary.append(" · No limits to show yet");
                    row.setSummary(summary.toString());
                    row.setIcon(appIcon(context, packageName, provider, dark));
                    row.setChecked(AppSessionPreferences.isAppOn(context, packageName));
                    row.setEnabled(on);
                    row.setOnPreferenceChangeListener((preference, value) -> {
                        AppSessionPreferences.setAppOn(requireContext(), packageName,
                                (Boolean) value);
                        return true;
                    });
                    apps.addPreference(row);
                }
            }
            if (signedIn.isEmpty()) {
                Preference none = new Preference(context);
                none.setIconSpaceReserved(false);
                none.setTitle("No accounts connected");
                none.setSummary("Sign in to Codex, Claude Code or another service first.");
                none.setSelectable(false);
                apps.addPreference(none);
                return;
            }
            Preference add = new Preference(context);
            add.setKey("app_sessions_add");
            add.setTitle("Add an app");
            add.setIcon(tinted(context, R.drawable.ic_oui_add, dark));
            add.setEnabled(on);
            add.setOnPreferenceClickListener(preference -> {
                pickProviderForApp(signedIn);
                return true;
            });
            apps.addPreference(add);
        }

        /** "Add an app": choose which dashboard it shows first when more than one is signed in. */
        private void pickProviderForApp(List<UsageProvider> providers) {
            if (providers.size() == 1) {
                pickAppFor(providers.get(0));
                return;
            }
            String[] names = new String[providers.size()];
            for (int i = 0; i < providers.size(); i++) names[i] = providers.get(i).displayName;
            new AppDialog(requireContext())
                    .setTitle("Show usage for")
                    .setItems(names, (dialog, which) -> pickAppFor(providers.get(which)))
                    .setNegativeButton("Cancel", null)
                    .show();
        }

        /** Packages that show {@code provider}: its official apps, then ones the user added. */
        static List<String> appsFor(Context context, UsageProvider provider) {
            List<String> packages = new ArrayList<>();
            java.util.Map<String, String> added = AppSessionPreferences.getAdded(context);
            for (AppSessionRules.KnownApp app : AppSessionRules.knownApps(provider)) {
                String addedTo = added.get(app.packageName);
                if (addedTo == null || provider.id.equals(addedTo)) {
                    packages.add(app.packageName);
                }
            }
            for (java.util.Map.Entry<String, String> entry : added.entrySet()) {
                if (provider.id.equals(entry.getValue()) && !packages.contains(entry.getKey())) {
                    packages.add(entry.getKey());
                }
            }
            return packages;
        }

        private static boolean isInstalled(Context context, String packageName) {
            try {
                context.getPackageManager().getApplicationInfo(packageName, 0);
                return true;
            } catch (PackageManager.NameNotFoundException notInstalled) {
                return false;
            }
        }

        private static String appLabel(Context context, String packageName) {
            PackageManager pm = context.getPackageManager();
            try {
                return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
            } catch (PackageManager.NameNotFoundException notInstalled) {
                AppSessionRules.KnownApp known = AppSessionRules.known(packageName);
                return known == null ? packageName : known.label;
            }
        }

        private static android.graphics.drawable.Drawable appIcon(Context context,
                String packageName, UsageProvider provider, boolean dark) {
            try {
                return context.getPackageManager().getApplicationIcon(packageName);
            } catch (PackageManager.NameNotFoundException notInstalled) {
                return tinted(context, ProvidersActivity.iconRes(provider), dark);
            }
        }

        private void pickAppFor(UsageProvider provider) {
            Context context = requireContext();
            PackageManager pm = context.getPackageManager();
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<android.content.pm.ResolveInfo> found = pm.queryIntentActivities(launcher, 0);
            List<String> packages = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            List<android.graphics.drawable.Drawable> icons = new ArrayList<>();
            java.util.TreeMap<String, android.content.pm.ResolveInfo> sorted =
                    new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (android.content.pm.ResolveInfo info : found) {
                String packageName = info.activityInfo.packageName;
                if (packageName.equals(context.getPackageName())) continue;
                if (appsFor(context, provider).contains(packageName)) continue;
                sorted.put(info.loadLabel(pm) + "\u0000" + packageName, info);
            }
            for (android.content.pm.ResolveInfo info : sorted.values()) {
                if (packages.contains(info.activityInfo.packageName)) continue;
                packages.add(info.activityInfo.packageName);
                labels.add(info.loadLabel(pm).toString());
                icons.add(info.loadIcon(pm));
            }
            if (packages.isEmpty()) {
                Toast.makeText(context, "No other apps to add.", Toast.LENGTH_SHORT).show();
                return;
            }
            int iconSize = Math.round(32 * context.getResources().getDisplayMetrics().density);
            int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);
            android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                    context, android.R.layout.simple_list_item_1, labels) {
                @Override
                public View getView(int position, View convertView,
                        android.view.ViewGroup parent) {
                    TextView view = (TextView) super.getView(position, convertView, parent);
                    android.graphics.drawable.Drawable icon = icons.get(position);
                    icon.setBounds(0, 0, iconSize, iconSize);
                    view.setCompoundDrawablesRelative(icon, null, null, null);
                    view.setCompoundDrawablePadding(pad);
                    return view;
                }
            };
            new AppDialog(context)
                    .setTitle("Show " + provider.displayName + " in")
                    .setAdapter(adapter, (dialog, which) -> {
                        AppSessionPreferences.addApp(requireContext(), packages.get(which),
                                provider);
                        DiagnosticLog.info(requireContext(), "user", "app_session_app_added",
                                "provider", provider.id);
                        updateAppSessions();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }

        private void showAppDetectionDisclosure() {
            Context context = requireContext();
            boolean allowed = AppSessionPreferences.isDetectionAllowed(context);
            String message = "To show your usage while ChatGPT, Claude or another matched app is "
                    + "open, Codex Meter needs to know which app is in front. Android only offers "
                    + "that through an accessibility service.\n\n"
                    + "Android describes this access as being able to view the screen. Codex "
                    + "Meter only reads the package name of the app in front: no text, no "
                    + "taps or typing, and nothing leaves your phone.\n\n"
                    + "In Accessibility, open Installed apps → Codex Meter app detection and "
                    + "turn it on. If the switch is greyed out, go back, open App info → ⋮ → "
                    + "Allow restricted settings, then try again.";
            new AppDialog(context)
                    .setTitle(allowed ? "App detection is on" : "Allow app detection")
                    .setMessage(allowed ? "Codex Meter app detection only reads the package "
                            + "name of the app in front: no text, no taps or typing, and nothing "
                            + "leaves your phone. You can turn it off in Accessibility settings "
                            + "at any time." : message)
                    .setPositiveButton("Open settings",
                            (dialog, which) -> openAccessibilitySettings())
                    .setNeutralButton("App info", (dialog, which) -> {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", requireContext().getPackageName(),
                                        null)));
                    })
                    .setNegativeButton(allowed ? "Done" : "Not now", null)
                    .show();
        }

        private void openAccessibilitySettings() {
            Context context = requireContext();
            if (Build.VERSION.SDK_INT >= 33) {
                // Opens our own row directly where the firmware supports it.
                Intent details = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                        .putExtra(Intent.EXTRA_COMPONENT_NAME, new android.content.ComponentName(
                                context, AppSessionService.class).flattenToString());
                try {
                    startActivity(details);
                    return;
                } catch (RuntimeException ignored) {
                }
            }
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }

        private void showSamsungNowBarHelp() {
            new AppDialog(requireContext())
                    .setTitle("Samsung Now Bar setup")
                    .setMessage("For Android Live Updates:\n"
                            + "1. Open Settings > About phone/tablet > Software information.\n"
                            + "2. Tap Build number seven times and confirm your screen lock.\n"
                            + "3. Return to Settings > Developer options.\n"
                            + "4. Turn on Live notifications for all apps.\n"
                            + "5. Make sure Settings > Lock screen and AOD > Now bar is enabled.\n\n"
                            + "If “Live notifications for all apps” is missing, select Samsung "
                            + "compatibility above. Samsung changes third-party access by model, "
                            + "region, and firmware build even when Android and One UI versions "
                            + "match.\n\n"
                            + "If both modes remain ordinary notifications, that firmware or "
                            + "device does not expose a third-party Now Bar surface. Codex Meter "
                            + "cannot override Samsung’s system allowlist.")
                    .setNeutralButton("Developer options", (dialog, which) -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                        } catch (RuntimeException exception) {
                            Toast.makeText(requireContext(),
                                    "Developer options are not available on this firmware.",
                                    Toast.LENGTH_LONG).show();
                        }
                    })
                    .setPositiveButton("Done", null)
                    .show();
        }

        private void saveNowBarAutoStart(boolean enabled, String metric, int threshold) {
            NowBarPreferences.save(requireContext(), enabled, metric, threshold);
            updateNowBarAutoStartEnabledState();
            if (enabled) {
                NowBarPreferences.clearSuppression(requireContext());
                boolean started = NowBarManager.maybeAutoStart(requireContext());
                if (started) {
                    Toast.makeText(requireContext(),
                            "Live monitor started from the current usage threshold.",
                            Toast.LENGTH_SHORT).show();
                }
            }
            updateNowBarSummary();
            PhoneWearSync.pushSettings(requireContext());
        }

        private void updateNowBarAutoStartEnabledState() {
            if (nowBarAutoStartPreference == null || getContext() == null) return;
            // The level is the app's one low-allowance setting under Notifications.
            nowBarAutoStartPreference.setSummary("At " + lowAllowanceLabel(requireContext()));
        }

        private void updateNowBarAcceleratedEnabledState() {
            if (nowBarAcceleratedPreference == null || getContext() == null) return;
            nowBarAcceleratedPreference.setEnabled(
                    UsagePacePreferences.areWarningsEnabled(requireContext()));
        }

        private boolean ensureNotificationPermission() {
            if (Build.VERSION.SDK_INT >= 33
                    && requireContext().checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8602);
                Toast.makeText(requireContext(),
                        "Allow notifications, then start the monitor again.", Toast.LENGTH_LONG).show();
                return false;
            }
            if (NowBarManager.canPostNotifications(requireContext())) return true;
            Toast.makeText(requireContext(),
                    "Enable app notifications, then start the monitor again.",
                    Toast.LENGTH_LONG).show();
            return false;
        }

        private void updateNowBarSummary() {
            if (nowBarMonitorPreference == null || getContext() == null) return;
            boolean active = NowBarManager.isActive(requireContext());
            nowBarMonitorPreference.setChecked(active);
            if (active) {
                String kind = NowBarManager.isPreview(requireContext()) ? "Sample preview"
                        : NowBarManager.isAppSession(requireContext())
                        ? NowBarManager.activeProvider(requireContext()).displayName
                        + " app session"
                        : NowBarManager.activeProvider(requireContext()).displayName
                        + " live monitor";
                String postedMode = NowBarManager.postedDisplayMode(requireContext());
                boolean samsungCompatibility = NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(
                        postedMode);
                String state = samsungCompatibility
                        ? "shown in the Now Bar"
                        : NowBarDisplayMode.BOTH.equals(postedMode)
                        ? "shown in the Now Bar and as a live notification"
                        : Build.VERSION.SDK_INT >= 36
                        ? (NowBarManager.isPromoted(requireContext())
                        ? "promoted as a Live Update"
                        : "active, but not promoted by the system")
                        : "active";
                nowBarMonitorPreference.setSummary(kind + " " + state + " · ends "
                        + UsageFormat.absolute(requireContext(), NowBarManager.activeUntil(requireContext()),
                        System.currentTimeMillis()));
            } else if (NowBarPreferences.isAutoStartEnabled(requireContext())
                    || (UsagePacePreferences.areWarningsEnabled(requireContext())
                    && NowBarPreferences.isAcceleratedStartEnabled(requireContext()))) {
                nowBarMonitorPreference.setSummary(
                        "Waiting for a low allowance or accelerated usage trigger");
            } else {
                nowBarMonitorPreference.setSummary(
                        "Show remaining usage until the next available usage reset");
            }
            SwitchPreferenceCompat appSessions = findPreference("now_bar_app_sessions");
            if (appSessions != null) {
                appSessions.setChecked(AppSessionPreferences.isEnabled(requireContext()));
                String summary = appSessionsSummary(requireContext());
                appSessions.setSummary(summary.isEmpty() ? null : summary);
            }
            if (nowBarAutoStartPreference != null) {
                nowBarAutoStartPreference.setChecked(
                        NowBarPreferences.isAutoStartEnabled(requireContext()));
            }
            if (nowBarAcceleratedPreference != null) {
                nowBarAcceleratedPreference.setChecked(
                        NowBarPreferences.isAcceleratedStartEnabled(requireContext()));
                updateNowBarAcceleratedEnabledState();
            }
            if (nowBarDisplayModePreference != null) {
                nowBarDisplayModePreference.setValue(
                        NowBarPreferences.getDisplayMode(requireContext()));
                nowBarDisplayModePreference.setSummary(displayModeSummary());
            }
            if (nowBarPercentModePreference != null) {
                nowBarPercentModePreference.setValue(
                        NowBarPreferences.getPercentMode(requireContext()));
            }
            if (nowBarPermissionPreference != null) {
                String summary;
                if (!NowBarManager.canPostNotifications(requireContext())) {
                    summary = "App or live-monitor notifications disabled · tap to enable";
                } else if (NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(
                        NowBarManager.postedDisplayMode(requireContext()))) {
                    summary = NowBarDisplayMode.AUTO.equals(
                            NowBarPreferences.getDisplayMode(requireContext()))
                            ? "Automatic · using the Now Bar until Android access is allowed"
                            : "Now Bar selected · needs Samsung firmware support";
                } else if (Build.VERSION.SDK_INT < 36) {
                    summary = "Notifications allowed · Live display depends on your device";
                } else if (!NowBarManager.canPostPromotedNotifications(requireContext())) {
                    summary = "Live notifications not allowed · tap to enable";
                } else if (active && NowBarManager.isPromoted(requireContext())) {
                    summary = "Live notification promoted by Android";
                } else if (active) {
                    summary = "Access allowed · active notification was not promoted";
                } else {
                    summary = "Live notifications allowed";
                }
                nowBarPermissionPreference.setSummary(summary);
            }
        }

        /**
         * Says which surface the monitor uses, so it is clear that only one shows unless Both
         * is picked: "Automatic · Now Bar", "Live notification", "Now Bar and live notification".
         */
        private String displayModeSummary() {
            String selected = NowBarPreferences.getDisplayMode(requireContext());
            String resolved = NowBarManager.resolvedDisplayMode(requireContext());
            String surface = NowBarDisplayMode.BOTH.equals(resolved)
                    ? "Now Bar and live notification"
                    : NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(resolved)
                    ? "Now Bar" : "Live notification";
            if (NowBarDisplayMode.AUTO.equals(selected)) {
                return "Automatic · " + surface;
            }
            return NowBarDisplayMode.BOTH.equals(resolved)
                    ? surface + " · if your phone shows two, pick one"
                    : surface;
        }

        private void setNotificationsEnabled(boolean enabled) {
            String selectedStyle = notificationStylePreference == null
                    ? ResetAlertPreferences.STYLE_NOTIFICATION
                    : notificationStylePreference.getValue();
            saveAlert(enabled ? selectedStyle : ResetAlertPreferences.STYLE_OFF,
                    ResetAlertPreferences.getMetric(requireContext()),
                    ResetAlertPreferences.getThreshold(requireContext()));
            if (enabled && Build.VERSION.SDK_INT >= 33
                    && requireContext().checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8601);
            }
            if (enabled) {
                ResetNotificationManager.ensureChannel(requireContext());
            } else {
                ResetNotificationManager.clearNotificationHistory(requireContext());
            }
            updateNotificationEnabledState();
        }

        private void saveAlert(String style, String metric, int threshold) {
            ResetAlertPreferences.save(requireContext(), style, metric, threshold);
            if (!ResetAlertPreferences.STYLE_OFF.equals(style)) {
                ResetNotificationManager.ensureChannel(requireContext());
                ResetNotificationManager.onUsageUpdated(requireContext(), AppPreferences.loadSnapshot(requireContext()));
                ResetNotificationManager.onResetCreditsUpdated(requireContext(), AppPreferences.loadResetCredits(requireContext()));
            }
            ResetAlertScheduler.scheduleFromSnapshot(requireContext(), AppPreferences.loadSnapshot(requireContext()));
            scheduleResetCreditExpiryReminders();
        }

        private void updatePermissionSummary() {
            if (permissionPreference == null || getContext() == null) return;
            NotificationManager manager = (NotificationManager) requireContext().getSystemService(NOTIFICATION_SERVICE);
            boolean allowed = manager != null && manager.areNotificationsEnabled()
                    && (Build.VERSION.SDK_INT < 33
                    || requireContext().checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED);
            permissionPreference.setSummary(allowed ? "Allowed" : "Not allowed");
            if (testNotificationPreference != null) {
                testNotificationPreference.setEnabled(allowed && ResetAlertPreferences.enabled(requireContext()));
            }
        }

        private void bindTransfer() {
            findPreference("export_settings_transfer").setOnPreferenceClickListener(preference -> {
                showExportSectionDialog();
                return true;
            });
            findPreference("import_settings_transfer").setOnPreferenceClickListener(preference -> {
                Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json");
                open.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                        "application/json",
                        "text/plain",
                        "text/json",
                        "*/*"
                });
                try {
                    startActivityForResult(open, REQUEST_IMPORT_TRANSFER);
                } catch (RuntimeException exception) {
                    Toast.makeText(requireContext(),
                            "No file picker is available to import a transfer file.",
                            Toast.LENGTH_LONG).show();
                }
                return true;
            });
        }

        private void showExportSectionDialog() {
            boolean signedIn = SecureTokenStore.isSignedIn(requireContext());
            String[] labels = {
                    SettingsTransfer.sectionTitle(SettingsTransfer.SECTION_APP_SETTINGS)
                            + "\n" + SettingsTransfer.sectionSummary(
                            SettingsTransfer.SECTION_APP_SETTINGS),
                    SettingsTransfer.sectionTitle(SettingsTransfer.SECTION_NOTIFICATIONS)
                            + "\n" + SettingsTransfer.sectionSummary(
                            SettingsTransfer.SECTION_NOTIFICATIONS),
                    SettingsTransfer.sectionTitle(SettingsTransfer.SECTION_NOW_BAR)
                            + "\n" + SettingsTransfer.sectionSummary(
                            SettingsTransfer.SECTION_NOW_BAR),
                    SettingsTransfer.sectionTitle(SettingsTransfer.SECTION_AUTHENTICATION)
                            + "\n" + (signedIn
                            ? SettingsTransfer.sectionSummary(
                            SettingsTransfer.SECTION_AUTHENTICATION)
                            : "Sign in first to export ChatGPT authentication")
            };
            boolean[] checked = {true, true, true, false};
            new AppDialog(requireContext())
                    .setTitle("Export sections")
                    .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                        if (which == 3 && isChecked && !signedIn) {
                            checked[3] = false;
                            ((AlertDialog) dialog).getListView().setItemChecked(3, false);
                            Toast.makeText(requireContext(),
                                    "Sign in before exporting authentication.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        checked[which] = isChecked;
                    })
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Continue", (dialog, which) -> {
                        boolean any = checked[0] || checked[1] || checked[2] || checked[3];
                        if (!any) {
                            Toast.makeText(requireContext(),
                                    "Select at least one section to export.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (checked[3]) {
                            confirmSensitiveExport(checked[0], checked[1], checked[2], true);
                        } else {
                            launchExportPicker(checked[0], checked[1], checked[2], false);
                        }
                    })
                    .show();
        }

        private void confirmSensitiveExport(boolean appSettings, boolean notifications,
                boolean nowBar, boolean authentication) {
            new AppDialog(requireContext())
                    .setTitle("Authentication will be included")
                    .setMessage(SettingsTransfer.SECURITY_WARNING
                            + "\n\nOnly continue if you are moving Codex Meter to another device "
                            + "you control.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Export anyway", (dialog, which) ->
                            launchExportPicker(appSettings, notifications, nowBar, authentication))
                    .show();
        }

        private void launchExportPicker(boolean appSettings, boolean notifications,
                boolean nowBar, boolean authentication) {
            pendingExportAppSettings = appSettings;
            pendingExportNotifications = notifications;
            pendingExportNowBar = nowBar;
            pendingExportAuthentication = authentication;
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
            String name = pendingExportAuthentication
                    ? "codex-meter-transfer-AUTH-" + stamp + ".json"
                    : "codex-meter-transfer-" + stamp + ".json";
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, name);
            try {
                startActivityForResult(create, REQUEST_EXPORT_TRANSFER);
            } catch (RuntimeException exception) {
                Toast.makeText(requireContext(),
                        "No file picker is available to export a transfer file.",
                        Toast.LENGTH_LONG).show();
            }
        }

        private void finishExport(Uri uri) {
            try {
                SettingsTransfer.Document document = SettingsTransferStore.collect(requireContext(),
                        pendingExportAppSettings, pendingExportNotifications,
                        pendingExportNowBar, pendingExportAuthentication);
                SettingsTransferStore.write(requireContext(), uri, document);
                String message = document.hasAuthentication()
                        ? "Exported. Keep this file private — it includes ChatGPT authentication."
                        : "Settings exported.";
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
            } catch (Exception exception) {
                Toast.makeText(requireContext(),
                        exception.getMessage() == null || exception.getMessage().isEmpty()
                                ? "Could not export transfer file."
                                : exception.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        }

        private void beginImport(Uri uri) {
            try {
                pendingImportDocument = SettingsTransferStore.read(requireContext(), uri);
                showImportSectionDialog(pendingImportDocument);
            } catch (Exception exception) {
                pendingImportDocument = null;
                Toast.makeText(requireContext(),
                        exception.getMessage() == null || exception.getMessage().isEmpty()
                                ? "Could not read transfer file."
                                : exception.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        }

        private void showImportSectionDialog(SettingsTransfer.Document document) {
            List<String> present = document.presentSections();
            if (present.isEmpty()) {
                Toast.makeText(requireContext(), "This transfer file has no sections.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            String[] labels = new String[present.size()];
            boolean[] checked = new boolean[present.size()];
            for (int i = 0; i < present.size(); i++) {
                String section = present.get(i);
                String warning = SettingsTransfer.isAuthenticationSection(section)
                        ? "\nWarning: replaces ChatGPT sign-in on this device"
                        : "";
                labels[i] = SettingsTransfer.sectionTitle(section)
                        + "\n" + SettingsTransfer.sectionSummary(section) + warning;
                checked[i] = !SettingsTransfer.isAuthenticationSection(section);
            }
            new AppDialog(requireContext())
                    .setTitle("Import sections")
                    .setMultiChoiceItems(labels, checked,
                            (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Continue", (dialog, which) -> {
                        boolean appSettings = false;
                        boolean notifications = false;
                        boolean nowBar = false;
                        boolean authentication = false;
                        for (int i = 0; i < present.size(); i++) {
                            if (!checked[i]) continue;
                            String section = present.get(i);
                            if (SettingsTransfer.SECTION_APP_SETTINGS.equals(section)) {
                                appSettings = true;
                            } else if (SettingsTransfer.SECTION_NOTIFICATIONS.equals(section)) {
                                notifications = true;
                            } else if (SettingsTransfer.SECTION_NOW_BAR.equals(section)) {
                                nowBar = true;
                            } else if (SettingsTransfer.SECTION_AUTHENTICATION.equals(section)) {
                                authentication = true;
                            }
                        }
                        if (!(appSettings || notifications || nowBar || authentication)) {
                            Toast.makeText(requireContext(),
                                    "Select at least one section to import.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (authentication) {
                            confirmSensitiveImport(document, appSettings, notifications, nowBar,
                                    true);
                        } else {
                            finishImport(document, appSettings, notifications, nowBar, false);
                        }
                    })
                    .show();
        }

        private void confirmSensitiveImport(SettingsTransfer.Document document,
                boolean appSettings, boolean notifications, boolean nowBar,
                boolean authentication) {
            new AppDialog(requireContext())
                    .setTitle("Import authentication?")
                    .setMessage(SettingsTransfer.SECURITY_WARNING
                            + "\n\nThis replaces ChatGPT sign-in on this device with the tokens "
                            + "from the file.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Import anyway", (dialog, which) ->
                            finishImport(document, appSettings, notifications, nowBar,
                                    authentication))
                    .show();
        }

        private void finishImport(SettingsTransfer.Document document, boolean appSettings,
                boolean notifications, boolean nowBar, boolean authentication) {
            try {
                SettingsTransferStore.ApplyResult result = SettingsTransferStore.apply(
                        requireContext(), document, appSettings, notifications, nowBar,
                        authentication);
                pendingImportDocument = null;
                StringBuilder message = new StringBuilder("Imported ");
                for (int i = 0; i < result.appliedSections.size(); i++) {
                    if (i > 0) message.append(", ");
                    message.append(SettingsTransfer.sectionTitle(result.appliedSections.get(i)));
                }
                message.append('.');
                if (result.authenticationImported) {
                    message.append(" Authentication replaced — keep the file private.");
                }
                Toast.makeText(requireContext(), message.toString(), Toast.LENGTH_LONG).show();
                requireActivity().recreate();
            } catch (Exception exception) {
                Toast.makeText(requireContext(),
                        exception.getMessage() == null || exception.getMessage().isEmpty()
                                ? "Could not import transfer file."
                                : exception.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        }
    }
}
