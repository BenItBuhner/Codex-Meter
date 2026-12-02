using CodexMeter.App.Services;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;

namespace CodexMeter.App.Views;

/// <summary>
/// The dashboard's account button: a command bar button whose WinUI menu flyout lists the
/// provider's accounts as radio items, then Add account and Manage accounts, the way Windows
/// account pickers look. Choosing an account shows it; the others keep their numbers.
/// </summary>
public sealed class AccountSwitcher
{
    private readonly AppState state;
    private readonly UsageProvider provider;
    private readonly MenuFlyout menu = new() { Placement = Microsoft.UI.Xaml.Controls.Primitives.FlyoutPlacementMode.BottomEdgeAlignedRight };
    private int version;

    public AccountSwitcher(AppState state, UsageProvider provider, Func<string?, Task> showError)
    {
        this.state = state;
        this.provider = provider;
        ShowError = showError;
        // Segoe Fluent Icons "Contact", the person glyph Windows uses for accounts.
        Button = new AppBarButton { Label = "Account", Icon = new FontIcon { Glyph = "" }, Flyout = menu, Visibility = Visibility.Collapsed };
        AutomationProperties.SetAutomationId(Button, "AccountButton");
        AutomationProperties.SetName(Button, "Accounts");
        ToolTipService.SetToolTip(Button, "Accounts");
    }

    private Func<string?, Task> ShowError { get; }

    public AppBarButton Button { get; }

    /// <summary>The accounts as last loaded (for tests and the walk-through).</summary>
    public IReadOnlyList<ProviderAccount> Accounts { get; private set; } = Array.Empty<ProviderAccount>();

    /// <summary>Reloads the account list; the button shows once the provider is signed in.</summary>
    public async Task RefreshAsync()
    {
        var ticket = ++version;
        var accounts = await state.AccountsAsync(provider);
        if (ticket != version) return;
        Accounts = accounts;
        Button.Visibility = state[provider].SignedIn ? Visibility.Visible : Visibility.Collapsed;
        menu.Items.Clear();
        for (var index = 0; index < accounts.Count; index++)
        {
            var account = accounts[index];
            var item = new RadioMenuFlyoutItem { Text = account.Summary, GroupName = "accounts_" + provider.Id, IsChecked = account.Active };
            AutomationProperties.SetAutomationId(item, $"SwitchAccount_{index}");
            item.Click += async (_, _) =>
            {
                if (account.Active) return;
                await state.SwitchAccountAsync(provider, account.Key);
            };
            menu.Items.Add(item);
        }
        menu.Items.Add(new MenuFlyoutSeparator());
        var add = new MenuFlyoutItem { Text = "Add account", Icon = new SymbolIcon(Symbol.Add) };
        AutomationProperties.SetAutomationId(add, "AddAnotherAccount");
        add.Click += async (_, _) =>
        {
            if (App.Current?.Window is { } window) await ShowError(await window.AddAccountAsync(provider));
        };
        menu.Items.Add(add);
        var manage = new MenuFlyoutItem { Text = "Manage accounts", Icon = new FontIcon { Glyph = "" } };
        AutomationProperties.SetAutomationId(manage, "ManageAccounts");
        manage.Click += (_, _) => App.Current?.Window?.Navigate("accounts");
        menu.Items.Add(manage);
    }
}
