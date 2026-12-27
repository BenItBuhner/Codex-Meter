using CodexMeter.App.Assets;
using CodexMeter.App.Controls;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CommunityToolkit.WinUI.Controls;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;

namespace CodexMeter.App.Views;

public sealed class AccountsPage : PageBase
{
    private readonly InfoBar status = new() { IsClosable = true, IsOpen = false, Margin = new Thickness(0, 0, 0, 8) };
    private readonly StackPanel connected = new() { Spacing = 4 };
    private bool dirty;
    private int renderTicket;
    private string? rendered;
    private readonly HashSet<string> expanded = [];
    private readonly Dictionary<string, IReadOnlyList<ProviderAccount>> accounts = new();

    public AccountsPage() : base(1000)
    {
        Body.Children.Add(PageTitle("Providers", "AccountsTitle"));
        Body.Children.Add(status);

        var header = new Grid { Margin = new Thickness(1, 8, 0, 8) };
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var label = Cards.Text("On your dashboard", "BodyStrongTextBlockStyle", wrap: false);
        label.VerticalAlignment = VerticalAlignment.Center;
        header.Children.Add(label);
        var add = new Button { Style = Cards.Style("AccentButtonStyle") };
        var addContent = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        addContent.Children.Add(new FontIcon { Glyph = "", FontSize = 14 });
        addContent.Children.Add(new TextBlock { Text = "Add account" });
        add.Content = addContent;
        AutomationProperties.SetAutomationId(add, "AddAccountButton");
        AutomationProperties.SetName(add, "Add account");
        add.Click += async (_, _) =>
        {
            if (App.Current?.Window is { } window && await window.AddAccountAsync() is { } error) Show(error, InfoBarSeverity.Error);
        };
        Grid.SetColumn(add, 1);
        header.Children.Add(add);
        Body.Children.Add(header);
        Body.Children.Add(connected);
    }

    protected override void Attach()
    {
        State.ProviderChanged += OnChanged;
        State.ProvidersChanged += QueueRender;
        State.AccountsChanged += OnChanged;
        Render();
    }

    protected override void Detach()
    {
        State.ProviderChanged -= OnChanged;
        State.ProvidersChanged -= QueueRender;
        State.AccountsChanged -= OnChanged;
    }

    private void OnChanged(UsageProvider _) => QueueRender();

    private void QueueRender()
    {
        if (dirty) return;
        dirty = true;
        DispatcherQueue.TryEnqueue(() =>
        {
            dirty = false;
            Render();
        });
    }

    private async void Render()
    {
        try { await RenderAsync(); }
        catch (Exception error) { App.Log("Accounts page failed to load: " + error.Message); }
    }

    private async Task RenderAsync()
    {
        var ticket = ++renderTicket;
        var loaded = new Dictionary<string, IReadOnlyList<ProviderAccount>>();
        foreach (var candidate in State.SidebarCandidates)
        {
            var roster = await State.AccountsAsync(candidate);
            if (roster.Count > 0) loaded[ProviderFamily.Id(candidate)] = roster;
        }
        if (ticket != renderTicket) return;
        var signature = Signature(loaded);
        if (signature == rendered) return;
        rendered = signature;
        accounts.Clear();
        foreach (var (id, list) in loaded) accounts[id] = list;
        foreach (var open in connected.Children.OfType<SettingsExpander>())
        {
            var id = AutomationProperties.GetAutomationId(open);
            if (id.StartsWith("Account_", StringComparison.Ordinal))
            {
                if (open.IsExpanded) expanded.Add(id["Account_".Length..]);
                else expanded.Remove(id["Account_".Length..]);
            }
        }
        var keepOpen = new HashSet<string>(expanded);
        connected.Children.Clear();
        expanded.Clear();
        expanded.UnionWith(keepOpen);
        var enabled = State.EnabledProviders;
        var order = State.SidebarCandidates.ToList();
        var listed = order.Concat(State.Entries.Where(e => e.SigningIn && !ProviderFamily.ContainsFamily(order, e.Provider)).Select(e => e.Provider)).ToList();
        foreach (var provider in listed)
        {
            var family = ProviderFamily.Id(provider);
            var signingIn = ProviderFamily.Family(provider).Any(m => State.Supports(m) && State[m].SigningIn);
            var signedIn = accounts.TryGetValue(family, out var list) && list.Count > 0;
            SettingsCard? card = null;
            SettingsExpander? expander = null;
            if (signedIn && list is not null)
            {
                var shown = list.FirstOrDefault(a => a.Active) ?? list[0];
                expander = new SettingsExpander
                {
                    Header = provider.DisplayName,
                    HeaderIcon = ProviderIcons.Create(provider.Id, 20),
                    Description = list.Count == 1 ? shown.Summary : $"{list.Count} accounts · showing {shown.Label}",
                    IsExpanded = keepOpen.Contains(provider.Id),
                };
                expander.Expanded += (_, _) => expanded.Add(provider.Id);
                expander.Collapsed += (sender, _) => { if (sender is FrameworkElement { IsLoaded: true }) expanded.Remove(provider.Id); };
                AutomationProperties.SetAutomationId(expander, "Account_" + provider.Id);
                AddAccountItems(expander, provider, list);
                if (ProviderFamily.ChoosesAccountKind(provider)) expander.Items.Add(GrokLogoCard());
            }
            else
            {
                card = new SettingsCard
                {
                    Header = provider.DisplayName,
                    HeaderIcon = ProviderIcons.Create(provider.Id, 20),
                };
                AutomationProperties.SetAutomationId(card, (signingIn ? "Account_" : "ProviderRow_") + provider.Id);
                if (signingIn)
                {
                    card.Description = "Signing in…";
                    card.Content = new ProgressRing { IsActive = true, Width = 20, Height = 20 };
                    connected.Children.Add(card);
                    continue;
                }
                card.Description = "Not signed in";
            }
            var position = order.IndexOf(provider);
            var controls = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4 };
            controls.Children.Add(MoveButton("\uE70E", $"Move {provider.DisplayName} up", position > 0, () => State.Move(provider, -1)));
            controls.Children.Add(MoveButton("\uE70D", $"Move {provider.DisplayName} down", position >= 0 && position < order.Count - 1, () => State.Move(provider, 1)));
            var toggle = new ToggleSwitch { IsOn = enabled.Contains(provider), OnContent = "", OffContent = "", MinWidth = 0 };
            AutomationProperties.SetAutomationId(toggle, "ProviderToggle_" + provider.Id);
            AutomationProperties.SetName(toggle, "Show " + provider.DisplayName);
            toggle.IsEnabled = !(toggle.IsOn && enabled.Count == 1);
            toggle.Toggled += (_, _) => State.SetEnabled(provider, toggle.IsOn);
            controls.Children.Add(toggle);
            if (expander is not null)
            {
                expander.Content = controls;
                connected.Children.Add(expander);
            }
            else
            {
                card!.Content = controls;
                connected.Children.Add(card);
            }
        }
        if (connected.Children.Count == 0)
        {
            var empty = Cards.Text("No accounts yet. Choose Add account to connect ChatGPT, Claude, Grok, Copilot and more.", "SecondaryTextStyle");
            empty.Margin = new Thickness(1, 0, 0, 0);
            connected.Children.Add(empty);
        }
    }

    private string Signature(Dictionary<string, IReadOnlyList<ProviderAccount>> loaded)
    {
        var text = new System.Text.StringBuilder();
        var enabled = State.EnabledProviders;
        text.Append(State.Settings.Current.GrokLogo).Append('\n');
        foreach (var provider in State.SidebarCandidates.Concat(State.Entries.Where(e => e.SigningIn).Select(e => e.Provider)))
        {
            var entry = State[provider];
            text.Append(provider.Id).Append(entry.SignedIn ? 'S' : '-').Append(entry.SigningIn ? 'I' : '-').Append(enabled.Contains(provider) ? 'E' : '-');
            if (loaded.TryGetValue(ProviderFamily.Id(provider), out var list))
                foreach (var account in list) text.Append('|').Append(account.Key).Append(account.Active ? '*' : ' ').Append(account.Summary);
            text.Append('\n');
        }
        return text.ToString();
    }

    internal static Button MoveButton(string glyph, string name, bool enabled, Action move)
    {
        var button = new Button { Content = new FontIcon { Glyph = glyph, FontSize = 12 }, IsEnabled = enabled, Padding = new Thickness(8) };
        AutomationProperties.SetName(button, name);
        ToolTipService.SetToolTip(button, name);
        button.Click += (_, _) => move();
        return button;
    }

    private SettingsCard GrokLogoCard()
    {
        var box = new ComboBox { MinWidth = 160 };
        box.Items.Add(UsageProvider.GrokBuild.BackendName);
        box.Items.Add(UsageProvider.Grok.BackendName);
        box.SelectedIndex = ProviderFamily.Logo(State.Settings.Current.GrokLogo) == ProviderFamily.LogoGrok ? 1 : 0;
        AutomationProperties.SetAutomationId(box, "GrokLogoBox");
        AutomationProperties.SetName(box, "Logo");
        box.SelectionChanged += (_, _) =>
        {
            var logo = box.SelectedIndex == 1 ? ProviderFamily.LogoGrok : ProviderFamily.LogoGrokBuild;
            if (logo == ProviderFamily.Logo(State.Settings.Current.GrokLogo)) return;
            DispatcherQueue.TryEnqueue(() => State.Settings.Update(s => s with { GrokLogo = logo }));
        };
        var card = new SettingsCard { Header = "Logo", Content = box };
        AutomationProperties.SetAutomationId(card, "GrokLogoRow");
        return card;
    }

    private void AddAccountItems(SettingsExpander expander, UsageProvider provider, IReadOnlyList<ProviderAccount> list)
    {
        for (var index = 0; index < list.Count; index++)
        {
            var account = list[index];
            var backend = account.Backend ?? provider;
            var radio = new RadioButton
            {
                GroupName = "shown_" + provider.Id,
                IsChecked = account.Active,
                MinWidth = 0,
                Content = account.Label,
            };
            AutomationProperties.SetAutomationId(radio, $"ShowAccount_{provider.Id}_{index}");
            AutomationProperties.SetName(radio, $"Show {account.Label}");
            radio.Checked += async (_, _) =>
            {
                if (account.Active) return;
                await State.ShowAccountAsync(account);
                Show($"Showing {account.Label}.", InfoBarSeverity.Success);
            };
            var signOut = new Button { Content = "Sign out" };
            AutomationProperties.SetAutomationId(signOut, account.Active ? "SignOut_" + provider.Id : $"SignOut_{provider.Id}_{index}");
            AutomationProperties.SetName(signOut, $"Sign out of {account.Label}");
            signOut.Click += async (_, _) => await ConfirmSignOutAsync(backend, account);
            var item = new SettingsCard
            {
                Header = radio,
                Content = signOut,
            };
            if (account.Subtitle.Length > 0) item.Description = account.Subtitle;
            AutomationProperties.SetAutomationId(item, $"AccountRow_{provider.Id}_{index}");
            expander.Items.Add(item);
        }
        var add = new HyperlinkButton { Content = "Add account" };
        AutomationProperties.SetAutomationId(add, "AddAccount_" + provider.Id);
        add.Click += async (_, _) =>
        {
            if (App.Current?.Window is { } window && await window.AddAccountAsync(provider) is { } error) Show(error, InfoBarSeverity.Error);
        };
        var another = UsageProvider.SignInKinds(provider).Count > 1 ? provider.DisplayName : provider.AccountName;
        expander.ItemsFooter = new SettingsCard { Header = $"Another {another} account", HeaderIcon = new SymbolIcon(Symbol.Add), Content = add };
    }

    private async Task ConfirmSignOutAsync(UsageProvider provider, ProviderAccount? account = null)
    {
        var others = accounts.TryGetValue(ProviderFamily.Id(provider), out var list) ? list.Count - 1 : 0;
        var rest = others > 0
            ? $"Your other {provider.DisplayName} {(others == 1 ? "account stays" : "accounts stay")} connected."
            : "Your other accounts stay connected.";
        var dialog = SignInFlow.Dialog(XamlRoot, account is null ? $"Sign out of {provider.DisplayName}?" : $"Sign out of {account.Label}?",
            Cards.Text($"Codex Meter forgets this {provider.AccountName} sign-in, its saved usage and its history on this PC. {rest}",
                "BodyTextBlockStyle"), "SignOutDialog");
        dialog.PrimaryButtonText = "Sign out";
        dialog.DefaultButton = ContentDialogButton.Close;
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        await State.SignOutAsync(provider, account?.Key);
        Show($"Signed out of {account?.Label ?? provider.DisplayName}.", InfoBarSeverity.Success);
    }

    private void Show(string message, InfoBarSeverity severity)
    {
        status.Message = message;
        status.Severity = severity;
        status.IsOpen = true;
    }
}
