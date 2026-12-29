using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Views;

namespace CodexMeter.Linux.Tests;

[Collection(UiCollection.Name)]
public sealed class FamilyAndPoolTests(UiHost host)
{
    private static readonly UsageProvider Claude = UsageProvider.ClaudeCode, Build = UsageProvider.GrokBuild, Grok = UsageProvider.Grok,
        Go = UsageProvider.OpencodeGo;

    private static async Task<MainWindow> OpenAsync(UiHost host, AppState state, string tag)
    {
        var window = new MainWindow(host.Application, state);
        window.ShowInitialPage(tag);
        window.Window.Present();
        await UiHost.Settle(100);
        return window;
    }

    private static Task AddAccountAsync(AppState state, UsageProvider provider) =>
        state.SignInAsync(provider, new SignInPrompt(_ => Task.CompletedTask), CancellationToken.None);

    private static IEnumerable<string> Except(params string[] signedIn) => UsageProvider.All.Select(p => p.Id).Where(id => !signedIn.Contains(id));

    [Fact]
    public Task ListsSavedWithBothIdsShowEachFamilyOnce() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(Except("codex", "cursor", "grok", "opencode_free"),
            enabled: ["codex", "grok", "cursor", "opencode_free"]);
        state.Settings.Update(s => s with { ProviderOrder = ["grok", "codex", "cursor", "opencode_free", "opencode_go"] });
        var window = await OpenAsync(host, state, "opencode_free");
        try
        {
            Assert.Equal([Grok, UsageProvider.Codex, Go], state.EnabledProviders);
            Assert.Equal(state.EnabledProviders, state.EnabledProviders.Select(state.Shown));
            Assert.Equal(["Grok", "ChatGPT", "OpenCode"], state.EnabledProviders.Select(p => p.DisplayName));
            Assert.NotNull(Tree.Named(window.Window, "Nav_grok"));
            Assert.Null(Tree.Named(window.Window, "Nav_cursor"));
            Assert.NotNull(Tree.Named(window.Window, "Nav_opencode_go"));
            Assert.Null(Tree.Named(window.Window, "Nav_opencode_free"));
            Assert.Equal("opencode_go", window.CurrentTag);
            Assert.Equal(["codex", "grok", "cursor", "opencode_free"], state.Settings.Current.EnabledProviders);
            Assert.Equal(1, TrayIcon.SummaryLines(state).Count(l => l.StartsWith("Grok", StringComparison.Ordinal)));

            window.Navigate("cursor");
            Assert.Equal("grok", window.CurrentTag);
            window.Navigate("accounts");
            var page = Assert.IsType<AccountsPage>(window.CurrentPage);
            await UiHost.Until(() => Tree.Named(page.Page, "Account_grok") is not null);
            Assert.Null(Tree.Named(page.Page, "Account_cursor"));
            Assert.NotNull(Tree.Named(page.Page, "ProviderRow_opencode_go"));
            Assert.Null(Tree.Named(page.Page, "ProviderRow_opencode_free"));

            state.SetEnabled(Grok, false);
            Assert.Equal(["codex", "opencode_free"], state.Settings.Current.EnabledProviders);
            state.SetEnabled(Build, true);
            Assert.Equal([UsageProvider.Codex, Grok, Go], state.EnabledProviders);
            state.Move(Go, -1);
            Assert.Equal([Grok, Go, UsageProvider.Codex], state.EnabledProviders);
            Assert.Equal(UsageProvider.All.Count, state.Settings.Current.ProviderOrder.Count);
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task OpenCodeShowsItsSignInPromptAboveTheDailyFreeLimit() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(Except("codex", "opencode_free"), enabled: ["codex", "opencode_free"]);
        var window = await OpenAsync(host, state, "opencode_free");
        try
        {
            var page = Assert.IsType<DashboardPage>(window.CurrentPage);
            Assert.Equal(Go, page.Provider);
            Assert.Equal("See your OpenCode Go 5-hour, weekly and monthly limits. Sign in with your OpenCode account. "
                + "Your tokens stay encrypted on this device.", Tree.Text(Tree.Require(page.Page, "SignedOutIntro")));
            var card = Tree.Text(Tree.Require(page.Page, "OpenCodeFreeCard"));
            Assert.Contains("Daily free limit", card);
            Assert.Contains("For free models, counted per network. OpenCode doesn't share how much is left.", card);
            Assert.Contains(Tree.Texts(Tree.Require(page.Page, "OpenCodeFreeCard")), t => t.StartsWith("Resets t", StringComparison.Ordinal) && t.Contains(" at "));

            await AddAccountAsync(state, Go);
            await UiHost.Until(() => Tree.Named(page.Page, "Meter_weekly") is not null);
            Assert.Equal(DashboardSections.FreeLimit, state.VisibleSections(Go)[^1]);
            Assert.NotNull(Tree.Named(page.Page, "OpenCodeFreeCard"));

            state.Settings.Update(s => s.WithSections(Go.Id, s.SectionOrderFor(Go.Id), [DashboardSections.FreeLimit]));
            await UiHost.Until(() => Tree.Named(page.Page, "OpenCodeFreeCard") is null);
            Assert.Null(Tree.Named(page.Page, "OpenCodeFreeCard"));
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task GrokListsBothBackendsAndPickingTheOtherSwitchesTheShownMember() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(Except("codex", "cursor", "grok"), enabled: ["codex", "cursor"]);
        var window = await OpenAsync(host, state, "cursor");
        try
        {
            var page = Assert.IsType<DashboardPage>(window.CurrentPage);
            await UiHost.Until(() => page.Switcher.Accounts.Count == 2);
            Assert.Equal(["Grok Build", "Grok"], page.Switcher.Accounts.Select(a => a.Kind));
            Assert.Equal([true, false], page.Switcher.Accounts.Select(a => a.Active));
            Assert.Equal("Grok Build · Pro", page.Switcher.Accounts[0].Subtitle);
            Assert.Equal(Build, state.Shown(Grok));

            await state.ShowAccountAsync(page.Switcher.Accounts[1]);
            await UiHost.Until(() => window.CurrentTag == "grok");

            Assert.Equal("grok", window.CurrentTag);
            Assert.Equal(Grok, state.Shown(Build));
            Assert.Equal("grok", state.Settings.Current.FamilyShown["grok"]);
            Assert.Equal("grok", state.Settings.Current.SelectedProvider);
            Assert.Equal([Build, Grok], [state[Build].Provider, state[Grok].Provider]);
            Assert.True(state[Build].SignedIn && state[Grok].SignedIn);
            Assert.Equal([false, true], (await state.AccountsAsync(Grok)).Select(a => a.Active));
            Assert.NotNull(Tree.Named(window.Window, "Nav_grok"));
            Assert.Null(Tree.Named(window.Window, "Nav_cursor"));

            window.Navigate("accounts");
            var accounts = Assert.IsType<AccountsPage>(window.CurrentPage);
            await UiHost.Until(() => Tree.Named(accounts.Page, "GrokLogoRow") is not null);
            var logo = Assert.IsType<Adw.ComboRow>(Tree.Require(accounts.Page, "GrokLogoRow"), exactMatch: false);
            Assert.Equal(0u, logo.GetSelected());
            Assert.Equal("cursor", state.LogoId(Grok));
            logo.SetSelected(1);
            await UiHost.Until(() => state.Settings.Current.GrokLogo == ProviderFamily.LogoGrok);
            Assert.Equal("grok", state.LogoId(Build));
            Assert.Equal("grok", CodexMeter.App.Assets.ProviderIcons.GrokLogo);
        }
        finally
        {
            window.Window.Destroy();
            CodexMeter.App.Assets.ProviderIcons.GrokLogo = ProviderFamily.LogoGrokBuild;
        }
    });

    [Fact]
    public Task AddingAGrokAccountAsksWhichSignIn() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(Except("codex"), enabled: ["codex"]);
        var window = await OpenAsync(host, state, "codex");
        try
        {
            Adw.AlertDialog? dialog = null;
            var run = SignInDialog.RunAsync(state, Build, window.Window, kindOpened: d => dialog = d);
            await UiHost.Until(() => dialog is not null);
            Assert.Equal("Sign in to Grok", dialog!.GetHeading());
            var kinds = Tree.All(dialog).OfType<Adw.ActionRow>().ToList();
            Assert.Equal(["Grok Build", "Grok"], kinds.Select(r => r.GetTitle()));
            Assert.Equal(["Formerly Cursor", "xAI sign-in"], kinds.Select(r => r.GetSubtitle()));
            // The callback runs immediately after Present, before GTK has necessarily
            // mapped the button. Activate can be ignored until it has a frame clock.
            var cancel = Tree.All(dialog).OfType<Gtk.Button>().Single(b => b.GetLabel() == "_Cancel");
            bool Ready() => cancel.GetMapped() && cancel.GetWidth() > 0 && cancel.GetHeight() > 0 && cancel.GetSensitive();
            await UiHost.Until(Ready);
            Assert.True(Ready(), "Cancel was not mapped and allocated.");
            var clicked = false;
            cancel.OnClicked += (_, _) => clicked = true;
            Assert.True(cancel.Activate(), "GTK rejected activation of Cancel.");
            await UiHost.Until(() => run.IsCompleted);
            Assert.True(clicked, "Cancel did not emit clicked.");
            Assert.True(run.IsCompleted, "Cancel did not finish the sign-in choice.");
            Assert.Null(await run);
            Assert.False(state[Build].SignedIn || state[Grok].SignedIn);
            Assert.Equal(1, UsageProvider.PickerProviders(state.SignedIn, "grok").Count(p => p.DisplayName == "Grok"));
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task AllPoolsEveryAccountAndARowSwitchesToThatAccount() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex", "claude_code"]);
        var window = await OpenAsync(host, state, "claude_code");
        try
        {
            var page = Assert.IsType<DashboardPage>(window.CurrentPage);
            Assert.False(state.OffersAll(Claude));
            await AddAccountAsync(state, Claude);
            await UiHost.Until(() => page.Switcher.Accounts.Count == 2 && state.Roster(Claude).All(a => a.Snapshot is not null));
            Assert.True(state.OffersAll(Claude));
            var slot = AccountSlots.SlotId(Claude.Id, state.Roster(Claude).Single(a => a.Parked).Key);
            Assert.NotNull((await state.Hub.Context.Cache.LoadAsync(slot))!.ParkedAttemptAt);
            Assert.All(state.Roster(Claude), a => Assert.NotNull(a.Snapshot));
            var active = state[Claude].Usage!;

            state.SetAll(Claude, true);
            await UiHost.Until(() => Tree.Named(page.Page, "PooledMeter_0") is not null);

            Assert.StartsWith("All accounts", Tree.Text(Tree.Require(page.Page, "DashboardSubtitle")));
            Assert.Null(Tree.Named(page.Page, "PlanBadge"));
            Assert.Null(Tree.Named(page.Page, "ResetCreditsCard"));
            Assert.Null(Tree.Named(page.Page, "ValueEstimateCard"));
            var pool = state.Pool(Claude, DateTimeOffset.UtcNow);
            var five = pool.MeterFor(DashboardSections.FiveHour)!;
            Assert.Equal((int)Math.Round(state.Roster(Claude).Average(a => a.Snapshot!.FiveHour!.RemainingPercent), MidpointRounding.AwayFromZero),
                five.RemainingPercent);
            Assert.Equal(five.RemainingPercent.ToString(), Tree.Texts(Tree.Require(page.Page, "PooledMeter_0"))[0]);
            var rows = Tree.All(Tree.Require(page.Page, "PooledRows_five_hour")).OfType<Adw.ActionRow>().ToList();
            Assert.Equal(["alex@example.com", "alex@work.example"], rows.Select(r => r.GetTitle()));
            Assert.All(rows, r => Assert.Matches(@"^\d+% left · Resets in ", r.GetSubtitle()));
            Assert.Same(active, state[Claude].Usage);

            rows[0].Activate();
            await UiHost.Until(() => !state.IsAll(Claude) && state[Claude].Account?.Email == "alex@example.com" && Tree.Named(page.Page, "PooledMeter_0") is null);
            Assert.False(state.IsAll(Claude));
            Assert.Equal("alex@example.com", state[Claude].Account!.Email);
            Assert.Null(Tree.Named(page.Page, "PooledMeter_0"));
            Assert.NotNull(Tree.Named(page.Page, "Meter_fiveHour"));
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task TheTrayAccountChoiceFollowsTheAppUnlessOneIsPicked() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["claude_code"]);
        await AddAccountAsync(state, Claude);
        await UiHost.Until(() => state.Roster(Claude).Count == 2 && state.Roster(Claude).All(a => a.Snapshot is not null));
        state.Settings.Update(s => s with { LiveProvider = "claude_code", LiveWindow = Core.Formatting.LiveWindowChoice.FiveHour });
        var roster = state.Roster(Claude);
        var parked = roster.Single(a => a.Parked);
        var pooled = state.Pool(Claude, DateTimeOffset.UtcNow).Snapshot()!.FiveHour!.RemainingPercent;
        var own = state[Claude].Usage!.FiveHour!.RemainingPercent;
        Assert.NotEqual(parked.Snapshot!.FiveHour!.RemainingPercent, own);

        Assert.Equal(own, TrayIcon.Current(state)!.RemainingPercent);
        state.SetAll(Claude, true);
        Assert.Equal(pooled, TrayIcon.Current(state)!.RemainingPercent);
        state.SetAll(Claude, false);

        state.Settings.Update(s => s.WithLiveAccount(Claude, PooledUsage.AllChoice));
        Assert.Equal(pooled, TrayIcon.Current(state)!.RemainingPercent);
        state.Settings.Update(s => s.WithLiveAccount(Claude, parked.MemberId));
        Assert.Equal(parked.Snapshot.FiveHour.RemainingPercent, TrayIcon.Current(state)!.RemainingPercent);
        Assert.Equal(own, state[Claude].Usage!.FiveHour!.RemainingPercent);

        var window = await OpenAsync(host, state, "settings");
        try
        {
            var box = Assert.IsType<Adw.ComboRow>(Tree.Require(window.CurrentPage!.Page, "LiveAccountBox"), exactMatch: false);
            Assert.True(box.GetVisible());
            var model = (Gtk.StringList)box.GetModel()!;
            Assert.Equal(["Same as app", "All", "alex@example.com", "alex@work.example"],
                Enumerable.Range(0, (int)model.GetNItems()).Select(i => model.GetString((uint)i)));
            Assert.Equal(2u + (uint)roster.ToList().IndexOf(parked), box.GetSelected());
            box.SetSelected(0);
            Assert.Empty(state.Settings.Current.LiveAccounts);
        }
        finally { window.Window.Destroy(); }

        state.Settings.Update(s => s.WithLiveAccount(Claude, parked.MemberId));
        await state.SignOutAsync(Claude, parked.Key);
        Assert.Single(state.Roster(Claude));
        Assert.Equal(own, TrayIcon.Current(state)!.RemainingPercent);
    });
}
