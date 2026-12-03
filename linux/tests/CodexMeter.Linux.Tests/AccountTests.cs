using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Views;

namespace CodexMeter.Linux.Tests;

/// <summary>Several accounts per provider in the GTK app: the dashboard's account menu and Providers' account rows.</summary>
[Collection(UiCollection.Name)]
public sealed class AccountTests(UiHost host)
{
    private static readonly UsageProvider Claude = UsageProvider.ClaudeCode;

    private static async Task<MainWindow> OpenAsync(UiHost host, AppState state, string tag)
    {
        var window = new MainWindow(host.Application, state);
        window.Navigate(tag);
        window.Window.Present();
        await UiHost.Settle(100);
        return window;
    }

    private static async Task AddWorkAccountAsync(AppState state) =>
        await state.SignInAsync(Claude, new SignInPrompt(_ => Task.CompletedTask), CancellationToken.None);

    [Fact]
    public Task TheAccountMenuListsEveryAccountAndSwitches() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex", "claude_code"]);
        var window = await OpenAsync(host, state, "claude_code");
        try
        {
            var page = Assert.IsType<DashboardPage>(window.CurrentPage);
            await UiHost.Until(() => page.Switcher.Accounts.Count == 1);
            Assert.True(page.Switcher.Button.GetVisible());
            var personal = state[Claude].Usage!.FiveHour!.UsedPercent;

            await AddWorkAccountAsync(state);
            await UiHost.Until(() => page.Switcher.Accounts.Count == 2);
            Assert.Equal("alex@work.example", state[Claude].Account!.Email);
            Assert.NotEqual(personal, state[Claude].Usage!.FiveHour!.UsedPercent);
            Assert.Equal([false, true], page.Switcher.Accounts.Select(a => a.Active));

            await state.SwitchAccountAsync(Claude, page.Switcher.Accounts[0].Key);
            await UiHost.Until(() => page.Switcher.Accounts.FirstOrDefault()?.Active == true);
            Assert.Equal("alex@example.com", state[Claude].Account!.Email);
            Assert.Equal(personal, state[Claude].Usage!.FiveHour!.UsedPercent);
            // The personal account's history came back with it.
            Assert.False(state[Claude].History.IsEmpty);
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task SigningOutOneAccountKeepsTheProviderConnected() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["codex", "claude_code"]);
        await AddWorkAccountAsync(state);
        var window = await OpenAsync(host, state, "accounts");
        try
        {
            var page = Assert.IsType<AccountsPage>(window.CurrentPage);
            await UiHost.Until(() => Tree.Named(page.Page, "AccountRow_claude_code_1") is not null);
            Tree.Require(page.Page, "AddAccount_claude_code");

            // Sign out the shown (work) account: the personal one takes its place.
            var dialog = page.ConfirmSignOut(Claude, (await state.AccountsAsync(Claude)).Single(a => a.Active));
            await UiHost.Settle();
            Tree.All(dialog).OfType<Gtk.Button>().Single(b => b.GetLabel() == "_Sign Out").Activate();
            await UiHost.Until(() => Tree.Named(page.Page, "AccountRow_claude_code_1") is null);

            Assert.True(state[Claude].SignedIn);
            Assert.Equal("alex@example.com", state[Claude].Account!.Email);
            Assert.Contains(Claude, state.EnabledProviders);
            Assert.Single(await state.AccountsAsync(Claude));

            // The last account signs the provider out.
            await state.SignOutAsync(Claude, (await state.AccountsAsync(Claude))[0].Key);
            Assert.False(state[Claude].SignedIn);
            Assert.Empty(await state.AccountsAsync(Claude));
        }
        finally { window.Window.Destroy(); }
    });

    [Fact]
    public Task RemovingASetAsideAccountLeavesTheShownOne() => host.RunAsync(async () =>
    {
        var state = await States.DemoAsync(enabled: ["claude_code"]);
        await AddWorkAccountAsync(state);
        var parked = (await state.AccountsAsync(Claude)).Single(a => !a.Active);
        await state.SignOutAsync(Claude, parked.Key);
        Assert.Equal("alex@work.example", state[Claude].Account!.Email);
        Assert.Single(await state.AccountsAsync(Claude));
    });
}
