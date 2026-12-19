using CodexMeter.Core.Formatting;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Views;
using CodexMeter.Linux.Widgets;

namespace CodexMeter.Linux.Tests;

[Collection(UiCollection.Name)]
public sealed class PageTests(UiHost host)
{
    private static async Task<MainWindow> OpenAsync(UiHost host, AppState state, string tag)
    {
        var window = new MainWindow(host.Application, state);
        window.Navigate(tag);
        window.Window.Present();
        await UiHost.Settle(100);
        Assert.Equal(tag, window.CurrentTag);
        return window;
    }

    private static List<string> Items(Gtk.Widget combo)
    {
        var model = ((Adw.ComboRow)combo).GetModel()!;
        return Enumerable.Range(0, (int)model.GetNItems()).Select(i => ((Gtk.StringObject)model.GetObject((uint)i)!).GetString()).ToList();
    }

    private static List<string> NavTags(MainWindow window) =>
        Tree.All(window.Window).Select(w => w.GetName()).Where(n => n.StartsWith("Nav_", StringComparison.Ordinal)).Select(n => n[4..]).ToList();

    [Fact]
    public Task TheSidebarFollowsTheUsersOrderWithPriorityFirst() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["cursor", "codex", "claude_code"]);
        state.Settings.Update(s => s with { ProviderOrder = ["cursor", "codex", "claude_code"], ShowPriority = true });
        var window = await OpenAsync(host, state, "codex");
        try
        {
            Assert.Equal(["priority", "cursor", "codex", "claude_code", "add", "accounts", "settings"], NavTags(window));
            state.Move(UsageProvider.ClaudeCode, -2);
            await UiHost.Settle();
            Assert.Equal(["priority", "claude_code", "cursor", "codex"], NavTags(window).Take(4));
            state.Settings.Update(s => s with { ShowPriority = false });
            await UiHost.Settle();
            Assert.DoesNotContain("priority", NavTags(window));
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task SigningOutFromProvidersTakesTheServiceOffEverySurface() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex", "claude_code", "cursor"]);
        var window = await OpenAsync(host, state, "accounts");
        try
        {
            var page = Assert.IsType<AccountsPage>(window.CurrentPage);
            Tree.Require(page.Page, "Account_cursor");
            Assert.Contains("cursor", NavTags(window));

            var dialog = page.ConfirmSignOut(UsageProvider.GrokBuild);
            await UiHost.Settle();
            var signOut = Tree.All(dialog).OfType<Gtk.Button>().Single(b => b.GetLabel() == "_Sign Out");
            signOut.Activate();
            await UiHost.Until(() => !state[UsageProvider.GrokBuild].SignedIn && Tree.Named(page.Page, "Account_cursor") is null);

            Assert.False(state[UsageProvider.GrokBuild].SignedIn);
            Assert.Null(Tree.Named(page.Page, "SignOut_cursor"));
            Assert.DoesNotContain("cursor", NavTags(window));
            Assert.DoesNotContain(UsageProvider.GrokBuild, state.EnabledProviders);
            Tree.Require(page.Page, "Account_codex");
            Tree.Require(page.Page, "SignOut_claude_code");
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task TheLastShownServiceCannotBeSwitchedOff() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex"]);
        var window = await OpenAsync(host, state, "accounts");
        try
        {
            var page = window.CurrentPage!;
            var codex = (Gtk.Switch)Tree.Require(page.Page, "ProviderToggle_codex");
            Assert.True(codex.GetActive());
            Assert.False(codex.GetSensitive());
            var cursor = (Gtk.Switch)Tree.Require(page.Page, "ProviderToggle_cursor");
            Assert.False(cursor.GetActive());
            Assert.True(cursor.GetSensitive());
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task SettingsListsOnlySignedInServices() => host.RunAsync(async () =>
    {
        var signedOut = UsageProvider.All.Select(p => p.Id).Where(id => id is not ("codex" or "claude_code"));
        var state = await States.DemoAsync(signedOut, enabled: ["codex", "claude_code", "cursor"]);
        var window = await OpenAsync(host, state, "settings");
        try
        {
            var page = window.CurrentPage!;
            Assert.Equal(["Automatic", "ChatGPT", "Claude"], Items(Tree.Require(page.Page, "LiveProviderBox")));
            Tree.Require(page.Page, "ResetsRow_codex");
            Tree.Require(page.Page, "ResetsRow_claude_code");
            var apps = Tree.All(Tree.Require(page.Page, "LiveAppsGroup")).Select(w => w.GetName()).Where(n => n.StartsWith("LiveApp_", StringComparison.Ordinal)).ToList();
            Assert.NotEmpty(apps);
            var shown = AppMappings.Shown(AppMappings.Resolve(state.Settings.Current), state.SignedIn).ToList();
            Assert.All(shown, rule => Assert.Contains(rule.Provider, state.SignedIn));
            Assert.Equal(shown.Select(r => "LiveApp_" + r.Key), apps);
            Assert.DoesNotContain(AppMappings.Resolve(state.Settings.Current), r => r.Provider == UsageProvider.GrokBuild && apps.Contains("LiveApp_" + r.Key));

            var settings = Assert.IsType<SettingsPage>(page);
            var dialog = settings.EditLiveApp(null);
            await UiHost.Settle();
            Assert.Equal(["ChatGPT", "Claude"], Items(Tree.Require(dialog, "LiveAppServiceBox")));
            dialog.ForceClose();
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task AboutCreditsEveryContributor() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex"]);
        var window = await OpenAsync(host, state, "settings");
        try
        {
            var page = window.CurrentPage!;
            foreach (var credit in Credits.All)
            {
                var row = Assert.IsAssignableFrom<Adw.ActionRow>(Tree.Require(page.Page, "Credit_" + credit.Id));
                Assert.Equal(credit.Name, row.GetTitle());
                Assert.Equal(credit.Role, row.GetSubtitle());
            }
            Tree.Require(page.Page, "Credit_filip");
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task ResetSettingsHideWithoutAServiceThatHasResets() => host.RunAsync(async () =>
    {
        var signedOut = UsageProvider.All.Select(p => p.Id).Where(id => id != "cursor");
        var state = await States.DemoAsync(signedOut, enabled: ["cursor"]);
        var window = await OpenAsync(host, state, "settings");
        try
        {
            var page = window.CurrentPage!;
            Assert.Null(Tree.Named(page.Page, "ResetsRow_codex"));
            Assert.Null(Tree.Named(page.Page, "ResetsRow_claude_code"));
            Assert.Null(Tree.Named(page.Page, "AutoUseExpiringSwitch"));
            Assert.Equal(["Automatic", "Grok Build"], Items(Tree.Require(page.Page, "LiveProviderBox")));
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task AUsedUpLimitShowsOnPriority() => host.RunAsync(async () =>
    {
        var http = new FakeHttp()
            .On("GET", CodexService.UsageUrl, 200, CodexReplies.Usage(100, 60, limitReached: true))
            .On("GET", CodexService.CreditsUrl, 200, "{}");
        var state = await CodexReplies.LiveStateAsync(http);
        state.Settings.Update(s => s with { ShowPriority = true, ShowServiceStatus = false, ShowSlowdowns = false });
        await state.RefreshAsync(UsageProvider.Codex, force: true);
        var window = await OpenAsync(host, state, "priority");
        try
        {
            var page = window.CurrentPage!;
            var usedUp = Tree.Text(Tree.Require(page.Page, "PriorityUsedUp"));
            Assert.Contains("ChatGPT", usedUp);
            Assert.Contains("5-hour", usedUp);
            Assert.Null(Tree.Named(page.Page, "PriorityService"));
            Assert.Equal(state.Priority(DateTimeOffset.UtcNow).Headline,
                Tree.Texts(Tree.Require(page.Page, "PriorityHeadline")).First(t => t != "Priority"));
        }
        finally { window.Window.Destroy(); }
    });

    /// <summary>Opens a card's menu and presses one of its entries.</summary>
    private static async Task PressAsync(Gtk.Widget root, string menu, string entry)
    {
        Assert.IsType<Gtk.MenuButton>(Tree.Require(root, menu)).Popup();
        var button = Assert.IsType<Gtk.Button>(Tree.Require(root, entry));
        await UiHost.Until(button.GetRealized);
        button.Activate();
    }

    [Fact]
    public Task MetersArePinnedFromTheAddMenuAndLeadPriority() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex", "claude_code"]);
        state.Settings.Update(s => s with { ShowPriority = true, ShowServiceStatus = false, ShowSlowdowns = false, PriorityPinnedCarousel = false });
        var window = await OpenAsync(host, state, "priority");
        try
        {
            var page = window.CurrentPage!;
            Assert.Null(Tree.Named(page.Page, "PriorityMeters"));
            Tree.Require(page.Page, "PriorityAddMeter");
            var offered = Tree.All(page.Page).OfType<Gtk.CheckButton>().Where(c => c.GetName().StartsWith("MeterChoice_", StringComparison.Ordinal)).ToList();
            Assert.NotEmpty(offered);
            Assert.All(offered, c => Assert.False(c.GetActive()));
            Assert.All(offered, c => Assert.True(c.GetName().StartsWith("MeterChoice_codex:", StringComparison.Ordinal)
                || c.GetName().StartsWith("MeterChoice_claude_code:", StringComparison.Ordinal), c.GetName()));

            Assert.IsType<Gtk.CheckButton>(Tree.Require(page.Page, "MeterChoice_claude_code:weekly")).SetActive(true);
            Assert.IsType<Gtk.CheckButton>(Tree.Require(page.Page, "MeterChoice_codex:weekly")).SetActive(true);
            await UiHost.Settle();
            Assert.Equal(["claude_code:weekly", "codex:weekly"], state.Settings.Current.PriorityMeters);
            // as cards: each pinned meter is its provider page's own card, all under one Pinned header
            Assert.Equal("Pinned", Assert.IsType<Adw.PreferencesGroup>(Tree.Require(page.Page, "PriorityMeters")).GetTitle());
            Assert.Null(Tree.Named(page.Page, "PriorityMeters2"));
            var card = Tree.Require(page.Page, "PriorityMeter_claude_code:weekly_Meter_weekly");
            Assert.Contains("Weekly", Tree.Texts(card));
            Assert.DoesNotContain("Claude · Weekly", Tree.Texts(card));
            var entry = state[UsageProvider.ClaudeCode];
            var settings = state.Settings.Current;
            var expected = Cards.Meter(MeterCards.For(entry.Usage!, "weekly")[0], entry.Usage!.FetchedAt,
                new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, settings.ShowPace, settings.PaceSensitivity),
                MeterCards.History(entry.History, "weekly"));
            Assert.Equal(Tree.Texts(expected), Tree.Texts(card));
            Assert.IsType<Gtk.MenuButton>(Tree.Require(page.Page, "MeterOptions_claude_code:weekly"));

            await PressAsync(page.Page, "MeterOptions_claude_code:weekly", "MeterDown_claude_code:weekly");
            await UiHost.Until(() => state.Settings.Current.PriorityMeters.FirstOrDefault() == "codex:weekly");
            await PressAsync(page.Page, "MeterOptions_codex:weekly", "MeterRemove_codex:weekly");
            await UiHost.Until(() => state.Settings.Current.PriorityMeters.Count == 1);
            Assert.Equal(["claude_code:weekly"], state.Settings.Current.PriorityMeters);
            await UiHost.Until(() => Tree.Named(page.Page, "PriorityMeter_codex:weekly_Meter_weekly") is null);

            // the shelf: two or more pinned meters sit side by side as narrow tiles
            Assert.IsType<Gtk.CheckButton>(Tree.Require(page.Page, "MeterChoice_codex:five_hour")).SetActive(true);
            Assert.IsType<Gtk.CheckButton>(Tree.Require(page.Page, "PriorityPinnedCarousel")).SetActive(true);
            await UiHost.Until(() => Tree.Named(page.Page, "PriorityShelf") is not null);
            Assert.True(state.Settings.Current.PriorityPinnedCarousel);
            Assert.NotNull(Tree.Named(page.Page, "PriorityTile_claude_code:weekly"));
            Assert.NotNull(Tree.Named(page.Page, "PriorityTile_codex:five_hour"));
        }
        finally { window.Window.Destroy(); }
    });
}
