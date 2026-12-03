using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;

namespace CodexMeter.Linux.Views;

/// <summary>
/// The dashboard's account button: a GNOME menu button (avatar icon) whose popover lists the
/// provider's accounts as radio items, then Add Account… and Manage Accounts…, like the account
/// menus in GNOME's own apps. Choosing an account shows it; the others keep their numbers.
/// </summary>
public sealed class AccountSwitcher
{
    private readonly AppState state;
    private readonly MainWindow window;
    private readonly UsageProvider provider;
    private readonly Gio.SimpleActionGroup actions = Gio.SimpleActionGroup.New();
    private readonly Gio.SimpleAction choose;
    private IReadOnlyList<ProviderAccount> accounts = [];
    private int version;

    public AccountSwitcher(AppState state, MainWindow window, UsageProvider provider)
    {
        this.state = state;
        this.window = window;
        this.provider = provider;
        Button = Gtk.MenuButton.New();
        Button.SetIconName("avatar-default-symbolic");
        Button.SetTooltipText("Accounts");
        Button.SetName("AccountButton");
        Button.SetVisible(false);

        choose = Gio.SimpleAction.NewStateful("choose", GLib.VariantType.New("s"), GLib.Variant.NewString(""));
        choose.OnChangeState += async (_, args) =>
        {
            var key = args.Value?.GetString(out nuint _length) ?? "";
            if (accounts.FirstOrDefault(a => a.Key == key) is not { Active: false } target) return;
            choose.SetState(args.Value!);
            await state.SwitchAccountAsync(provider, target.Key);
            window.ShowToast($"Showing {target.Label}.");
        };
        actions.AddAction(choose);
        var add = Gio.SimpleAction.New("add", null);
        add.OnActivate += async (_, _) =>
        {
            if (await window.AddAccountAsync(provider) is { } error) window.ShowToast(error);
        };
        actions.AddAction(add);
        var manage = Gio.SimpleAction.New("manage", null);
        manage.OnActivate += (_, _) => window.Navigate("accounts");
        actions.AddAction(manage);
        Button.InsertActionGroup("acct", actions);
    }

    public Gtk.MenuButton Button { get; }

    /// <summary>The menu as last built, for the screenshot run.</summary>
    public IReadOnlyList<ProviderAccount> Accounts => accounts;

    /// <summary>Reloads the account list; shown once the provider is signed in.</summary>
    public async Task RefreshAsync()
    {
        var ticket = ++version;
        var list = await state.AccountsAsync(provider);
        if (ticket != version) return;
        accounts = list;
        Button.SetVisible(state[provider].SignedIn);
        var active = list.FirstOrDefault(a => a.Active);
        Button.SetTooltipText("Accounts");
        choose.SetState(GLib.Variant.NewString(active?.Key ?? ""));

        var menu = Gio.Menu.New();
        var people = Gio.Menu.New();
        foreach (var account in list)
        {
            var item = Gio.MenuItem.New(account.Summary, null);
            item.SetActionAndTargetValue("acct.choose", GLib.Variant.NewString(account.Key));
            people.AppendItem(item);
        }
        menu.AppendSection(provider.DisplayName, people);
        var more = Gio.Menu.New();
        more.Append("_Add Account…", "acct.add");
        more.Append("_Manage Accounts…", "acct.manage");
        menu.AppendSection(null, more);
        Button.SetMenuModel(menu);
    }

    /// <summary>Opens the popover (screenshots and the walk-through).</summary>
    public void Open() => Button.Popup();
}
