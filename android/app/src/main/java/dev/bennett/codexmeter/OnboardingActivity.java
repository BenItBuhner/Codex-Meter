package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import dev.bennett.codexmeter.glass.GlassModel;
import dev.oneuiproject.oneui.widget.CardItemView;
import dev.oneuiproject.oneui.widget.RoundedLinearLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * First-run setup built from the same One UI Design Library primitives as the app: welcome,
 * choose providers (nothing preselected), sign in to each chosen provider or skip, then done.
 * In Material 3 Expressive the same steps are drawn with Material views ({@link #expressivePage}).
 */
public final class OnboardingActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    public static final String EXTRA_AUTH_RETURN = "oauth_return";

    private LinearLayout content;
    private Ui.Page page;
    /** Material 3 Expressive: {@link #expressivePage} drawn with Material views, or null for One UI. */
    private ExpressivePages expressive;
    /** The provider step's search text in Material 3 Expressive (One UI's picker keeps its own). */
    private String query = "";
    private boolean dark;
    private int step;
    /** Providers picked on the second step, in enum order; drives the sign-in steps. */
    private final List<UsageProvider> chosen = new ArrayList<>();
    /** Unsaved picks while the provider step is open. */
    private final List<UsageProvider> picked = new ArrayList<>();
    private boolean receiverRegistered;
    private boolean oauthRequested;
    private String authMessage = "";
    private String lastLaunchedAuthUrl = "";

    private final BroadcastReceiver authReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent == null ? null : intent.getAction();
            if (AppConstants.ACTION_OAUTH_READY.equals(action)) {
                String url = intent.getStringExtra(AppConstants.EXTRA_AUTH_URL);
                if (url != null && !url.isEmpty()) {
                    UsageProvider target = currentSignInProvider();
                    authMessage = "Your secure "
                            + (target == null ? "" : target.accountName + " ")
                            + "sign-in is open in the browser.";
                    render();
                    openAuthUrl(url);
                }
                return;
            }
            if (AppConstants.ACTION_OAUTH_RESULT.equals(action)) {
                oauthRequested = false;
                boolean success = intent.getBooleanExtra(AppConstants.EXTRA_SUCCESS, false);
                String message = intent.getStringExtra(AppConstants.EXTRA_MESSAGE);
                UsageProvider target = currentSignInProvider();
                if (success || (target != null
                        && SecureTokenStore.isSignedIn(OnboardingActivity.this, target))) {
                    authMessage = "";
                } else {
                    authMessage = message == null || message.trim().isEmpty()
                            ? "Sign-in did not complete. Please try again."
                            : message;
                }
                render();
            }
        }
    };

    @Override
    protected void onCreate(Bundle bundle) {
        Ui.applySelectedTheme(this);
        super.onCreate(bundle);
        if (AppPreferences.isOnboardingComplete(this)) {
            openMain();
            return;
        }
        this.dark = Ui.isDark(this);
        boolean oauthReturn = getIntent().getBooleanExtra(EXTRA_AUTH_RETURN, false);
        this.oauthRequested = AppPreferences.isOAuthPending(this);
        this.chosen.addAll(AppPreferences.getOnboardingProviders(this));
        this.picked.addAll(this.chosen);
        this.step = OnboardingFlow.initialStep(AppPreferences.getOnboardingStep(this),
                this.chosen.size());
        UsageProvider target = currentSignInProvider();
        if (oauthReturn && target != null && !SecureTokenStore.isSignedIn(this, target)) {
            this.authMessage = "Sign-in did not complete. You can safely try again.";
        }
        if (AppPreferences.isMaterialExpressiveDesign(this)) {
            this.expressive = ExpressivePages.attach(this, GlassScreens.PREFIX + "onboarding",
                    getIntent());
        }
        if (this.expressive == null) {
            this.page = Ui.installPage(this, "Codex Meter", false);
            this.content = this.page.content;
            findViewById(R.id.dashboard_refresh).setEnabled(false);
        }
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (step > OnboardingFlow.STEP_WELCOME) {
                    goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
        render();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        this.oauthRequested = AppPreferences.isOAuthPending(this);
        UsageProvider target = currentSignInProvider();
        if (target != null && !SecureTokenStore.isSignedIn(this, target)
                && intent.getBooleanExtra(EXTRA_AUTH_RETURN, false)) {
            this.authMessage = "Sign-in did not complete. You can safely try again.";
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Back from the browser: show the connected state of the current sign-in step.
        UsageProvider target = currentSignInProvider();
        if ((this.content != null || this.expressive != null) && target != null) {
            if (SecureTokenStore.isSignedIn(this, target)) this.authMessage = "";
            render();
        }
    }

    @Override
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(AppConstants.ACTION_OAUTH_READY);
        filter.addAction(AppConstants.ACTION_OAUTH_RESULT);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(this.authReceiver, filter, AppConstants.INTERNAL_PERMISSION, null,
                        Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(this.authReceiver, filter, AppConstants.INTERNAL_PERMISSION, null);
            }
            this.receiverRegistered = true;
        } catch (RuntimeException exception) {
            this.receiverRegistered = false;
            this.authMessage = "Sign-in updates are unavailable: " + safeMessage(exception);
            render();
        }
    }

    @Override
    protected void onStop() {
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
    public boolean onSupportNavigateUp() {
        goBack();
        return true;
    }

    private void render() {
        if (this.expressive != null) {
            renderExpressive();
            return;
        }
        if (this.content == null) return;
        this.content.removeAllViews();
        this.page.header.setTitle("Codex Meter");
        this.page.header.setBack(this.step > OnboardingFlow.STEP_WELCOME);

        addProgress();
        UsageProvider target = currentSignInProvider();
        if (this.step == OnboardingFlow.STEP_WELCOME) {
            buildWelcome();
        } else if (this.step == OnboardingFlow.STEP_PROVIDERS) {
            buildProviders();
        } else if (target != null) {
            buildSignIn(target);
        } else {
            buildComplete();
        }
        NestedScrollView scroll = findViewById(R.id.dashboard_scroll);
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    private void addProgress() {
        // Before anything is chosen, count the picks so far (at least one sign-in step).
        int planned = this.step <= OnboardingFlow.STEP_PROVIDERS
                ? Math.max(1, this.picked.size()) : this.chosen.size();
        int total = OnboardingFlow.stepCount(planned);
        TextView label = Ui.text(this, "Step " + (this.step + 1) + " of " + total, 12.0f,
                Ui.accent(this, this.dark));
        label.setTypeface(Ui.mediumTypeface(this));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.setMargins(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 10));
        this.content.addView(label, labelParams);

        ProgressBar progress = Ui.progress(this, this.dark);
        progress.setProgress((this.step + 1) * 100 / total);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 5));
        progressParams.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 26));
        this.content.addView(progress, progressParams);
    }

    private void buildWelcome() {
        addIntro("Meet Codex Meter",
                "Your Codex, Claude Code, Grok Build, Copilot and other AI coding limits, reset "
                        + "timing, and credits in one quick One UI view. Next, pick the ones you "
                        + "use.",
                R.drawable.ic_oui_battery);

        Ui.addSpacer(this.content, 20);
        RoundedLinearLayout card = Ui.seslCard(this, this.dark);
        TextView title = Ui.text(this, "Built to feel at home on Galaxy", 18.0f,
                Ui.mainText(this.dark));
        title.setTypeface(Ui.mediumTypeface(this));
        card.addView(title);
        TextView body = Ui.text(this,
                "Reachable layouts, responsive cards, system theming, and Samsung lock-screen "
                        + "widgets all use the app’s native One UI components.",
                15.0f, Ui.secondaryText(this.dark));
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.setMargins(0, Ui.dp(this, 10), 0, 0);
        card.addView(body, bodyParams);
        this.content.addView(card);
        String suggested = AppPreferences.firstRunSuggestedDesign(this);
        if (suggested != null) {
            TextView design = Ui.text(this, "Codex Meter starts in the " + DesignIds.label(suggested)
                            + " design on this phone. You can pick another any time in Settings, "
                            + "Appearance, App design.",
                    14.0f, Ui.secondaryText(this.dark));
            LinearLayout.LayoutParams designParams = new LinearLayout.LayoutParams(-1, -2);
            designParams.setMargins(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), 0);
            this.content.addView(design, designParams);
        }
        addPrimaryAction("Continue", () -> showStep(OnboardingFlow.STEP_PROVIDERS));
        Button demo = Ui.button(this, "Explore demo", false, this.dark);
        demo.setOnClickListener(view -> exploreDemo());
        this.content.addView(demo, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
    }

    /** Skips setup and opens Codex, Claude Code and Grok Build with sample usage. */
    private void exploreDemo() {
        try {
            DemoMode.enter(this);
        } catch (Exception exception) {
            DiagnosticLog.error(this, "user", "demo_enter_failed", exception);
        }
        completeAndOpenMain();
    }

    private void buildProviders() {
        addIntro("Choose your providers",
                "Pick every service you want to track. Each one gets a tab on the dashboard, "
                        + "and you can add more later in Settings → Providers.",
                R.drawable.ic_oui_samsung_account);

        Button next = Ui.nativePrimaryButton(this, "Continue");
        ProviderPicker picker = new ProviderPicker(this, this.dark, null, this.picked,
                provider -> {
                    next.setEnabled(!this.picked.isEmpty());
                    next.setAlpha(this.picked.isEmpty() ? 0.45f : 1.0f);
                });
        this.content.addView(picker.view());

        next.setEnabled(!this.picked.isEmpty());
        next.setAlpha(this.picked.isEmpty() ? 0.45f : 1.0f);
        next.setOnClickListener(view -> saveProvidersAndContinue());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Ui.dp(this, 60));
        params.setMargins(0, Ui.dp(this, 22), 0, Ui.dp(this, 8));
        this.content.addView(next, params);
    }

    private void saveProvidersAndContinue() {
        List<UsageProvider> ordered = new ArrayList<>();
        for (UsageProvider provider : ProviderCatalog.recommendedOrder()) {
            if (this.picked.contains(provider)) ordered.add(provider);
        }
        if (ordered.isEmpty()) return;
        this.chosen.clear();
        this.chosen.addAll(ordered);
        AppPreferences.setOnboardingProviders(this, ordered);
        ProviderPreferences.setEnabledProviders(this, ordered);
        ProviderPreferences.setSelected(this, ProviderPreferences.getEnabled(this).get(0));
        DiagnosticLog.info(this, "user", "onboarding_providers_chosen",
                "count", ordered.size());
        this.authMessage = "";
        showStep(OnboardingFlow.FIRST_SIGN_IN_STEP);
    }

    private void buildSignIn(UsageProvider provider) {
        boolean signedIn = SecureTokenStore.isSignedIn(this, provider);
        addIntro("Connect " + provider.displayName,
                signedIn
                        ? "Your " + provider.accountName + " account is connected."
                        : "Sign in with the " + provider.accountName + " account you use in "
                                + provider.displayName + ". The browser handles your password; "
                                + "Codex Meter never sees it.",
                ProvidersActivity.iconRes(provider));

        if (signedIn) {
            Ui.addSpacer(this.content, 20);
            RoundedLinearLayout account = Ui.seslRowCard(this, this.dark);
            account.addView(Ui.actionRow(this, provider.accountName + " connected",
                    ProviderAccounts.summary(this, provider), R.drawable.ic_oui_contact_outline,
                    null));
            this.content.addView(account);
            addPrimaryAction("Continue", this::goNext);
            return;
        }

        this.content.addView(Ui.separator(this, "Private by design"));
        RoundedLinearLayout privacy = Ui.seslRowCard(this, this.dark);
        CardItemView encrypted = Ui.actionRow(this, "Encrypted on this device",
                "Session tokens are protected by Android Keystore",
                R.drawable.ic_oui_privacy, null);
        encrypted.setShowBottomDivider(true);
        privacy.addView(encrypted);
        privacy.addView(Ui.actionRow(this, "Straight to " + provider.vendorName,
                "No Codex Meter server or analytics SDK in between",
                R.drawable.ic_oui_contact_outline, null));
        this.content.addView(privacy);

        if (!this.authMessage.isEmpty()) {
            Ui.addSpacer(this.content, 16);
            RoundedLinearLayout status = Ui.seslCard(this, this.dark);
            status.addView(Ui.text(this, this.authMessage, 14.0f, Ui.secondaryText(this.dark)));
            this.content.addView(status);
        }

        addPrimaryAction(ProviderPreferences.isSignInPending(this, provider)
                ? "Continue sign-in with " + provider.accountName
                : provider.signInLabel(), () -> startSignIn(provider));
        Button later = Ui.button(this, "Skip for now", false, this.dark);
        later.setOnClickListener(view -> {
            cancelPendingSignIn();
            goNext();
        });
        LinearLayout.LayoutParams laterParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 54));
        laterParams.setMargins(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));
        this.content.addView(later, laterParams);
    }

    private void buildComplete() {
        boolean any = false;
        for (UsageProvider provider : this.chosen) {
            any |= SecureTokenStore.isSignedIn(this, provider);
        }
        addIntro(any ? "You’re all set" : "Setup complete",
                any ? "Codex Meter will load your latest usage as the app opens."
                        : "You can sign in any time from Settings → Providers.",
                any ? R.drawable.ic_oui_samsung_account : R.drawable.ic_oui_info_outline);

        this.content.addView(Ui.separator(this, "Accounts"));
        RoundedLinearLayout accounts = Ui.seslRowCard(this, this.dark);
        for (int i = 0; i < this.chosen.size(); i++) {
            UsageProvider provider = this.chosen.get(i);
            CardItemView row = Ui.actionRow(this, provider.displayName,
                    SecureTokenStore.isSignedIn(this, provider)
                            ? ProviderAccounts.summary(this, provider)
                            : "Not signed in · sign in later from Settings",
                    ProvidersActivity.iconRes(provider), null);
            row.setShowBottomDivider(i < this.chosen.size() - 1);
            accounts.addView(row);
        }
        this.content.addView(accounts);
        addPrimaryAction("Open Codex Meter", this::completeAndOpenMain);
    }

    private void addIntro(String titleText, String bodyText, int iconResource) {
        RoundedLinearLayout hero = Ui.seslCard(this, this.dark);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(Ui.accent(this, this.dark));
        icon.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        int accent = Ui.accent(this, this.dark);
        iconBackground.setColor(Color.argb(this.dark ? 45 : 24,
                Color.red(accent), Color.green(accent), Color.blue(accent)));
        icon.setBackground(iconBackground);
        hero.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 62)));

        TextView title = Ui.title(this, titleText, this.dark);
        title.setTextSize(34.0f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.setMargins(0, Ui.dp(this, 24), 0, 0);
        hero.addView(title, titleParams);

        TextView body = Ui.text(this, bodyText, 16.0f, Ui.secondaryText(this.dark));
        body.setLineSpacing(0.0f, 1.18f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        hero.addView(body, bodyParams);
        this.content.addView(hero);
    }

    private void addPrimaryAction(String label, Runnable action) {
        Button button = Ui.nativePrimaryButton(this, label);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Ui.dp(this, 60));
        params.setMargins(0, Ui.dp(this, 22), 0, Ui.dp(this, 8));
        this.content.addView(button, params);
    }

    private void showStep(int requestedStep) {
        this.step = OnboardingFlow.normalizeStep(requestedStep, this.chosen.size());
        AppPreferences.setOnboardingStep(this, this.step);
        render();
        if (this.expressive != null) {
            this.expressive.scrollToTop();
        }
    }

    private void goBack() {
        this.authMessage = "";
        showStep(OnboardingFlow.previousStep(this.step, this.chosen.size()));
    }

    private void goNext() {
        this.authMessage = "";
        showStep(OnboardingFlow.nextStep(this.step, this.chosen.size()));
    }

    /** The provider of the current sign-in step, or null on any other step. */
    private UsageProvider currentSignInProvider() {
        int index = OnboardingFlow.signInIndex(this.step, this.chosen.size());
        return index < 0 ? null : this.chosen.get(index);
    }

    private void startSignIn(UsageProvider provider) {
        if (SecureTokenStore.isSignedIn(this, provider)) {
            render();
            return;
        }
        if (ProviderCatalog.get(provider).usesSignInScreen()) {
            // Device codes, pasted tokens and keys have their own screen; it closes when done.
            startActivity(SignInActivity.intent(this, provider));
            return;
        }
        boolean resuming = ProviderPreferences.isSignInPending(this, provider);
        this.oauthRequested = true;
        this.authMessage = (resuming ? "Resuming" : "Preparing") + " secure "
                + provider.accountName + " sign-in…";
        render();
        try {
            startForegroundService(new Intent(this, OAuthService.class)
                    .setAction(OAuthService.ACTION_START)
                    .putExtra(OAuthService.EXTRA_PROVIDER, provider.id));
        } catch (RuntimeException exception) {
            this.oauthRequested = false;
            AppPreferences.setOAuthPending(this, false, "");
            this.authMessage = "Could not start sign-in: " + safeMessage(exception);
            render();
        }
    }

    private void openAuthUrl(String url) {
        if (!url.equals(this.lastLaunchedAuthUrl) || hasWindowFocus()) {
            this.lastLaunchedAuthUrl = url;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (RuntimeException exception) {
                this.authMessage = "No browser is available to complete sign-in.";
                render();
            }
        }
    }

    private void completeAndOpenMain() {
        cancelPendingSignIn();
        AppPreferences.completeOnboarding(this);
        // A new install has just seen what the app does; What's new is for upgrades.
        AppPreferences.markWhatsNewSeen(this);
        openMain();
    }

    private void cancelPendingSignIn() {
        if (!this.oauthRequested && !AppPreferences.isOAuthPending(this)) {
            return;
        }
        this.oauthRequested = false;
        try {
            startService(new Intent(this, OAuthService.class)
                    .setAction(OAuthService.ACTION_CANCEL_SILENT));
        } catch (RuntimeException ignored) {
            // The service may already have stopped after the browser returned.
        }
        AppPreferences.setOAuthPending(this, false, "");
    }

    private void openMain() {
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    // ------------------------------------------------------------------ Material 3 Expressive

    /** Total steps so far and the step label, as the One UI progress row counts them. */
    private int plannedSteps() {
        int planned = this.step <= OnboardingFlow.STEP_PROVIDERS
                ? Math.max(1, this.picked.size()) : this.chosen.size();
        return OnboardingFlow.stepCount(planned);
    }

    private void renderExpressive() {
        int total = plannedSteps();
        this.expressive.setProgress("Step " + (this.step + 1) + " of " + total,
                (this.step + 1) / (double) total);
        this.expressive.setBackVisible(this.step > OnboardingFlow.STEP_WELCOME);
        this.expressive.changed();
    }

    /** The current step for Material 3 Expressive: the same steps, state and actions as One UI's. */
    GlassModel.Page expressivePage() {
        UsageProvider target = currentSignInProvider();
        if (this.step == OnboardingFlow.STEP_WELCOME) return expressiveWelcome();
        if (this.step == OnboardingFlow.STEP_PROVIDERS) return expressiveProviders();
        if (target != null) return expressiveSignIn(target);
        return expressiveComplete();
    }

    private GlassModel.Page expressiveWelcome() {
        GlassModel.Page page = expressiveSkeleton("Meet Codex Meter",
                "Your Codex, Claude Code, Grok Build, Copilot and other AI coding limits, reset timing, "
                        + "and credits in one place. Next, pick the ones you use.");
        GlassModel.Section cards = GlassScreens.cards(GlassScreens.note(
                "Made with Material 3 Expressive",
                "Expressive shapes, wavy usage meters and your phone’s colors, drawn with Google’s "
                        + "own Material components."));
        page.sections.add(cards);
        String suggested = AppPreferences.firstRunSuggestedDesign(this);
        GlassModel.Section actions = GlassScreens.section(null);
        actions.rows.add(expressiveButton("continue", "Continue",
                () -> showStep(OnboardingFlow.STEP_PROVIDERS)));
        GlassModel.Row demo = expressiveButton("demo", "Explore demo", this::exploreDemo);
        demo.secondary = true;
        actions.rows.add(demo);
        if (suggested != null) {
            actions.footer = "Codex Meter starts in the " + DesignIds.label(suggested)
                    + " design on this phone. You can pick another any time in Settings, "
                    + "Appearance, App design.";
        }
        page.sections.add(actions);
        return page;
    }

    private GlassModel.Page expressiveProviders() {
        GlassModel.Page page = expressiveSkeleton("Choose your providers",
                "Pick every service you want to track. Each one gets a tab on the dashboard, and "
                        + "you can add more later in Settings, Providers.");
        if (!this.picked.isEmpty()) {
            page.actions.add(new GlassModel.Action("Continue", null, true,
                    this::saveProvidersAndContinue));
        }
        GlassModel.Section search = GlassScreens.section(null);
        GlassModel.Row field = GlassScreens.row(GlassModel.Row.Kind.FIELD, "search",
                "Search providers", null);
        field.hint = "Search providers";
        field.value = this.query;
        field.onText = text -> {
            this.query = text == null ? "" : text.trim();
            render();
        };
        search.rows.add(field);
        page.sections.add(search);

        String chosenHeader = this.picked.isEmpty() ? "Providers"
                : this.picked.size() == 1 ? "1 chosen" : this.picked.size() + " chosen";
        List<UsageProvider> providers = ProviderCatalog.pickerProviders(null, this.query);
        List<UsageProvider> tested = ProviderCatalog.tested(providers);
        List<UsageProvider> untested = ProviderCatalog.untested(providers);
        if (providers.isEmpty()) {
            GlassModel.Section none = GlassScreens.section(chosenHeader);
            none.rows.add(GlassScreens.text("none", "No providers match."));
            page.sections.add(none);
        }
        if (!tested.isEmpty()) {
            page.sections.add(expressiveProviderList(chosenHeader, tested));
        }
        if (!untested.isEmpty()) {
            GlassModel.Section list = expressiveProviderList(ProviderCatalog.UNTESTED_HEADER,
                    untested);
            list.footer = ProviderCatalog.UNTESTED_FOOTER;
            page.sections.add(list);
        }

        GlassModel.Section actions = GlassScreens.section(null);
        GlassModel.Row next = expressiveButton("continue", "Continue", this::saveProvidersAndContinue);
        next.enabled = !this.picked.isEmpty();
        actions.rows.add(next);
        if (this.picked.isEmpty()) {
            actions.footer = "Choose at least one provider to continue.";
        }
        page.sections.add(actions);
        return page;
    }

    private GlassModel.Section expressiveProviderList(String header, List<UsageProvider> providers) {
        GlassModel.Section list = GlassScreens.section(header);
        for (UsageProvider provider : providers) {
            ProviderCatalog.Entry entry = ProviderCatalog.get(provider);
            GlassModel.Row row = GlassScreens.row(GlassModel.Row.Kind.SWITCH, provider.id,
                    provider.displayName, entry.inferred
                            ? "Experimental · " + entry.pickerSummary() : entry.pickerSummary());
            row.icon = "provider_" + provider.id;
            row.plainIcon = true;
            row.tag = entry.inferred ? "Experimental" : null;
            row.checked = this.picked.contains(provider);
            row.onToggle = on -> {
                if (on && !this.picked.contains(provider)) this.picked.add(provider);
                if (!on) this.picked.remove(provider);
                render();
            };
            list.rows.add(row);
        }
        return list;
    }

    private GlassModel.Page expressiveSignIn(UsageProvider provider) {
        boolean signedIn = SecureTokenStore.isSignedIn(this, provider);
        GlassModel.Page page = expressiveSkeleton("Connect " + provider.displayName,
                signedIn
                        ? "Your " + provider.accountName + " account is connected."
                        : "Sign in with the " + provider.accountName + " account you use in "
                                + provider.displayName + ". The browser handles your password; "
                                + "Codex Meter never sees it.");
        if (signedIn) {
            GlassModel.Section account = GlassScreens.section("Account");
            account.rows.add(GlassScreens.row(GlassModel.Row.Kind.INFO, "account",
                    provider.accountName + " connected", ProviderAccounts.summary(this, provider)));
            page.sections.add(account);
            GlassModel.Section actions = GlassScreens.section(null);
            actions.rows.add(expressiveButton("continue", "Continue", this::goNext));
            page.sections.add(actions);
            return page;
        }

        GlassModel.Section privacy = GlassScreens.section("Private by design");
        privacy.rows.add(GlassScreens.row(GlassModel.Row.Kind.INFO, "encrypted",
                "Encrypted on this device", "Session tokens are protected by Android Keystore"));
        privacy.rows.add(GlassScreens.row(GlassModel.Row.Kind.INFO, "direct",
                "Straight to " + provider.vendorName,
                "No Codex Meter server or analytics SDK in between"));
        page.sections.add(privacy);

        if (!this.authMessage.isEmpty()) {
            page.sections.add(GlassScreens.cards(GlassScreens.note("Sign-in", this.authMessage)));
        }
        GlassModel.Section actions = GlassScreens.section(null);
        actions.rows.add(expressiveButton("signin", ProviderPreferences.isSignInPending(this, provider)
                ? "Continue sign-in with " + provider.accountName
                : provider.signInLabel(), () -> startSignIn(provider)));
        GlassModel.Row later = GlassScreens.row(GlassModel.Row.Kind.ACTION, "skip",
                "Skip for now", "Sign in any time from Settings, Providers");
        later.onPress = () -> {
            cancelPendingSignIn();
            goNext();
        };
        actions.rows.add(later);
        page.sections.add(actions);
        return page;
    }

    private GlassModel.Page expressiveComplete() {
        boolean any = false;
        for (UsageProvider provider : this.chosen) {
            any |= SecureTokenStore.isSignedIn(this, provider);
        }
        GlassModel.Page page = expressiveSkeleton(any ? "You’re all set" : "Setup complete",
                any ? "Codex Meter will load your latest usage as the app opens."
                        : "You can sign in any time from Settings, Providers.");
        GlassModel.Section accounts = GlassScreens.section("Accounts");
        for (UsageProvider provider : this.chosen) {
            GlassModel.Row row = GlassScreens.row(GlassModel.Row.Kind.INFO, provider.id,
                    provider.displayName, SecureTokenStore.isSignedIn(this, provider)
                            ? ProviderAccounts.summary(this, provider)
                            : "Not signed in · sign in later from Settings");
            row.icon = "provider_" + provider.id;
            row.plainIcon = true;
            accounts.rows.add(row);
        }
        page.sections.add(accounts);
        GlassModel.Section actions = GlassScreens.section(null);
        actions.rows.add(expressiveButton("open", "Open Codex Meter", this::completeAndOpenMain));
        page.sections.add(actions);
        return page;
    }

    private static GlassModel.Page expressiveSkeleton(String title, String intro) {
        GlassModel.Page page = new GlassModel.Page(GlassScreens.PREFIX + "onboarding", title);
        page.intro = intro;
        return page;
    }

    private static GlassModel.Row expressiveButton(String key, String label, Runnable onPress) {
        GlassModel.Row row = GlassScreens.row(GlassModel.Row.Kind.BUTTON, key, label, null);
        row.onPress = onPress;
        return row;
    }

    private static String safeMessage(RuntimeException exception) {
        String message = exception.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return exception.getClass().getSimpleName();
        }
        return message.length() > 180 ? message.substring(0, 180) : message;
    }
}
