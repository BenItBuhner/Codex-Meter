using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;

namespace CodexMeter.Linux.Views;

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
            var id = args.Value?.GetString(out nuint _length) ?? "";
            if (id == PooledUsage.AllChoice)
            {
                if (!state.OffersAll(provider) || state.IsAll(provider)) return;
                choose.SetState(args.Value!);
                state.SetAll(provider, true);
                window.ShowToast("Showing all accounts.");
                return;
            }
            if (accounts.FirstOrDefault(a => a.MemberId == id) is not { } target) return;
            if (target.Active && !state.IsAll(provider)) return;
            choose.SetState(args.Value!);
            await state.ShowAccountAsync(target);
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

    public IReadOnlyList<ProviderAccount> Accounts => accounts;

    public async Task RefreshAsync()
    {
        var ticket = ++version;
        var list = await state.AccountsAsync(provider);
        if (ticket != version) return;
        accounts = list;
        Button.SetVisible(state[provider].SignedIn || list.Count > 0);
        var active = list.FirstOrDefault(a => a.Active);
        Button.SetTooltipText("Accounts");
        choose.SetState(GLib.Variant.NewString(state.IsAll(provider) ? PooledUsage.AllChoice : active?.MemberId ?? ""));

        var menu = Gio.Menu.New();
        var people = Gio.Menu.New();
        if (list.Count >= 2)
        {
            var all = Gio.MenuItem.New(PooledUsage.All, null);
            all.SetActionAndTargetValue("acct.choose", GLib.Variant.NewString(PooledUsage.AllChoice));
            people.AppendItem(all);
        }
        foreach (var account in list)
        {
            var item = Gio.MenuItem.New(account.Summary, null);
            item.SetActionAndTargetValue("acct.choose", GLib.Variant.NewString(account.MemberId));
            people.AppendItem(item);
        }
        menu.AppendSection(provider.DisplayName, people);
        var more = Gio.Menu.New();
        more.Append("_Add Account…", "acct.add");
        more.Append("_Manage Accounts…", "acct.manage");
        menu.AppendSection(null, more);
        Button.SetMenuModel(menu);
    }

    public void Open() => Button.Popup();
}
