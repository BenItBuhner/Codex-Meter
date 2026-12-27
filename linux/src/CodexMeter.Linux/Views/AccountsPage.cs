using CodexMeter.App.Assets;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;

namespace CodexMeter.Linux.Views;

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

    private readonly Dictionary<string, IReadOnlyList<ProviderAccount>> accounts = new();

    private async void Render()
    {
        try { await RenderAsync(); }
        catch (Exception error) { AppLog.Write("Accounts page failed to load: " + error.Message); }
    }

    private async Task RenderAsync()
    {
        var ticket = ++renderTicket;
        var loaded = new Dictionary<string, IReadOnlyList<ProviderAccount>>();
        foreach (var candidate in state.SidebarCandidates)
        {
            var roster = await state.AccountsAsync(candidate);
            if (roster.Count > 0) loaded[ProviderFamily.Id(candidate)] = roster;
        }
        if (ticket != renderTicket) return;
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
        var listed = order.Concat(state.Entries.Where(e => e.SigningIn && !ProviderFamily.ContainsFamily(order, e.Provider)).Select(e => e.Provider)).ToList();
        for (var index = 0; index < listed.Count; index++)
        {
            var provider = listed[index];
            var family = ProviderFamily.Id(provider);
            var signingIn = ProviderFamily.Family(provider).Any(m => state.Supports(m) && state[m].SigningIn);
            var signedIn = accounts.TryGetValue(family, out var list) && list.Count > 0;
            Adw.PreferencesRow row;
            Adw.ExpanderRow? expander = null;
            Adw.ActionRow? plain = null;
            if (signedIn)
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
            row.SetName((signedIn || signingIn ? "Account_" : "ProviderRow_") + provider.Id);
            var mark = ProviderIcons.Create(provider.Id, 20);
            mark.SetMarginEnd(4);
            if (expander is not null) expander.AddPrefix(mark); else plain!.AddPrefix(mark);
            if (signingIn && !signedIn)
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
                var all = accounts[family];
                var shown = all.FirstOrDefault(a => a.Active) ?? all[0];
                expander.SetSubtitle(GLib.Markup.EscapeText(all.Count == 1 ? shown.Summary : $"{all.Count} accounts · showing {shown.Label}"));
                expander.SetExpanded(expanded.Contains(family));
                expander.OnNotify += (_, args) =>
                {
                    if (args.Pspec.GetName() != "expanded") return;
                    if (expander.GetExpanded()) expanded.Add(family); else expanded.Remove(family);
                };
                AddAccountRows(expander, provider, all);
                if (ProviderFamily.ChoosesAccountKind(provider)) expander.AddRow(GrokLogoRow());
            }
            else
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
                var on = args.State;
                GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () => { state.SetEnabled(provider, on); return false; });
                return false;
            };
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
            empty.SetSubtitle("Use Add Account to connect ChatGPT, Claude, Grok or another service.");
            connected.Add(empty);
        }
        preferences.Add(connected);
        groups.Add(connected);

        var privacy = Adw.PreferencesGroup.New();
        privacy.SetDescription(SignInDialog.StorageDescription(App.Current?.KeyLocation));
        preferences.Add(privacy);
        groups.Add(privacy);
    }

    private Adw.ComboRow GrokLogoRow()
    {
        var row = Adw.ComboRow.New();
        row.SetTitle("Logo");
        row.SetName("GrokLogoRow");
        row.SetModel(Gtk.StringList.New([UsageProvider.GrokBuild.BackendName, UsageProvider.Grok.BackendName]));
        row.SetSelected(ProviderFamily.Logo(state.Settings.Current.GrokLogo) == ProviderFamily.LogoGrok ? 1u : 0u);
        row.OnNotify += (_, args) =>
        {
            if (args.Pspec.GetName() != "selected") return;
            var logo = row.GetSelected() == 1 ? ProviderFamily.LogoGrok : ProviderFamily.LogoGrokBuild;
            if (logo == ProviderFamily.Logo(state.Settings.Current.GrokLogo)) return;
            GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () =>
            {
                state.Settings.Update(s => s with { GrokLogo = logo });
                return false;
            });
        };
        return row;
    }

    private void AddAccountRows(Adw.ExpanderRow expander, UsageProvider provider, IReadOnlyList<ProviderAccount> list)
    {
        var group = Gtk.CheckButton.New();
        for (var index = 0; index < list.Count; index++)
        {
            var account = list[index];
            var row = Adw.ActionRow.New();
            var backend = account.Backend ?? provider;
            row.SetTitle(GLib.Markup.EscapeText(account.Label));
            row.SetTitleSelectable(false);
            if (account.Subtitle.Length > 0) row.SetSubtitle(GLib.Markup.EscapeText(account.Subtitle));
            row.SetName($"AccountRow_{provider.Id}_{index}");
            var radio = Gtk.CheckButton.New();
            radio.SetValign(Gtk.Align.Center);
            radio.SetGroup(group);
            radio.SetActive(account.Active);
            radio.SetTooltipText(account.Active ? "Shown on the dashboard" : "Show this account");
            radio.OnToggled += async (_, _) =>
            {
                if (!radio.GetActive() || account.Active) return;
                await state.ShowAccountAsync(account);
                window.ShowToast($"Showing {account.Label}.");
            };
            row.AddPrefix(radio);
            row.SetActivatableWidget(radio);
            var signOut = Gtk.Button.NewWithLabel("Sign Out");
            signOut.SetValign(Gtk.Align.Center);
            signOut.SetName(account.Active ? "SignOut_" + provider.Id : $"SignOut_{provider.Id}_{index}");
            signOut.OnClicked += (_, _) => ConfirmSignOut(backend, account);
            row.AddSuffix(signOut);
            expander.AddRow(row);
        }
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

    public Adw.AlertDialog ConfirmSignOut(UsageProvider provider, ProviderAccount? account = null)
    {
        var others = accounts.TryGetValue(ProviderFamily.Id(provider), out var list) ? list.Count - 1 : 0;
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
        text.Append(state.Settings.Current.GrokLogo).Append('\n');
        foreach (var provider in state.SidebarCandidates.Concat(state.Entries.Where(e => e.SigningIn).Select(e => e.Provider)))
        {
            var entry = state[provider];
            text.Append(provider.Id).Append(entry.SignedIn ? 'S' : '-').Append(entry.SigningIn ? 'I' : '-').Append(enabled.Contains(provider) ? 'E' : '-');
            if (loaded.TryGetValue(ProviderFamily.Id(provider), out var list))
                foreach (var account in list) text.Append('|').Append(account.Key).Append(account.Active ? '*' : ' ').Append(account.Summary);
            text.Append('\n');
        }
        return text.ToString();
    }
}
