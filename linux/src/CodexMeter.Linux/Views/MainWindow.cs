using CodexMeter.App.Assets;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Widgets;

namespace CodexMeter.Linux.Views;

/// <summary>
/// The main window: an adaptive split view with providers, Providers (accounts) and Settings in the sidebar,
/// following the GNOME HIG. Below 640 px it collapses to a single pane with a back button.
/// </summary>
public sealed class MainWindow
{
    private const string AddTag = "add";
    private readonly AppState state;
    private readonly Adw.NavigationSplitView split;
    private readonly Gtk.ListBox providerList;
    private readonly Gtk.ListBox appList;
    private readonly Adw.ToastOverlay toasts;
    private readonly Dictionary<string, (Gtk.ListBoxRow Row, Gtk.Label? Value)> rows = new();
    private IPage? current;
    private string shownProviders = "";
    private bool selecting;

    public MainWindow(Adw.Application app, AppState state)
    {
        this.state = state;
        Window = Adw.ApplicationWindow.New(app);
        Window.SetTitle("Codex Meter");
        Window.SetIconName(AppPaths.AppId);
        Window.SetDefaultSize(1100, 780);
        Window.SetSizeRequest(360, 480);

        providerList = Gtk.ListBox.New();
        providerList.AddCssClass("navigation-sidebar");
        providerList.SetSelectionMode(Gtk.SelectionMode.Single);
        appList = Gtk.ListBox.New();
        appList.AddCssClass("navigation-sidebar");
        appList.SetSelectionMode(Gtk.SelectionMode.Single);
        providerList.OnRowActivated += (_, args) => OnRowActivated(args.Row);
        appList.OnRowActivated += (_, args) => OnRowActivated(args.Row);

        var sidebarBox = Gtk.Box.New(Gtk.Orientation.Vertical, 0);
        sidebarBox.Append(providerList);
        var separator = Gtk.Separator.New(Gtk.Orientation.Horizontal);
        separator.SetMarginStart(12);
        separator.SetMarginEnd(12);
        separator.SetMarginTop(6);
        separator.SetMarginBottom(6);
        sidebarBox.Append(separator);
        sidebarBox.Append(appList);
        var sidebarScroll = Gtk.ScrolledWindow.New();
        sidebarScroll.SetPolicy(Gtk.PolicyType.Never, Gtk.PolicyType.Automatic);
        sidebarScroll.SetChild(sidebarBox);
        sidebarScroll.SetVexpand(true);

        var sidebarView = Adw.ToolbarView.New();
        var sidebarHeader = Adw.HeaderBar.New();
        var menu = Gio.Menu.New();
        menu.Append("Refresh All", "app.refresh");
        menu.Append("About Codex Meter", "app.about");
        menu.Append("Quit", "app.quit");
        var menuButton = Gtk.MenuButton.New();
        menuButton.SetIconName("open-menu-symbolic");
        menuButton.SetMenuModel(menu);
        menuButton.SetTooltipText("Main Menu");
        menuButton.SetPrimary(true);
        sidebarHeader.PackEnd(menuButton);
        sidebarView.AddTopBar(sidebarHeader);
        sidebarView.SetContent(sidebarScroll);
        if (state.IsDemo)
        {
            var badge = Gtk.Label.New("Demo data");
            badge.AddCssClass("demo-badge");
            badge.SetHalign(Gtk.Align.Center);
            badge.SetMarginTop(8);
            badge.SetMarginBottom(10);
            badge.SetTooltipText("Sample usage for every provider. Nothing is saved and nothing is sent.");
            sidebarView.AddBottomBar(badge);
        }
        var sidebarPage = Adw.NavigationPage.New(sidebarView, "Codex Meter");
        sidebarPage.SetTag("sidebar");

        split = Adw.NavigationSplitView.New();
        split.SetSidebar(sidebarPage);
        split.SetMinSidebarWidth(220);
        split.SetMaxSidebarWidth(280);
        // Placeholder until the first page is shown.
        split.SetContent(Adw.NavigationPage.New(Adw.Bin.New(), "Codex Meter"));

        toasts = Adw.ToastOverlay.New();
        toasts.SetChild(split);
        Window.SetContent(toasts);

        var breakpoint = Adw.Breakpoint.New(Adw.BreakpointCondition.Parse("max-width: 640sp"));
        var collapsed = new GObject.Value(GObject.Type.Boolean);
        collapsed.SetBoolean(true);
        breakpoint.AddSetter(split, "collapsed", collapsed);
        Window.AddBreakpoint(breakpoint);

        BuildAppRows();
        BuildProviderRows();
        state.ProvidersChanged += OnProvidersChanged;
        state.ProviderChanged += provider => UpdateRowValue(provider);
        state.Settings.Changed += (_, _) => { foreach (var p in state.EnabledProviders) UpdateRowValue(p); };

        Window.OnCloseRequest += (_, _) =>
        {
            var settings = state.Settings.Current;
            if (AllowClose || !(settings.CloseToTray && settings.ShowTrayIcon && TrayAvailable())) return false;
            Window.SetVisible(false);
            return true;
        };
    }

    public Adw.ApplicationWindow Window { get; }

    /// <summary>Set when quitting: the close button then really closes.</summary>
    public bool AllowClose { get; set; }

    /// <summary>Whether a tray host is showing our icon; without one, closing must not hide the only way back.</summary>
    public Func<bool> TrayAvailable { get; set; } = () => false;

    public string CurrentTag => current?.Tag ?? "";

    /// <summary>
    /// True while the window is open on a page that shows the available update: Priority (its
    /// update card) or Settings (Updates). The automatic check's notification stays quiet then.
    /// </summary>
    public bool ShowsUpdate => Window.GetVisible() && CurrentTag is "priority" or "settings";

    /// <summary>Opens Settings at Updates.</summary>
    public void OpenUpdates()
    {
        Navigate("settings");
        (current as SettingsPage)?.ShowUpdates();
    }

    public IPage? CurrentPage => current;

    public bool IsCollapsed => split.GetCollapsed();

    public void ShowToast(string message)
    {
        var toast = Adw.Toast.New(message);
        toast.SetTimeout(4);
        toasts.AddToast(toast);
    }

    public void ShowAndActivate()
    {
        Window.SetVisible(true);
        Window.Present();
    }

    private void OnProvidersChanged()
    {
        // Settings.Changed fires for every setting; only rebuild when the sidebar's providers changed.
        var ids = ProviderSignature();
        if (ids == shownProviders) return;
        BuildProviderRows();
        var tag = CurrentTag;
        if (tag == "welcome" && state.SignedIn.Count == 0) return;
        if (tag is "accounts" or "settings" || (tag == "priority" && ShowsPriority) || state.EnabledProviders.Any(p => p.Id == tag)) Select(tag);
        else Navigate(state.EnabledProviders.FirstOrDefault()?.Id ?? "accounts");
    }

    private Gtk.ListBoxRow Row(string tag, Gtk.Widget icon, string title, bool withValue, out Gtk.Label? value)
    {
        var box = Gtk.Box.New(Gtk.Orientation.Horizontal, 12);
        box.SetMarginTop(2);
        box.SetMarginBottom(2);
        box.Append(icon);
        var label = Gtk.Label.New(title);
        label.SetXalign(0);
        label.SetHexpand(true);
        label.SetEllipsize(Pango.EllipsizeMode.End);
        box.Append(label);
        value = null;
        if (withValue)
        {
            value = Gtk.Label.New("");
            value.AddCssClass("dim-label");
            value.AddCssClass("caption");
            value.AddCssClass("sidebar-value");
            box.Append(value);
        }
        var row = Gtk.ListBoxRow.New();
        row.SetChild(box);
        row.SetName("Nav_" + tag);
        row.SetTooltipText(title);
        rows[tag] = (row, value);
        return row;
    }

    private void BuildAppRows()
    {
        var add = Gtk.Image.NewFromIconName("list-add-symbolic");
        appList.Append(Row(AddTag, add, "Add Account", false, out _));
        var accounts = Gtk.Image.NewFromIconName("system-users-symbolic");
        appList.Append(Row("accounts", accounts, "Providers", false, out _));
        var settings = Gtk.Image.NewFromIconName("emblem-system-symbolic");
        appList.Append(Row("settings", settings, "Settings", false, out _));
    }

    /// <summary>One row per enabled provider, in the user's order, with its mark and headline number.</summary>
    private void BuildProviderRows()
    {
        selecting = true;
        try
        {
            while (providerList.GetFirstChild() is { } child) providerList.Remove(child);
            foreach (var tag in rows.Keys.Where(t => t is not (AddTag or "accounts" or "settings")).ToList()) rows.Remove(tag);
            shownProviders = ProviderSignature();
            // Like the Android Priority tab: first, next to the providers.
            if (ShowsPriority) providerList.Append(Row("priority", Gtk.Image.NewFromIconName("starred-symbolic"), "Priority", false, out _));
            foreach (var provider in state.EnabledProviders)
            {
                providerList.Append(Row(provider.Id, ProviderIcons.Create(provider.Id, 16), provider.DisplayName, true, out _));
                UpdateRowValue(provider);
            }
        }
        finally { selecting = false; }
    }

    private bool ShowsPriority => state.Settings.Current.ShowPriority && state.SignedIn.Count > 0;

    private string ProviderSignature() => (ShowsPriority ? "priority," : "")
        + string.Join(",", state.EnabledProviders.Select(p => p.Id).Concat(state.SignedIn.Select(p => "+" + p.Id)));

    /// <summary>The sidebar's trailing number: the 5-hour window (or the longest one) for each provider.</summary>
    private void UpdateRowValue(UsageProvider provider)
    {
        if (!rows.TryGetValue(provider.Id, out var row) || row.Value is null) return;
        var entry = state[provider];
        var window = entry.Usage?.FiveHour ?? entry.Usage?.LongWindow;
        var label = row.Value;
        foreach (var css in new[] { "level-normal", "level-caution", "level-critical" }) label.RemoveCssClass(css);
        if (!entry.SignedIn || window is null)
        {
            label.SetText(entry.SignedIn ? "" : "Off");
            return;
        }
        label.SetText(UsageFormat.Percent(window, state.Settings.Current.DisplayMode, compact: true));
        label.AddCssClass(Cards.LevelClass(Cards.Level(window.RemainingPercent)));
    }

    private async void OnRowActivated(Gtk.ListBoxRow row)
    {
        if (selecting) return;
        var tag = rows.FirstOrDefault(pair => pair.Value.Row == row).Key;
        if (tag is null) return;
        if (tag == AddTag)
        {
            // Add Account is an action, not a page: put the selection back and open the picker.
            Select(CurrentTag);
            if (await AddAccountAsync() is { } error) ShowToast(error);
            return;
        }
        Navigate(tag);
        split.SetShowContent(true);
    }

    private void Select(string tag)
    {
        selecting = true;
        try
        {
            providerList.UnselectAll();
            appList.UnselectAll();
            if (rows.TryGetValue(tag, out var row))
            {
                (row.Row.GetParent() as Gtk.ListBox)?.SelectRow(row.Row);
            }
        }
        finally { selecting = false; }
    }

    /// <summary>Picks a service, runs its sign-in, and opens its page once connected. Returns an error to show.</summary>
    public async Task<string?> AddAccountAsync(Action<Adw.Dialog>? opened = null)
    {
        var provider = await AddAccountDialog.PickAsync(state, Window, opened);
        if (provider is null) return null;
        var error = await SignInDialog.RunAsync(state, provider, Window);
        if (error is null && state[provider].SignedIn) Navigate(provider.Id);
        return error;
    }

    /// <summary>Signs in to another account of <paramref name="provider"/>; the current one is set aside, not signed out.</summary>
    public async Task<string?> AddAccountAsync(UsageProvider provider)
    {
        var error = await SignInDialog.RunAsync(state, provider, Window);
        if (error is null && state[provider].SignedIn) Navigate(provider.Id);
        return error;
    }

    /// <summary>Opens Edit dashboard for the page on screen.</summary>
    public Adw.Dialog? EditDashboard() =>
        current is DashboardPage page ? EditDashboardDialog.Present(state, page.Provider, Window) : null;

    /// <summary>Opens a service dashboard ("codex", "cursor", ...), "accounts", "settings" or "welcome".</summary>
    public void Navigate(string tag)
    {
        if (tag is not ("accounts" or "settings" or "welcome" or "priority") && state.EnabledProviders.All(p => p.Id != tag))
        {
            if (UsageProvider.Find(tag) is null) return;
            // A provider that isn't in the sidebar still opens (e.g. from --page), like the phone apps.
        }
        Select(tag);
        if (tag == CurrentTag && current is not null) return;
        current?.Detach();
        current = tag switch
        {
            "accounts" => new AccountsPage(state, this),
            "settings" => new SettingsPage(state, this),
            "priority" => new PriorityPage(state, this),
            "welcome" => new WelcomePage(state, this),
            _ => new DashboardPage(state, this, UsageProvider.Resolve(tag)),
        };
        split.SetContent(current.Page);
        if (tag != "welcome" && state.Settings.Current.SelectedProvider != tag)
            state.Settings.Update(s => s with { SelectedProvider = tag });
    }

    /// <summary>The What's new page while it's open, in place of the split view.</summary>
    public WhatsNewView? WhatsNewPage { get; private set; }

    /// <summary>At launch: opens What's new for someone who used the app before this release, once.</summary>
    public void ShowWhatsNewIfDue()
    {
        var (show, kept) = WhatsNew.AtLaunch(state.Settings.Current, state.SignedIn.Count);
        if (show) ShowWhatsNew();
        else if (kept.WhatsNewSeen != state.Settings.Current.WhatsNewSeen)
            state.Settings.Update(s => s with { WhatsNewSeen = kept.WhatsNewSeen });
    }

    /// <summary>Opens What's new over the whole window (also from Settings → About).</summary>
    public void ShowWhatsNew()
    {
        if (WhatsNewPage is not null) return;
        WhatsNewPage = new WhatsNewView(CloseWhatsNew);
        toasts.SetChild(WhatsNewPage.View);
        WhatsNewPage.Continue.GrabFocus();
    }

    /// <summary>Continue: back to the app, and the page doesn't open on its own again for this release.</summary>
    public void CloseWhatsNew()
    {
        if (WhatsNewPage is null) return;
        WhatsNewPage = null;
        toasts.SetChild(split);
        state.Settings.Update(s => s with { WhatsNewSeen = WhatsNew.Release });
    }

    /// <summary>Builds the current page again, e.g. after settings were imported.</summary>
    public void Reload()
    {
        var tag = CurrentTag;
        current?.Detach();
        current = null;
        Navigate(tag);
    }

    /// <summary>Shows the saved page (or the first enabled provider).</summary>
    public void ShowInitialPage(string? requested)
    {
        if (requested is null && !state.Settings.Current.OnboardingDone && state.SignedIn.Count == 0)
        {
            Navigate("welcome");
            return;
        }
        var target = requested ?? state.Settings.Current.SelectedProvider;
        if (target is "accounts" or "settings" or "welcome" || (target == "priority" && ShowsPriority))
        {
            Navigate(target);
            return;
        }
        if (requested is not null && UsageProvider.Find(requested) is not null)
        {
            Navigate(requested);
            return;
        }
        Navigate(UsageProvider.VisibleSelection(UsageProvider.Resolve(target), state.EnabledProviders).Id);
    }

    /// <summary>For the compact screenshots: show the sidebar or the content pane when collapsed.</summary>
    public void ShowContent(bool content) => split.SetShowContent(content);
}
