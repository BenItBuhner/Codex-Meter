using CodexMeter.App.Services;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;

namespace CodexMeter.App.Views;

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
        Button = new AppBarButton { Label = "Account", Icon = new FontIcon { Glyph = "" }, Flyout = menu, Visibility = Visibility.Collapsed };
        AutomationProperties.SetAutomationId(Button, "AccountButton");
        AutomationProperties.SetName(Button, "Accounts");
        ToolTipService.SetToolTip(Button, "Accounts");
    }

    private Func<string?, Task> ShowError { get; }

    public AppBarButton Button { get; }

    public IReadOnlyList<ProviderAccount> Accounts { get; private set; } = Array.Empty<ProviderAccount>();

    public async Task RefreshAsync()
    {
        var ticket = ++version;
        var accounts = await state.AccountsAsync(provider);
        if (ticket != version) return;
        Accounts = accounts;
        Button.Visibility = state[provider].SignedIn || accounts.Count > 0 ? Visibility.Visible : Visibility.Collapsed;
        menu.Items.Clear();
        var showsAll = state.IsAll(provider);
        if (accounts.Count >= 2)
        {
            var all = new RadioMenuFlyoutItem { Text = PooledUsage.All, GroupName = "accounts_" + provider.Id, IsChecked = showsAll };
            AutomationProperties.SetAutomationId(all, "SwitchAccount_All");
            all.Click += (_, _) => state.SetAll(provider, true);
            menu.Items.Add(all);
        }
        for (var index = 0; index < accounts.Count; index++)
        {
            var account = accounts[index];
            var item = new RadioMenuFlyoutItem { Text = account.Summary, GroupName = "accounts_" + provider.Id, IsChecked = account.Active && !showsAll };
            AutomationProperties.SetAutomationId(item, $"SwitchAccount_{index}");
            item.Click += async (_, _) =>
            {
                if (account.Active && !state.IsAll(provider)) return;
                await state.ShowAccountAsync(account);
            };
            menu.Items.Add(item);
        }
    }
}
