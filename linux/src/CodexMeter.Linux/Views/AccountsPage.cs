using CodexMeter.App.Assets;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;

namespace CodexMeter.Linux.Views;

/// <summary>
/// Providers, like Settings → Providers on the phone apps: every connected or shown service with its
/// account, the switch for its sidebar page, its place in the order, Sign Out, and Add Account.
/// (Accounts and the sidebar's provider list are one page.) Its tag stays "accounts".
/// </summary>
public sealed class AccountsPage : IPage
{
    private readonly AppState state;
    private readonly MainWindow window;
    private readonly Adw.PreferencesPage preferences;
    private readonly Gtk.ScrolledWindow scroller;
    private readonly Action<UsageProvider> onChanged;
    private readonly Action onProvidersChanged;
    private bool dirty;
    private readonly List<Adw.PreferencesGroup> groups = [];
    private readonly HashSet<string> expanded = [];
    private readonly Action<UsageProvider> onAccountsChanged;
    private int renderTicket;
    /// <summary>What the list last showed; a refresh that changes none of it leaves the rows alone.</summary>
    private string? rendered;

    public AccountsPage(AppState state, MainWindow window)
    {
        this.state = state;
        this.window = window;
        preferences = Adw.PreferencesPage.New();
        preferences.SetName("AccountsPage");
        var view = Adw.ToolbarView.New();
        view.AddTopBar(Adw.HeaderBar.New());
        view.SetContent(preferences);
        Page = Adw.NavigationPage.New(view, "Providers");
        Page.SetTag("accounts");
        scroller = FindScroller(preferences) ?? Gtk.ScrolledWindow.New();
        onChanged = _ => QueueRender();
        onProvidersChanged = QueueRender;
        state.ProviderChanged += onChanged;
        state.ProvidersChanged += onProvidersChanged;
        onAccountsChanged = _ => QueueRender();
        state.AccountsChanged += onAccountsChanged;
        Render();
    }

    public string Tag => "accounts";
    public Adw.NavigationPage Page { get; }
    public Gtk.ScrolledWindow Scroller => scroller;

    public void Detach()
    {
        state.ProviderChanged -= onChanged;
        state.ProvidersChanged -= onProvidersChanged;
        state.AccountsChanged -= onAccountsChanged;
    }

    /// <summary>Rebuilds once after a burst of changes, not inside the switch that caused them.</summary>
    private void QueueRender()
    {
        if (dirty) return;
        dirty = true;
        GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () =>
        {
            dirty = false;
            Render();
            return false;
        });
    }

    internal static Gtk.ScrolledWindow? FindScroller(Gtk.Widget root)
    {
        if (root is Gtk.ScrolledWindow scrolled) return scrolled;
        for (var child = root.GetFirstChild(); child is not null; child = child.GetNextSibling())
            if (FindScroller(child) is { } found) return found;
        return null;
    }

    /// <summary>Every signed-in provider's accounts, loaded before the page is built.</summary>
    private readonly Dictionary<string, IReadOnlyList<ProviderAccount>> accounts = new();

    private async void Render()
    {
        var ticket = ++renderTicket;
        var loaded = new Dictionary<string, IReadOnlyList<ProviderAccount>>();
        foreach (var entry in state.Entries.Where(e => e.SignedIn)) loaded[entry.Provider.Id] = await state.AccountsAsync(entry.Provider);
        if (ticket != renderTicket) return;
        // Refreshes land every few seconds while the page is open; rebuilding then would swap the
        // rows under the pointer and swallow a click, so only rebuild when what's listed changed.
        var signature = Signature(loaded);
        if (signature == rendered) return;
        rendered = signature;
        accounts.Clear();
        foreach (var (id, list) in loaded) accounts[id] = list;
        foreach (var group in groups) preferences.Remove(group);
        groups.Clear();

        var connected = Adw.PreferencesGroup.New();
        connected.SetTitle("On Your Dashboard");
        var add = Gtk.Button.New();
        var addContent = Adw.ButtonContent.New();
        addContent.SetIconName("list-add-symbolic");
        addContent.SetLabel("Add Account");
        add.SetChild(addContent);
        add.AddCssClass("flat");
        add.SetValign(Gtk.Align.Center);
        add.SetName("AddAccountButton");
        add.OnClicked += async (_, _) =>
        {
            if (await window.AddAccountAsync() is { } error) window.ShowToast(error);
        };
        connected.SetHeaderSuffix(add);

        var enabled = state.EnabledProviders;
        var order = state.SidebarCandidates.ToList();
        var listed = order.Concat(state.Entries.Where(e => e.SigningIn && !order.Contains(e.Provider)).Select(e => e.Provider)).ToList();
        for (var index = 0; index < listed.Count; index++)
        {
            var provider = listed[index];
            var entry = state[provider];
            // A connected provider expands to its accounts; the others are plain rows.
            Adw.PreferencesRow row;
            Adw.ExpanderRow? expander = null;
            Adw.ActionRow? plain = null;
            if (entry.SignedIn && accounts.TryGetValue(provider.Id, out var list) && list.Count > 0)
            {
                expander = Adw.ExpanderRow.New();
                row = expander;
            }
            else
            {
                plain = Adw.ActionRow.New();
                row = plain;
            }
            row.SetTitle(provider.DisplayName);
            // Account_ marks a connected (or connecting) service; ProviderRow_ one that isn't.
            row.SetName((entry.SignedIn || entry.SigningIn ? "Account_" : "ProviderRow_") + provider.Id);
            var mark = ProviderIcons.Create(provider.Id, 20);
            mark.SetMarginEnd(4);
            if (expander is not null) expander.AddPrefix(mark); else plain!.AddPrefix(mark);
            if (entry.SigningIn && !entry.SignedIn)
            {
                plain!.SetSubtitle("Signing in…");
                var spinner = Gtk.Spinner.New();
                spinner.SetSpinning(true);
                plain.AddSuffix(spinner);
                connected.Add(row);
                continue;
            }
            if (expander is not null)
            {
                var all = accounts[provider.Id];
                var shown = all.FirstOrDefault(a => a.Active);
                expander.SetSubtitle(all.Count == 1 ? shown?.Summary ?? "" : $"{all.Count} accounts · showing {shown?.Label}");
                expander.SetExpanded(expanded.Contains(provider.Id));
                expander.OnNotify += (_, args) =>
                {
                    if (args.Pspec.GetName() != "expanded") return;
                    if (expander.GetExpanded()) expanded.Add(provider.Id); else expanded.Remove(provider.Id);
                };
                AddAccountRows(expander, provider, all);
            }
            else if (!entry.SignedIn)
            {
                plain!.SetSubtitle("Not signed in");
            }
            var position = order.IndexOf(provider);
            var up = Gtk.Button.NewFromIconName("go-up-symbolic");
            up.AddCssClass("flat");
            up.SetValign(Gtk.Align.Center);
            up.SetSensitive(position > 0);
            up.SetTooltipText($"Move {provider.DisplayName} up");
            up.OnClicked += (_, _) => state.Move(provider, -1);
            var down = Gtk.Button.NewFromIconName("go-down-symbolic");
            down.AddCssClass("flat");
            down.SetValign(Gtk.Align.Center);
            down.SetSensitive(position >= 0 && position < order.Count - 1);
            down.SetTooltipText($"Move {provider.DisplayName} down");
            down.OnClicked += (_, _) => state.Move(provider, 1);
            var toggle = Gtk.Switch.New();
            toggle.SetValign(Gtk.Align.Center);
            toggle.SetActive(enabled.Contains(provider));
            toggle.SetSensitive(!(toggle.GetActive() && enabled.Count == 1));
            toggle.SetName("ProviderToggle_" + provider.Id);
            toggle.SetTooltipText("Show " + provider.DisplayName);
            toggle.OnStateSet += (_, args) =>
            {
                // The page rebuilds through ProvidersChanged; defer so the switch finishes its own update.
                var on = args.State;
                GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () => { state.SetEnabled(provider, on); return false; });
                return false;
            };
            // An expander row packs suffixes from the end, so they go in backwards to read up, down, switch.
            if (expander is not null)
            {
                expander.AddSuffix(toggle);
                expander.AddSuffix(down);
                expander.AddSuffix(up);
            }
            else
            {
                plain!.AddSuffix(up);
                plain.AddSuffix(down);
                plain.AddSuffix(toggle);
            }
            connected.Add(row);
        }
        if (listed.Count == 0)
        {
            var empty = Adw.ActionRow.New();
            empty.SetTitle("No accounts yet");
            empty.SetSubtitle("Use Add Account to connect Codex, Claude Code, Grok Build or another service.");
            connected.Add(empty);
        }
        preferences.Add(connected);
        groups.Add(connected);

        var privacy = Adw.PreferencesGroup.New();
        privacy.SetDescription(SignInDialog.StorageDescription(App.Current?.KeyLocation));
        preferences.Add(privacy);
        groups.Add(privacy);
    }

    /// <summary>
    /// The accounts inside a provider's row: a radio button for the one shown, Sign Out for each,
    /// and Add Account for another sign-in to the same provider.
    /// </summary>
    private void AddAccountRows(Adw.ExpanderRow expander, UsageProvider provider, IReadOnlyList<ProviderAccount> list)
    {
        // Grouped check buttons draw as radio buttons, even when the provider has one account.
        var group = Gtk.CheckButton.New();
        for (var index = 0; index < list.Count; index++)
        {
            var account = list[index];
            var row = Adw.ActionRow.New();
            row.SetTitle(account.Label);
            row.SetTitleSelectable(false);
            if (account.Plan.Length > 0) row.SetSubtitle(account.Plan);
            row.SetName($"AccountRow_{provider.Id}_{index}");
            var radio = Gtk.CheckButton.New();
            radio.SetValign(Gtk.Align.Center);
            radio.SetGroup(group);
            radio.SetActive(account.Active);
            radio.SetTooltipText(account.Active ? "Shown on the dashboard" : "Show this account");
            radio.OnToggled += async (_, _) =>
            {
                if (!radio.GetActive() || account.Active) return;
                await state.SwitchAccountAsync(provider, account.Key);
                window.ShowToast($"Showing {account.Label}.");
            };
            row.AddPrefix(radio);
            row.SetActivatableWidget(radio);
            var signOut = Gtk.Button.NewWithLabel("Sign Out");
            signOut.SetValign(Gtk.Align.Center);
            signOut.SetName(account.Active ? "SignOut_" + provider.Id : $"SignOut_{provider.Id}_{index}");
            signOut.OnClicked += (_, _) => ConfirmSignOut(provider, account);
            row.AddSuffix(signOut);
            expander.AddRow(row);
        }
        // libadwaita 1.5 (Ubuntu 24.04) has no AdwButtonRow: an activatable row with the add icon.
        var add = Adw.ActionRow.New();
        add.SetTitle("Add Account");
        add.AddPrefix(Gtk.Image.NewFromIconName("list-add-symbolic"));
        add.SetActivatable(true);
        add.SetName("AddAccount_" + provider.Id);
        add.OnActivated += async (_, _) =>
        {
            if (await window.AddAccountAsync(provider) is { } error) window.ShowToast(error);
        };
        expander.AddRow(add);
    }

    /// <summary>Asks before signing out. Public so the screenshot run can show it.</summary>
    public Adw.AlertDialog ConfirmSignOut(UsageProvider provider, ProviderAccount? account = null)
    {
        var others = accounts.TryGetValue(provider.Id, out var list) ? list.Count - 1 : 0;
        var dialog = Adw.AlertDialog.New(account is null ? $"Sign out of {provider.DisplayName}?" : $"Sign out of {account.Label}?",
            $"Codex Meter forgets this {provider.AccountName} sign-in, its saved usage and its history on this computer. "
            + (others > 0 ? $"Your other {provider.DisplayName} {(others == 1 ? "account stays" : "accounts stay")} connected."
                : "Your other accounts stay connected."));
        dialog.AddResponse("cancel", "_Cancel");
        dialog.AddResponse("sign-out", "_Sign Out");
        dialog.SetResponseAppearance("sign-out", Adw.ResponseAppearance.Destructive);
        dialog.SetDefaultResponse("cancel");
        dialog.SetCloseResponse("cancel");
        dialog.OnResponse += async (_, args) =>
        {
            if (args.Response != "sign-out") return;
            await state.SignOutAsync(provider, account?.Key);
            window.ShowToast($"Signed out of {account?.Label ?? provider.DisplayName}.");
        };
        dialog.Present(window.Window);
        return dialog;
    }

    private string Signature(Dictionary<string, IReadOnlyList<ProviderAccount>> loaded)
    {
        var text = new System.Text.StringBuilder();
        var enabled = state.EnabledProviders;
        foreach (var provider in state.SidebarCandidates.Concat(state.Entries.Where(e => e.SigningIn).Select(e => e.Provider)))
        {
            var entry = state[provider];
            text.Append(provider.Id).Append(entry.SignedIn ? 'S' : '-').Append(entry.SigningIn ? 'I' : '-').Append(enabled.Contains(provider) ? 'E' : '-');
            if (loaded.TryGetValue(provider.Id, out var list))
                foreach (var account in list) text.Append('|').Append(account.Key).Append(account.Active ? '*' : ' ').Append(account.Summary);
            text.Append('\n');
        }
        return text.ToString();
    }
}
