package dev.bennett.codexmeter;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

public final class UsagePaceDemoActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String design = getIntent().getStringExtra("design");
        if (design != null && !design.isEmpty()) {
            AppPreferences.setDesign(this, design);
        }
        String theme = getIntent().getStringExtra("theme");
        if (theme != null && !theme.isEmpty()) {
            AppPreferences.setAppTheme(this, theme);
        }
        String duoMode = getIntent().getStringExtra("duo_layout");
        if (duoMode != null && !duoMode.isEmpty()) {
            AppPreferences.setGlassDuoMode(this, duoMode);
        }
        String top = getIntent().getStringExtra("top_activity");
        if (top != null && !top.isEmpty()) {
            try {
                startActivity(top.startsWith("signin:")
                        ? SignInActivity.intent(this, UsageProvider.fromId(top.substring(7)))
                        : new Intent(this, Class.forName("dev.bennett.codexmeter." + top)));
            } catch (ClassNotFoundException missing) {
                android.util.Log.w("UsagePaceDemo", "No screen " + top);
            }
            finish();
            return;
        }
        if (getIntent().getBooleanExtra("enter_demo", false)
                || getIntent().getBooleanExtra("leave_demo", false)) {
            try {
                if (getIntent().getBooleanExtra("enter_demo", false)) {
                    AppPreferences.completeOnboarding(this);
                    DemoMode.enter(this);
                } else {
                    DemoMode.leave(this);
                }
            } catch (Exception exception) {
                throw new IllegalStateException("Could not change demo mode", exception);
            }
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        String settingsPage = getIntent().getStringExtra("open_settings_page");
        if (settingsPage != null && !settingsPage.isEmpty()) {
            startActivity(new Intent(this, SettingsActivity.class)
                    .putExtra("settings_page", settingsPage)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        String onboardingStep = getIntent().getStringExtra("onboarding_step");
        if (onboardingStep != null && !onboardingStep.isEmpty()) {
            java.util.List<UsageProvider> providers = new java.util.ArrayList<>();
            String ids = getIntent().getStringExtra("onboarding_providers");
            if (ids != null && !ids.isEmpty()) {
                for (String id : ids.split(",")) {
                    providers.add(UsageProvider.fromId(id.trim()));
                }
            }
            AppPreferences.setOnboardingProviders(this, providers);
            if (!providers.isEmpty()) {
                ProviderPreferences.setEnabledProviders(this, providers);
            }
            AppPreferences.setOnboardingStep(this, Integer.parseInt(onboardingStep.trim()));
            if (getIntent().getBooleanExtra("onboarding_codex_signed_in", false)) {
                try {
                    SecureTokenStore.save(this, new AuthTokens(
                            "debug-demo-access", "debug-demo-refresh", "", Long.MAX_VALUE,
                            "debug-demo-account", "demo@codexmeter.local"));
                } catch (Exception exception) {
                    throw new IllegalStateException("Could not seed the Codex sign-in", exception);
                }
            }
        }
        String signInProvider = getIntent().getStringExtra("signin_provider");
        if (signInProvider != null && !signInProvider.isEmpty()) {
            startActivity(SignInActivity.intent(this, UsageProvider.fromId(signInProvider))
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        String cloud = getIntent().getStringExtra("demo_cloud");
        if (cloud != null && !cloud.isEmpty()) {
            seedCloud(cloud);
            try {
                AppPreferences.completeOnboarding(this);
                AppPreferences.markWhatsNewSeen(this);
                DemoMode.enter(this);
            } catch (Exception exception) {
                throw new IllegalStateException("Could not seed demo providers", exception);
            }
            String open = getIntent().getStringExtra("open_cloud");
            if (open != null && !open.isEmpty()) {
                Intent page = open.equals("agents") ? CloudAccountActivity.agents(this)
                        : open.startsWith("agent:") ? CloudAccountActivity.agent(this, open.substring(6))
                        : open.equals("settings") ? new Intent(this, SettingsActivity.class)
                        : CloudAccountActivity.intent(this);
                startActivity(page.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
                return;
            }
        }
        String accountsPage = getIntent().getStringExtra("open_provider_accounts");
        String screen = getIntent().getStringExtra("open_activity");
        if (screen != null && !screen.isEmpty()) {
            try {
                startActivity(new Intent(this, Class.forName("dev.bennett.codexmeter." + screen))
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ClassNotFoundException missing) {
                android.util.Log.w("UsagePaceDemo", "No screen " + screen);
            }
            finish();
            return;
        }
        if (getIntent().getBooleanExtra("open_usage_history", false)) {
            startActivity(new Intent(this, UsageHistoryActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        String widgetMetric = getIntent().getStringExtra("open_widget_metric");
        if (widgetMetric != null && !widgetMetric.isEmpty()) {
            int widgetId = getIntent().getIntExtra("appWidgetId", 42);
            WidgetOptions defaults = AppPreferences.loadDefaultWidgetOptions(this);
            AppPreferences.saveWidgetOptions(this, widgetId, new WidgetOptions(
                    defaults.layout, defaults.density, defaults.surfaceStyle,
                    defaults.graphicScale, defaults.theme, defaults.accent, defaults.opacity,
                    defaults.resetMode, defaults.displayMode, widgetMetric,
                    defaults.showTitle, defaults.showPlan, defaults.showUpdated,
                    defaults.showRefresh, defaults.showResetCredits, defaults.showResetAction)
                    .withPercentSymbol(defaults.showPercentSymbol));
            startActivity(new Intent(this, WidgetConfigActivity.class)
                    .putExtra("appWidgetId", widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        if (getIntent().getBooleanExtra("resume_live_settings", false)) {
            startActivity(new Intent(this, SettingsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        String claudeScenario = getIntent().getStringExtra("claude_scenario");
        if (claudeScenario != null && !claudeScenario.isEmpty()) {
            try {
                seedClaude(claudeScenario);
                if (getIntent().getBooleanExtra("reset_refill_wait", false)) {
                    seedRefillWait();
                }
                String open = getIntent().getStringExtra("claude_open");
                PriorityPrefs.setViewEnabled(this, true);
                PriorityPrefs.setTabSelected(this, "priority".equals(open));
                Intent next = open != null && open.startsWith("settings:")
                        ? new Intent(this, SettingsActivity.class)
                                .putExtra(SettingsActivity.EXTRA_PAGE, open.substring(9))
                        : "history".equals(open) || "history_cursor".equals(open)
                                || "history_codex".equals(open)
                        ? new Intent(this, UsageHistoryActivity.class)
                                .putExtra(UsageHistoryActivity.EXTRA_PROVIDER, "history".equals(open)
                                        ? UsageProvider.CLAUDE_CODE.id : "history_codex".equals(open)
                                        ? UsageProvider.CODEX.id : UsageProvider.GROK_BUILD.id)
                        : "reset".equals(open)
                        ? ResetCreditActivity.intent(this, UsageProvider.CLAUDE_CODE)
                        : new Intent(this, MainActivity.class)
                                .putExtra(MainActivity.EXTRA_PROVIDER, "priority".equals(open)
                                        ? null : UsageProvider.CLAUDE_CODE.id);
                startActivity(next.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK
                        | Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception exception) {
                throw new IllegalStateException("Could not seed Claude demo", exception);
            } finally {
                finish();
            }
            return;
        }
        try {
            String creditsBalance = getIntent().getStringExtra("credits_balance");
            boolean creditsNone = getIntent().getBooleanExtra("credits_none", false);
            long now = System.currentTimeMillis();
            ProviderAccountSlots.forgetAll(this);
            long fiveHourReset = now - TimeUnit.HOURS.toMillis(1)
                    + TimeUnit.HOURS.toMillis(5);
            long weeklyReset = now - TimeUnit.HOURS.toMillis(1)
                    + TimeUnit.DAYS.toMillis(7);
            UsageSnapshot snapshot = new UsageSnapshot("pro", true, false,
                    new UsageWindow(37, TimeUnit.HOURS.toSeconds(5), 0L,
                            fiveHourReset / 1000L),
                    new UsageWindow(61, TimeUnit.DAYS.toSeconds(7), 0L,
                            weeklyReset / 1000L),
                    Arrays.asList(new UsageLimit(
                            "codex-spark",
                            "GPT-5.3-Codex-Spark",
                            "codex_bengalfox",
                            true,
                            false,
                            new UsageWindow(24, TimeUnit.HOURS.toSeconds(5), 0L,
                                    (now + TimeUnit.HOURS.toMillis(3)) / 1000L),
                            new UsageWindow(42, TimeUnit.DAYS.toSeconds(7), 0L,
                                    (now + TimeUnit.DAYS.toMillis(5)) / 1000L))),
                    creditsNone
                            ? new UsageCredits(false, false, "")
                            : new UsageCredits(true, false,
                                    creditsBalance == null ? "2500" : creditsBalance),
                    3,
                    now);
            SecureTokenStore.save(this, new AuthTokens(
                    "debug-demo-access", "debug-demo-refresh", "", Long.MAX_VALUE,
                    "debug-demo-account", "demo@codexmeter.local"));
            AppPreferences.saveSnapshot(this, snapshot);
            seedHistory(now, fiveHourReset, weeklyReset);
            AppPreferences.saveResetCredits(this, new ResetCreditsSnapshot(3, Arrays.asList(
                    new RateLimitResetCredit("demo-soon", "both", "available", now,
                            now + TimeUnit.DAYS.toMillis(1), "Reset credit 1", ""),
                    new RateLimitResetCredit("demo-middle", "both", "available", now,
                            now + TimeUnit.DAYS.toMillis(3), "Reset credit 2", ""),
                    new RateLimitResetCredit("demo-later", "both", "available", now,
                            now + TimeUnit.DAYS.toMillis(7), "Reset credit 3", "")),
                    now));
            AppPreferences.setRefreshOnLaunch(this, false);
            AppPreferences.setDashboardVisibility(this, true, true, true, true, true, true, true);
            AppPreferences.completeOnboarding(this);
            AppPreferences.markWhatsNewSeen(this);
            for (UsageProvider p : UsageProvider.values()) {
                UsageRefillAlerts.clear(this, p);
            }
            if (getIntent().getBooleanExtra("demo_providers", false)) {
                seedProviders(now);
                if (getIntent().getBooleanExtra("demo_accounts", false)) {
                    seedAccounts(now);
                }
                if (getIntent().getBooleanExtra("demo_pooling", false)) {
                    seedPooling(now);
                }
            }
            UsagePacePreferences.setEnabled(this, true);
            UsagePacePreferences.setSensitivity(this, UsagePace.BALANCED);
            PriorityPrefs.setViewEnabled(this, true);
            PriorityPrefs.setTabSelected(this, getIntent().getBooleanExtra("open_priority", false));
            PriorityPrefs.setMeters(this, getIntent().getBooleanExtra("demo_pinned", false)
                    ? Arrays.asList("codex:five_hour", "claude_code:five_hour", "codex:weekly", "cursor:monthly")
                    : java.util.Collections.<String>emptyList());
            PriorityPrefs.setPinnedCarousel(this, !getIntent().getBooleanExtra("demo_pinned_list", false));
            String newModels = getIntent().getStringExtra("demo_new_models");
            if (newModels != null && !newModels.isEmpty()) {
                seedNewModels(newModels, now);
            }
            if (getIntent().getBooleanExtra("demo_notifications_on", false)) {
                ResetAlertPreferences.save(this, ResetAlertPreferences.STYLE_NOTIFICATION,
                        ResetAlertPreferences.getMetric(this), ResetAlertPreferences.getThreshold(this));
            }
            if (getIntent().getBooleanExtra("demo_refill_notification", false)) {
                UsageRefillAlerts.post(this, UsageProvider.CLAUDE_CODE, 0, "5-hour", -1);
            }
            boolean livePreview = getIntent().getBooleanExtra("start_live_preview", false);
            if (livePreview && !NowBarManager.startPreview(this)) {
                throw new IllegalStateException("Could not start live notification preview");
            }
            Intent next = new Intent(this, livePreview ? SettingsActivity.class : MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            if (accountsPage != null && !accountsPage.isEmpty()) {
                next = ProviderAccountsActivity.intent(this, UsageProvider.fromId(accountsPage))
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            if (getIntent().getBooleanExtra("open_widget_accounts", false)) {
                ProviderPreferences.setWidgetProviders(this, 42,
                        Arrays.asList(UsageProvider.CODEX, UsageProvider.GROK_BUILD));
                next = new Intent(this, WidgetConfigActivity.class).putExtra("appWidgetId", 42)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            if (getIntent().getBooleanExtra("open_lock_widget_accounts", false)) {
                ProviderPreferences.setWidgetProviders(this, 43,
                        Arrays.asList(UsageProvider.CODEX));
                next = new Intent(this, LockWidgetConfigActivity.class)
                        .putExtra("appWidgetId", 43)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            String openProvider = getIntent().getStringExtra("open_provider");
            if (openProvider != null && !livePreview && accountsPage == null) {
                ProviderPreferences.setSelected(this, UsageProvider.fromId(openProvider));
                PriorityPrefs.setTabSelected(this, false);
                next.putExtra(MainActivity.EXTRA_PROVIDER, openProvider);
            }
            startActivity(next);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not seed usage pace demo", exception);
        } finally {
            finish();
        }
    }

    private void seedClaude(String scenario) throws Exception {
        if ("tester".equals(scenario)) {
            seedTester();
            return;
        }
        long now = System.currentTimeMillis();
        long day = TimeUnit.DAYS.toMillis(1);
        long weekSeconds = TimeUnit.DAYS.toSeconds(7);
        boolean expired = "expired".equals(scenario);
        long weeklyReset = expired ? now - TimeUnit.HOURS.toMillis(9) : now + 6 * day;
        int weeklyUsed = expired ? 100 : 4;
        String plan = "legacy_badge".equals(scenario) ? "Max 20x" : "Ultra";
        UsageSnapshot snapshot = new UsageSnapshot(plan, true, false, null,
                new UsageWindow(weeklyUsed, weekSeconds, 0L, weeklyReset / 1000L),
                Arrays.asList(new UsageLimit(ClaudeUsageParser.LIMIT_ID_PREFIX
                        + "weekly_scoped_fable", "Fable only", "", true, false,
                        new UsageWindow(2, weekSeconds, 0L, weeklyReset / 1000L), null)),
                null, -1, now);
        SecureTokenStore.save(this, UsageProvider.CLAUDE_CODE, new AuthTokens(
                "debug-demo-access", "debug-demo-refresh", "", Long.MAX_VALUE,
                "debug-demo-org", "demo@codexmeter.local"));
        ProviderPreferences.saveSnapshot(this, UsageProvider.CLAUDE_CODE, snapshot);
        ProviderPreferences.setRateLimitedAt(this, UsageProvider.CLAUDE_CODE, now);
        if ("sign_in_again".equals(scenario)) {
            ProviderPreferences.setLastError(this, UsageProvider.CLAUDE_CODE,
                    ClaudeUsageApi.SIGN_IN_AGAIN_MESSAGE);
        }
        if ("resets".equals(scenario)) {
            seedClaudeResets(now, weeklyReset);
        }
        AppPreferences.setRefreshOnLaunch(this, false);
        AppPreferences.completeOnboarding(this);
        AppPreferences.markWhatsNewSeen(this);
    }

    private void seedTester() throws Exception {
        String claudePlan = getIntent().getStringExtra("claude_plan");
        String codexPlan = getIntent().getStringExtra("codex_plan");
        long now = System.currentTimeMillis();
        long minute = TimeUnit.MINUTES.toMillis(1);
        long fiveSeconds = TimeUnit.HOURS.toSeconds(5);
        long weekSeconds = TimeUnit.DAYS.toSeconds(7);
        long weeklyReset = now + TimeUnit.DAYS.toMillis(3) + TimeUnit.HOURS.toMillis(4);
        SecureTokenStore.clear(this);
        AppPreferences.clearSnapshot(this);
        for (UsageProvider p : new UsageProvider[] {UsageProvider.CLAUDE_CODE, UsageProvider.GROK_BUILD}) {
            SecureTokenStore.save(this, p, new AuthTokens("debug-demo-access", "debug-demo-refresh",
                    "", Long.MAX_VALUE, "debug-demo-account", "demo@codexmeter.local"));
            ProviderPreferences.setRateLimitedAt(this, p, now);
        }
        String body = "{\"five_hour\":{\"utilization\":null,\"resets_at\":null},"
                + "\"seven_day\":{\"utilization\":38,\"resets_at\":\""
                + java.time.Instant.ofEpochMilli(weeklyReset) + "\"}}";
        ProviderPreferences.saveSnapshot(this, UsageProvider.CLAUDE_CODE,
                ClaudeUsageParser.parse(body, claudePlan == null || claudePlan.isEmpty()
                        ? "Pro" : claudePlan, now));
        UsageHistory five = UsageHistory.empty(UsageHistory.FIVE_HOUR);
        long[] earlierResets = {now - 12 * minute - TimeUnit.HOURS.toMillis(10),
                now - 12 * minute - TimeUnit.HOURS.toMillis(5)};
        int[][] earlier = {{4, 11, 19, 27, 33, 41}, {6, 15, 29, 44, 58, 71}};
        for (int w = 0; w < earlier.length; w++) {
            for (int i = 0; i < earlier[w].length; i++) {
                five = five.append(new UsageWindow(earlier[w][i], fiveSeconds, 0L,
                        earlierResets[w] / 1000L), earlierResets[w] - TimeUnit.HOURS.toMillis(5)
                        + (i + 1) * 45 * minute);
            }
        }
        long lastReset = now - 12 * minute;
        for (int i = 0; i < 35; i++) {
            five = five.append(new UsageWindow(Math.min(100, 2 + i * 2), fiveSeconds, 0L,
                    lastReset / 1000L), lastReset - TimeUnit.HOURS.toMillis(5) + (i + 1) * 8 * minute);
        }
        ProviderPreferences.saveUsageHistory(this, UsageProvider.CLAUDE_CODE, five);
        UsageHistory weekly = UsageHistory.empty(UsageHistory.WEEKLY);
        for (int i = 0; i < 38; i++) {
            long observed = weeklyReset - TimeUnit.DAYS.toMillis(7) + (i + 1) * 2 * TimeUnit.HOURS.toMillis(1);
            weekly = weekly.append(new UsageWindow(i, weekSeconds, 0L, weeklyReset / 1000L), observed);
        }
        ProviderPreferences.saveUsageHistory(this, UsageProvider.CLAUDE_CODE, weekly);
        long cycleStart = now - TimeUnit.DAYS.toMillis(19);
        long cycleEnd = cycleStart + TimeUnit.DAYS.toMillis(30);
        ProviderPreferences.saveSnapshot(this, UsageProvider.GROK_BUILD, GrokBuildUsageParser.parse(
                "{\"billingCycleStart\":\"" + cycleStart + "\",\"billingCycleEnd\":\"" + cycleEnd
                        + "\",\"planUsage\":{\"includedSpend\":540,\"limit\":2000,"
                        + "\"totalPercentUsed\":27,\"autoPercentUsed\":20,\"apiPercentUsed\":7}}",
                "Pro", now));
        UsageHistory monthly = UsageHistory.empty(UsageHistory.MONTHLY);
        for (int i = 0; i <= 19; i++) {
            monthly = monthly.append(new UsageWindow((int) Math.round(i * 27 / 19.0),
                    TimeUnit.DAYS.toSeconds(30), 0L, cycleEnd / 1000L),
                    cycleStart + i * TimeUnit.DAYS.toMillis(1) - (i == 19 ? minute : 0));
        }
        ProviderPreferences.saveUsageHistory(this, UsageProvider.GROK_BUILD, monthly);
        java.util.List<UsageProvider> enabled = new java.util.ArrayList<>(Arrays.asList(
                UsageProvider.CLAUDE_CODE, UsageProvider.GROK_BUILD));
        if (codexPlan != null && !codexPlan.isEmpty()) {
            SecureTokenStore.save(this, UsageProvider.CODEX, new AuthTokens("debug-demo-access",
                    "debug-demo-refresh", "", Long.MAX_VALUE, "debug-demo-account",
                    "demo@codexmeter.local"));
            ProviderPreferences.setRateLimitedAt(this, UsageProvider.CODEX, now);
            UsageWindow codexWeek = new UsageWindow(45, weekSeconds, 0L, weeklyReset / 1000L);
            ProviderPreferences.saveSnapshot(this, UsageProvider.CODEX,
                    new UsageSnapshot(codexPlan, true, false, null, codexWeek, now));
            UsageHistory codexWeekly = UsageHistory.empty(UsageHistory.WEEKLY);
            for (int i = 0; i <= 45; i += 3) {
                codexWeekly = codexWeekly.append(new UsageWindow(i, weekSeconds, 0L,
                        weeklyReset / 1000L), weeklyReset - TimeUnit.DAYS.toMillis(7)
                        + (i + 1) * TimeUnit.HOURS.toMillis(2));
            }
            ProviderPreferences.saveUsageHistory(this, UsageProvider.CODEX, codexWeekly);
            enabled.add(UsageProvider.CODEX);
        }
        ProviderPreferences.setEnabledProviders(this, enabled);
        ProviderPreferences.setSelected(this, UsageProvider.CLAUDE_CODE);
        ModelDiscovery.State state = new ModelDiscovery.State();
        java.util.List<ModelDiscovery.Model> base = Arrays.asList(
                new ModelDiscovery.Model("anthropic/claude-fable-5", "Claude Fable 5", "", 0L, ""),
                new ModelDiscovery.Model("google/gemini-4-carbon", "Gemini 4 Carbon", "", 0L, ""));
        ModelDiscovery.observe(state, ModelDiscovery.Source.OPENROUTER, ModelDiscoveryStore.ACCOUNT,
                base, true, now - TimeUnit.HOURS.toMillis(3));
        java.util.List<ModelDiscovery.Model> later = new java.util.ArrayList<>(base);
        later.add(new ModelDiscovery.Model("anthropic/claude-fable-5.1", "Claude Fable 5.1", "", 0L, ""));
        later.add(new ModelDiscovery.Model("google/gemini-4-hydrogen", "Gemini 4 Hydrogen", "", 0L, ""));
        ModelDiscovery.observe(state, ModelDiscovery.Source.OPENROUTER, ModelDiscoveryStore.ACCOUNT,
                later, true, now - TimeUnit.HOURS.toMillis(2));
        ModelDiscovery.observe(state, ModelDiscovery.Source.OPENROUTER, ModelDiscoveryStore.ACCOUNT,
                later, true, now - TimeUnit.HOURS.toMillis(1));
        ModelDiscoveryStore.seedForDemo(this, state);
        UsagePacePreferences.setEnabled(this, true);
        AppPreferences.setRefreshOnLaunch(this, false);
        AppPreferences.completeOnboarding(this);
        AppPreferences.markWhatsNewSeen(this);
        for (UsageProvider p : UsageProvider.values()) {
            UsageRefillAlerts.clear(this, p);
        }
    }

    private void seedClaudeResets(long now, long weeklyReset) throws Exception {
        UsageProvider p = UsageProvider.CLAUDE_CODE;
        ProviderAlerts.clear(this, p);
        ProviderPreferences.saveSavedResets(this, p, null);
        long expires = now + TimeUnit.DAYS.toMillis(119);
        String full = "{\"id\":\"g_full\",\"type\":\"full\",\"resets_total\":2,\"resets_left\":2,"
                + "\"usable_now\":true,\"ends_at\":\"" + java.time.Instant.ofEpochMilli(expires) + "\"}";
        String weekly = "{\"id\":\"g_week\",\"type\":\"weekly\",\"clears\":[\"seven_day\"],\"resets_total\":1,"
                + "\"resets_left\":1,\"usable_now\":true,\"ends_at\":\""
                + java.time.Instant.ofEpochMilli(expires + TimeUnit.DAYS.toMillis(4)) + "\"}";
        String fable2 = "{\"id\":\"g_fable\",\"model\":\"fable\",\"type\":\"full\",\"resets_total\":2,\"resets_left\":2,"
                + "\"usable_now\":false,\"unavailable_reason\":\"needs_limit\",\"ends_at\":\""
                + java.time.Instant.ofEpochMilli(now + TimeUnit.DAYS.toMillis(30)) + "\"}";
        String fable1 = fable2.replace("\"resets_left\":2", "\"resets_left\":1");
        ProviderPreferences.saveSavedResets(this, p, ClaudeSavedResets.fromApiJson(new org.json.JSONObject(
                "{\"eligible\":true,\"grants\":[" + full + "," + fable2 + "]}"), now));
        ProviderPreferences.saveSavedResets(this, p, ClaudeSavedResets.fromApiJson(new org.json.JSONObject(
                "{\"eligible\":true,\"grants\":[" + full + "," + fable1 + "]}"), now));
        long weekSeconds = TimeUnit.DAYS.toSeconds(7);
        ProviderPreferences.saveSnapshot(this, p, new UsageSnapshot("Ultra", true, false, null,
                new UsageWindow(4, weekSeconds, 0L, weeklyReset / 1000L),
                Arrays.asList(new UsageLimit(ClaudeUsageParser.LIMIT_ID_PREFIX + "weekly_scoped_fable",
                        "Fable only", "", true, true, new UsageWindow(100, weekSeconds, 0L, weeklyReset / 1000L),
                        null)), null, -1, now - 60_000L));
        ProviderPreferences.saveSnapshot(this, p, new UsageSnapshot("Ultra", true, false, null,
                new UsageWindow(4, weekSeconds, 0L, weeklyReset / 1000L),
                Arrays.asList(new UsageLimit(ClaudeUsageParser.LIMIT_ID_PREFIX + "weekly_scoped_fable",
                        "Fable only", "", true, false, new UsageWindow(0, weekSeconds, 0L,
                                (now + 7 * TimeUnit.DAYS.toMillis(1)) / 1000L), null)), null, -1, now));
        ProviderPreferences.saveSavedResets(this, p, ClaudeSavedResets.fromApiJson(new org.json.JSONObject(
                "{\"eligible\":true,\"next_grant_id\":\"g_full\",\"grants\":[" + full + "," + weekly + ","
                        + fable1 + "]}"), now));
    }

    private void seedNewModels(String mode, long now) {
        ModelDiscovery.State state = new ModelDiscovery.State();
        java.util.List<ModelDiscovery.Model> base = Arrays.asList(
                new ModelDiscovery.Model("openai/gpt-5.5", "GPT-5.5", "", 0L, ""),
                new ModelDiscovery.Model("google/gemini-3-pro", "Gemini 3 Pro", "", 0L, ""));
        ModelDiscovery.observe(state, ModelDiscovery.Source.OPENROUTER, ModelDiscoveryStore.ACCOUNT,
                base, true, now - TimeUnit.HOURS.toMillis(3));
        java.util.List<ModelDiscovery.Model> later = new java.util.ArrayList<>(base);
        if ("relevant".equals(mode)) {
            later.add(new ModelDiscovery.Model("openai/gpt-5.6-codex", "GPT-5.6-Codex", "", 0L, ""));
        }
        later.add(new ModelDiscovery.Model("google/gemini-3.5-flash", "Gemini 3.5 Flash", "", 0L, ""));
        later.add(new ModelDiscovery.Model("qwen/qwen3.8-coder", "Qwen3.8 Coder", "", 0L, ""));
        ModelDiscovery.observe(state, ModelDiscovery.Source.OPENROUTER, ModelDiscoveryStore.ACCOUNT,
                later, true, now - TimeUnit.HOURS.toMillis(2));
        ModelDiscovery.observe(state, ModelDiscovery.Source.OPENROUTER, ModelDiscoveryStore.ACCOUNT,
                later, true, now - TimeUnit.HOURS.toMillis(1));
        ModelDiscoveryStore.seedForDemo(this, state);
        PriorityPrefs.setViewEnabled(this, true);
    }

    private void seedProviders(long now) throws Exception {
        long nowSeconds = now / 1000L;
        // demo_burn: Claude's week ends in 20 hours and Grok Build's month in 5 days, both with plenty left
        boolean burn = getIntent().getBooleanExtra("demo_burn", false);
        String claude = "{\"plan_type\":\"max\",\"allowed\":true,\"limit_reached\":false,"
                + "\"five_hour\":" + window(getIntent().getBooleanExtra("demo_claude_used_up", false)
                        ? 100 : 71, 18000, nowSeconds + 52 * 60) + ","
                + "\"weekly\":" + (burn ? window(38, 604800, nowSeconds + 20 * 3600)
                        : window(34, 604800, nowSeconds + 5 * 86400)) + ","
                + "\"fetched_at\":" + (now - 600000) + "}";
        String cursor = "{\"plan_type\":\"pro\",\"allowed\":true,\"limit_reached\":false,"
                + "\"monthly\":" + window(getIntent().getBooleanExtra("demo_cursor_used_up", false)
                        ? 100 : burn ? 40 : 27, 2592000, nowSeconds + (burn ? 5 : 11) * 86400) + ","
                + "\"fetched_at\":" + (now - 900000) + "}";
        seedProvider(UsageProvider.CLAUDE_CODE, claude);
        seedProvider(UsageProvider.GROK_BUILD, cursor);
        if (getIntent().getBooleanExtra("demo_more_tabs", false)) {
            seedProvider(UsageProvider.ANTIGRAVITY, cursor);
            seedProvider(UsageProvider.COPILOT, cursor);
            ProviderPreferences.setEnabledProviders(this, Arrays.asList(UsageProvider.CLAUDE_CODE,
                    UsageProvider.GROK_BUILD, UsageProvider.CODEX, UsageProvider.ANTIGRAVITY, UsageProvider.COPILOT));
        } else {
            ProviderPreferences.setEnabledProviders(this, Arrays.asList(UsageProvider.CODEX,
                    UsageProvider.CLAUDE_CODE, UsageProvider.GROK_BUILD));
        }
        if (getIntent().getBooleanExtra("demo_opencode_free", false)) {
            SecureTokenStore.save(this, UsageProvider.OPENCODE_FREE, new ProviderClients.OpenCodeFreeClient()
                    .connectWithoutAccount(this));
            ProviderPreferences.saveSnapshot(this, UsageProvider.OPENCODE_FREE, OpenCodeFree.snapshot(now));
            java.util.List<UsageProvider> enabled = new java.util.ArrayList<>(
                    ProviderPreferences.getEnabled(this));
            enabled.add(UsageProvider.OPENCODE_FREE);
            ProviderPreferences.setEnabledProviders(this, enabled);
        }
        ProviderPreferences.setSelected(this, UsageProvider.CODEX);
    }

    private void seedAccounts(long now) throws Exception {
        long nowSeconds = now / 1000L;
        UsageProvider claude = UsageProvider.CLAUDE_CODE;
        SecureTokenStore.save(this, claude, new AuthTokens("debug-work-access", "debug-work-refresh",
                "", Long.MAX_VALUE, "debug-account-work", "alex@studio.work"));
        ProviderPreferences.setEmail(this, claude, "alex@studio.work");
        ProviderPreferences.saveSnapshot(this, claude, UsageSnapshot.fromJson(new org.json.JSONObject(
                "{\"plan_type\":\"Max\",\"allowed\":true,\"limit_reached\":false,"
                        + "\"five_hour\":" + window(71, 18000, nowSeconds + 52 * 60) + ","
                        + "\"weekly\":" + window(34, 604800, nowSeconds + 5 * 86400) + ","
                        + "\"fetched_at\":" + now + "}")));
        ProviderPreferences.setRateLimitedAt(this, claude, now);
        SecureTokenStore.saveSignIn(this, claude, new AuthTokens("debug-personal-access",
                "debug-personal-refresh", "", Long.MAX_VALUE, "debug-account-personal",
                "alex@personal.dev"));
        ProviderPreferences.setEmail(this, claude, "alex@personal.dev");
        ProviderPreferences.saveSnapshot(this, claude, UsageSnapshot.fromJson(new org.json.JSONObject(
                "{\"plan_type\":\"Pro\",\"allowed\":true,\"limit_reached\":false,"
                        + "\"five_hour\":" + window(18, 18000, nowSeconds + 3 * 3600) + ","
                        + "\"weekly\":" + window(62, 604800, nowSeconds + 2 * 86400) + ","
                        + "\"fetched_at\":" + now + "}")));
        ProviderPreferences.setRateLimitedAt(this, claude, now);
        if (!getIntent().getBooleanExtra("demo_accounts_personal", false)
                && !ProviderAccountSlots.switchTo(this, claude, "id:debug-account-work")) {
            throw new IllegalStateException("The work account wasn't set aside");
        }
        ProviderPreferences.setSelected(this, claude);
    }

    private void seedPooling(long now) throws Exception {
        long nowSeconds = now / 1000L;
        UsageProvider codex = UsageProvider.CODEX;
        SecureTokenStore.save(this, new AuthTokens("debug-personal-access",
                "debug-personal-refresh", "", Long.MAX_VALUE, "debug-chatgpt-personal",
                "alex@personal.dev"));
        SecureTokenStore.saveSignIn(this, codex, new AuthTokens("debug-team-access",
                "debug-team-refresh", "", Long.MAX_VALUE, "debug-chatgpt-team",
                "alex@studio.work"));
        AppPreferences.saveSnapshot(this, UsageSnapshot.fromJson(new org.json.JSONObject(
                "{\"plan_type\":\"team\",\"allowed\":true,\"limit_reached\":false,"
                        + "\"five_hour\":" + window(82, 18000, nowSeconds + 2 * 3600) + ","
                        + "\"weekly\":" + window(45, 604800, nowSeconds + 3 * 86400) + ","
                        + "\"fetched_at\":" + now + "}")));
        if (!ProviderAccountSlots.switchTo(this, codex, "id:debug-chatgpt-personal")) {
            throw new IllegalStateException("The personal ChatGPT account wasn't set aside");
        }
        UsageProvider grok = UsageProvider.GROK;
        SecureTokenStore.save(this, grok, new AuthTokens("debug-grok-access",
                "debug-grok-refresh", "", Long.MAX_VALUE, "debug-grok-account",
                "alex@personal.dev"));
        ProviderPreferences.setEmail(this, grok, "alex@personal.dev");
        ProviderPreferences.saveSnapshot(this, grok, UsageSnapshot.fromJson(new org.json.JSONObject(
                "{\"plan_type\":\"SuperGrok\",\"allowed\":true,\"limit_reached\":false,"
                        + "\"weekly\":" + window(58, 604800, nowSeconds + 4 * 86400) + ","
                        + "\"monthly\":" + window(63, 2592000, nowSeconds + 19 * 86400) + ","
                        + "\"fetched_at\":" + now + "}")));
        ProviderPreferences.setEmail(this, UsageProvider.GROK_BUILD, "alex@studio.work");
        ProviderPreferences.setShown(this, UsageProvider.GROK_BUILD);
        ProviderPreferences.setFamilyViewAll(this, codex, false);
        ProviderPreferences.setFamilyViewAll(this, grok, false);
        String all = getIntent().getStringExtra("demo_view_all");
        if (all != null) {
            for (String id : all.split(",")) {
                UsageProvider provider = UsageProvider.fromId(id.trim());
                if (provider != null) ProviderPreferences.setFamilyViewAll(this, provider, true);
            }
        }
        ProviderPreferences.setSelected(this, codex);
    }

    private void seedProvider(UsageProvider provider, String json) throws Exception {
        SecureTokenStore.save(this, provider, new AuthTokens(
                "debug-demo-access", "debug-demo-refresh", "", Long.MAX_VALUE,
                "debug-demo-account", "demo@codexmeter.local"));
        ProviderPreferences.saveSnapshot(this, provider,
                UsageSnapshot.fromJson(new org.json.JSONObject(json)));
    }

    private static String window(int used, long seconds, long resetAt) {
        return "{\"used_percent\":" + used + ",\"limit_window_seconds\":" + seconds
                + ",\"reset_after_seconds\":0,\"reset_at\":" + resetAt + "}";
    }

    private void seedHistory(long now, long fiveHourReset, long weeklyReset) {
        UsageHistory five = UsageHistory.empty(UsageHistory.FIVE_HOUR);
        int[][] fiveShapes = {
                {3, 7, 12, 18, 22},
                {6, 14, 25, 33, 41},
                {12, 30, 52, 74, 96},
                {10, 26, 38, 61, 83},
        };
        for (int window = fiveShapes.length; window >= 1; window--) {
            long reset = fiveHourReset - TimeUnit.HOURS.toMillis(5L * window);
            int[] shape = fiveShapes[fiveShapes.length - window];
            for (int point = 0; point < shape.length; point++) {
                long observed = reset - TimeUnit.HOURS.toMillis(5)
                        + TimeUnit.MINUTES.toMillis(45L * (point + 1));
                five = five.append(new UsageWindow(shape[point],
                        TimeUnit.HOURS.toSeconds(5), 0L, reset / 1000L), observed);
            }
        }
        int[] fiveUsed = {8, 15, 22, 30, 37};
        for (int point = 0; point < fiveUsed.length; point++) {
            five = five.append(new UsageWindow(fiveUsed[point],
                            TimeUnit.HOURS.toSeconds(5), 0L, fiveHourReset / 1000L),
                    now - TimeUnit.MINUTES.toMillis(48L - 12L * point));
        }
        AppPreferences.saveUsageHistory(this, five);

        UsageHistory weekly = UsageHistory.empty(UsageHistory.WEEKLY);
        int[][] weeklyShapes = {
                {5, 9, 14, 22, 30, 38},
                {8, 19, 33, 47, 58, 71},
                {15, 34, 52, 78, 95, 100},
                {11, 24, 39, 52, 66, 84},
        };
        for (int window = weeklyShapes.length; window >= 1; window--) {
            long reset = weeklyReset - TimeUnit.DAYS.toMillis(7L * window);
            int[] shape = weeklyShapes[weeklyShapes.length - window];
            for (int point = 0; point < shape.length; point++) {
                long observed = reset - TimeUnit.DAYS.toMillis(7)
                        + TimeUnit.HOURS.toMillis(24L * (point + 1));
                weekly = weekly.append(new UsageWindow(shape[point],
                        TimeUnit.DAYS.toSeconds(7), 0L, reset / 1000L), observed);
            }
        }
        int[] weeklyUsed = {12, 28, 41, 53, 61};
        for (int point = 0; point < weeklyUsed.length; point++) {
            weekly = weekly.append(new UsageWindow(weeklyUsed[point],
                            TimeUnit.DAYS.toSeconds(7), 0L, weeklyReset / 1000L),
                    now - TimeUnit.MINUTES.toMillis(48L - 12L * point));
        }
        AppPreferences.saveUsageHistory(this, weekly);
    }

    private void seedRefillWait() {
        long now = System.currentTimeMillis();
        for (UsageProvider provider
                : new UsageProvider[] {UsageProvider.CODEX, UsageProvider.CLAUDE_CODE}) {
            ResetAlertPreferences.setLowUsageAutoUseEnabled(this, provider, true);
            ResetAlertPreferences.setLowUsageWaitMinutes(this, provider, false, 60);
            ResetAlertPreferences.setLowUsageWaitMinutes(this, provider, true, 1440);
        }
        ResetAlertPreferences.recordRefillWait(this, UsageProvider.CODEX, "weekly",
                now + TimeUnit.HOURS.toMillis(20), now);
    }

    /** Codex Meter account demo: a phone, a PC that fetches ChatGPT, an offline Mac, two agents. */
    private void seedCloud(String mode) {
        if (!"signed_in".equals(mode) && !"synced".equals(mode)) {
            CloudSync.signOut(this);
            return;
        }
        long now = System.currentTimeMillis();
        CloudSync.State s = new CloudSync.State();
        s.signedIn = true;
        s.name = "This phone";
        s.method = "Codex Meter";
        s.syncOn = "synced".equals(mode);
        if (s.syncOn) {
            try {
                ConnectMeters meters = new ConnectMeters(new byte[32]);
                meters.add(UsageProvider.CODEX, "example", new UsageSnapshot("", true, false,
                        new UsageWindow(37, 18000, 0, 0), new UsageWindow(52, 604800, 0, 0), now), true);
                org.json.JSONArray values = new org.json.JSONArray();
                for (ConnectMeters.Reading r : meters.local.values()) {
                    values.put(new org.json.JSONObject().put("provider", r.provider)
                            .put("at", r.at).put("summary", r.summary));
                }
                getSharedPreferences("cloud_sync", MODE_PRIVATE).edit().putString("examples", values.toString()).apply();
            } catch (Exception failure) {
                throw new IllegalStateException("Could not seed sample readings", failure);
            }
        }
        s.agents.add(new CloudSync.Agent("claude_desktop", "Claude Desktop", now - 3 * 86_400_000L, now - 5 * 60_000L, true, false));
        s.agents.add(new CloudSync.Agent("cursor", "Cursor", now - 9 * 86_400_000L, now - 26 * 3_600_000L, false, false));
        CloudSync.save(this, s);
    }
}
