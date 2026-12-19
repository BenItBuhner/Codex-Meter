using CodexMeter.App.Assets;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Widgets;

namespace CodexMeter.Linux.Views;

public sealed class PriorityPage : IPage
{
    private readonly AppState state;
    private readonly Adw.PreferencesPage preferences;
    private readonly Gtk.ScrolledWindow scroller;
    private readonly Action<UsageProvider> onChanged;
    private readonly Action onProviders;
    private readonly Action onService;
    private readonly Action? onUpdate;
    private readonly MainWindow window;
    private readonly List<Adw.PreferencesGroup> groups = [];
    private readonly uint timer;
    private readonly Gtk.MenuButton addMeter = Gtk.MenuButton.New();
    private readonly Gtk.Popover meterMenu = Gtk.Popover.New();

    public PriorityPage(AppState state, MainWindow window)
    {
        this.state = state;
        this.window = window;
        preferences = Adw.PreferencesPage.New();
        preferences.SetName("PriorityPage");
        var view = Adw.ToolbarView.New();
        var header = Adw.HeaderBar.New();
        addMeter.SetIconName("list-add-symbolic");
        addMeter.SetTooltipText(PriorityMeters.AddLabel);
        addMeter.SetName("PriorityAddMeter");
        meterMenu.SetName("PriorityMeterMenu");
        addMeter.SetPopover(meterMenu);
        header.PackEnd(addMeter);
        view.AddTopBar(header);
        view.SetContent(preferences);
        Page = Adw.NavigationPage.New(view, "Priority");
        Page.SetTag("priority");
        scroller = AccountsPage.FindScroller(preferences) ?? Gtk.ScrolledWindow.New();
        onChanged = _ => Render();
        onProviders = Render;
        state.ProviderChanged += onChanged;
        state.ProvidersChanged += onProviders;
        onService = () => GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () => { Render(); return false; });
        state.ServiceChanged += onService;
        timer = GLib.Functions.TimeoutAddSeconds(GLib.Constants.PRIORITY_DEFAULT, 30, () => { Render(); return true; });
        if (state.Updater is { } updater)
        {
            onUpdate = Render;
            updater.Changed += onUpdate;
        }
        Render();
        _ = state.RefreshAllAsync(force: false);
        _ = state.RefreshServiceAsync(foreground: true);
    }

    public string Tag => "priority";
    public Adw.NavigationPage Page { get; }
    public Gtk.ScrolledWindow Scroller => scroller;

    public void Detach()
    {
        state.ProviderChanged -= onChanged;
        state.ProvidersChanged -= onProviders;
        state.ServiceChanged -= onService;
        GLib.Functions.SourceRemove(timer);
        if (state.Updater is { } updater && onUpdate is not null) updater.Changed -= onUpdate;
    }

    private void UpdateCard()
    {
        if (state.Updater is not { CardTitle: { } title } updater) return;
        var group = Adw.PreferencesGroup.New();
        group.SetName("PriorityUpdate");
        var row = Adw.ActionRow.New();
        row.SetUseMarkup(false);
        row.SetTitle(title);
        row.SetSubtitle(updater.CardDetail);
        row.AddPrefix(Gtk.Image.NewFromIconName("software-update-available-symbolic"));
        var review = Gtk.Button.NewWithLabel("Review Update");
        review.AddCssClass("suggested-action");
        review.SetValign(Gtk.Align.Center);
        review.SetName("PriorityUpdateButton");
        review.OnClicked += (_, _) => window.OpenUpdates();
        row.AddSuffix(review);
        row.SetActivatableWidget(review);
        group.Add(row);
        Add(group);
    }

    private void Render()
    {
        foreach (var group in groups) preferences.Remove(group);
        groups.Clear();
        var report = state.Priority(DateTimeOffset.UtcNow);
        var top = Adw.PreferencesGroup.New();
        top.SetTitle("Priority");
        top.SetDescription(report.Headline);
        top.SetName("PriorityHeadline");
        Add(top);
        UpdateCard();
        if (!meterMenu.GetVisible()) FillMeterMenu();
        Meters(report);
        Section(BurnAll.Title, report.Burn, "PriorityBurn");
        Section("Service status", report.Service, "PriorityService");
        Section("Running slow", report.Slow, "PrioritySlow", PriorityReport.SlowNote);
        Section("Limits to watch", report.Watch, "PriorityWatch");
        Section("Used up", report.UsedUp, "PriorityUsedUp");
        Section("Coming up", report.ComingUp, "PriorityComingUp");
        Section("New models", report.NewModels, "PriorityNewModels", ModelDiscovery.Note(report.NewModels));
    }

    private void Add(Adw.PreferencesGroup group)
    {
        preferences.Add(group);
        groups.Add(group);
    }

    /// <summary>The Add meter menu: every meter signed-in providers report, ticked while it is pinned.</summary>
    private void FillMeterMenu()
    {
        var list = Gtk.Box.New(Gtk.Orientation.Vertical, 2);
        list.SetMarginTop(6);
        list.SetMarginBottom(6);
        list.SetMarginStart(6);
        list.SetMarginEnd(6);
        var carousel = Gtk.CheckButton.NewWithLabel(PriorityMeters.CarouselLabel);
        carousel.SetName("PriorityPinnedCarousel");
        carousel.SetActive(state.Settings.Current.PriorityPinnedCarousel);
        carousel.OnToggled += (button, _) =>
        {
            state.SetPriorityPinnedCarousel(button.GetActive());
            Render();
        };
        list.Append(carousel);
        list.Append(Gtk.Separator.New(Gtk.Orientation.Horizontal));
        var choices = state.PriorityMeterChoices();
        if (choices.Count == 0) list.Append(Cards.Label(PriorityMeters.NoMetersLine, "caption", "dim-label"));
        foreach (var choice in choices)
        {
            var check = Gtk.CheckButton.NewWithLabel(choice.Title);
            check.SetName("MeterChoice_" + choice.Id);
            check.SetActive(choice.Pinned);
            check.OnToggled += (button, _) =>
            {
                state.SetPriorityMeters(PriorityMeters.SetPinned(state.Settings.Current.PriorityMeters, choice.Id, button.GetActive()));
                Render();
            };
            list.Append(check);
        }
        meterMenu.SetChild(list);
    }

    /// <summary>
    /// Pinned meters under one Pinned header: a row of narrow tiles that scrolls sideways (the default), or the
    /// usage cards each provider's own page draws. The first card of a meter carries its menu in the corner.
    /// </summary>
    private void Meters(PriorityReport report)
    {
        if (report.Meters.Count == 0) return;
        var group = Adw.PreferencesGroup.New();
        group.SetTitle(PriorityMeters.Title);
        group.SetName("PriorityMeters");
        var shown = report.Meters.Select(i => i.MeterId).OfType<string>().Distinct().ToList();
        if (state.Settings.Current.PriorityPinnedCarousel && report.Meters.Count > 1)
        {
            group.Add(Shelf(report.Meters, shown));
            Add(group);
            return;
        }
        var settings = state.Settings.Current;
        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, settings.ShowPace, settings.PaceSensitivity);
        var flow = Cards.Flow("PriorityMeterCards");
        foreach (var run in PriorityMeters.Runs(report.Meters))
        {
            var entry = state[run.Provider];
            if (entry.Usage is not { } usage) continue;
            foreach (var id in run.MeterIds)
            {
                var key = PriorityMeters.MeterKey(id);
                Gtk.Widget? menu = MeterMenu(id, shown);
                foreach (var meter in MeterCards.For(usage, key))
                {
                    var card = Cards.Meter(meter, usage.FetchedAt, options, MeterCards.History(entry.History, key), $"PriorityMeter_{id}_{meter.Id}");
                    if (menu is null)
                    {
                        Cards.AddToFlow(flow, card);
                        continue;
                    }
                    var host = Gtk.Overlay.New();
                    host.SetChild(card);
                    host.AddOverlay(menu);
                    menu = null;
                    Cards.AddToFlow(flow, card, host);
                }
            }
        }
        group.Add(flow);
        Add(group);
    }

    /// <summary>The shelf: narrow tiles side by side in a row that scrolls sideways.</summary>
    private Gtk.ScrolledWindow Shelf(IReadOnlyList<PriorityItem> items, List<string> shown)
    {
        var row = Gtk.Box.New(Gtk.Orientation.Horizontal, 12);
        row.SetMarginBottom(10);
        foreach (var item in items)
        {
            var tile = Tile(item);
            if (item.MeterId is { } id)
            {
                var host = Gtk.Overlay.New();
                host.SetChild(tile);
                host.AddOverlay(MeterMenu(id, shown));
                row.Append(host);
            }
            else
            {
                row.Append(tile);
            }
        }
        var scroller = Gtk.ScrolledWindow.New();
        scroller.SetName("PriorityShelf");
        scroller.SetPolicy(Gtk.PolicyType.Automatic, Gtk.PolicyType.Never);
        scroller.SetPropagateNaturalHeight(true);
        scroller.SetChild(row);
        return scroller;
    }

    /// <summary>One tile: the provider, the limit, what is left, a bar, and when it resets or that it is in surplus.</summary>
    private Gtk.Widget Tile(PriorityItem item)
    {
        var dot = item.Title.IndexOf(" · ", StringComparison.Ordinal);
        var provider = dot > 0 ? item.Title[..dot] : item.Title;
        var meter = dot > 0 ? item.Title[(dot + 3)..] : "";
        var left = item.RemainingPercent ?? 0;
        var stack = Gtk.Box.New(Gtk.Orientation.Vertical, 2);
        stack.SetMarginTop(14);
        stack.SetMarginBottom(14);
        stack.SetMarginStart(14);
        stack.SetMarginEnd(14);
        var top = Gtk.Box.New(Gtk.Orientation.Horizontal, 8);
        top.Append(ProviderIcons.Create(item.Provider.Id, 20));
        top.Append(Line(provider, "heading"));
        stack.Append(top);
        stack.Append(Line(meter, "caption", "dim-label"));
        var figure = Gtk.Box.New(Gtk.Orientation.Horizontal, 4);
        figure.SetMarginTop(16);
        figure.Append(Line($"{left}%", "title-1"));
        var unit = Line("left", "dim-label");
        unit.SetValign(Gtk.Align.End);
        unit.SetMarginBottom(4);
        figure.Append(unit);
        stack.Append(figure);
        var bar = Gtk.ProgressBar.New();
        bar.SetFraction(left / 100.0);
        bar.AddCssClass(item.Surplus is null ? Cards.LevelClass(Cards.Level(left)) : "burn-surplus");
        bar.SetMarginTop(4);
        bar.SetMarginBottom(6);
        stack.Append(bar);
        if (item.Surplus is { } surplus)
        {
            stack.Append(Line(BurnAll.Label, "caption-heading", "success"));
            stack.Append(Line(BurnAll.UnusedText(surplus), "caption", "dim-label"));
        }
        else
        {
            var at = item.Detail.IndexOf(" · ", StringComparison.Ordinal);
            stack.Append(Line(at > 0 ? item.Detail[(at + 3)..] : item.Detail, "caption", "dim-label"));
        }
        var button = Gtk.Button.New();
        button.SetChild(stack);
        button.AddCssClass("card");
        button.AddCssClass("pinned-tile");
        button.SetName("PriorityTile_" + (item.MeterId ?? item.Title));
        button.SetSizeRequest(200, 176);
        button.SetTooltipText($"{item.Title}: {left}% left");
        button.OnClicked += (_, _) => window.Navigate(item.Provider.Id);
        return button;
    }

    private static Gtk.Label Line(string text, params string[] classes)
    {
        var label = Cards.Label(text, classes);
        label.SetWrap(false);
        label.SetEllipsize(Pango.EllipsizeMode.End);
        label.SetMaxWidthChars(16);
        return label;
    }

    private Gtk.MenuButton MeterMenu(string id, List<string> shown)
    {
        var more = Gtk.MenuButton.New();
        more.SetIconName("view-more-symbolic");
        more.SetTooltipText("Meter options");
        more.SetName("MeterOptions_" + id);
        more.AddCssClass("flat");
        more.SetHalign(Gtk.Align.End);
        more.SetValign(Gtk.Align.Start);
        more.SetMarginTop(6);
        more.SetMarginEnd(6);
        var popover = Gtk.Popover.New();
        var list = Gtk.Box.New(Gtk.Orientation.Vertical, 2);
        void Add(string text, string name, bool enabled, Func<List<string>> change)
        {
            var button = Gtk.Button.NewWithLabel(text);
            button.SetName(name + "_" + id);
            button.AddCssClass("flat");
            button.SetSensitive(enabled);
            if (button.GetChild() is Gtk.Label label) label.SetXalign(0);
            button.OnClicked += (_, _) =>
            {
                popover.Popdown();
                GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () =>
                {
                    state.SetPriorityMeters(change());
                    Render();
                    return false;
                });
            };
            list.Append(button);
        }
        var saved = state.Settings.Current.PriorityMeters;
        var index = shown.IndexOf(id);
        if (shown.Count > 1)
        {
            Add("Move up", "MeterUp", index > 0, () => PriorityMeters.Move(saved, shown, id, -1));
            Add("Move down", "MeterDown", index < shown.Count - 1, () => PriorityMeters.Move(saved, shown, id, 1));
        }
        Add("Remove from Priority", "MeterRemove", true, () => PriorityMeters.SetPinned(saved, id, false));
        popover.SetChild(list);
        more.SetPopover(popover);
        return more;
    }

    private void Section(string title, IReadOnlyList<PriorityItem> items, string name, string? note = null)
    {
        if (items.Count == 0) return;
        var group = Adw.PreferencesGroup.New();
        group.SetTitle(title);
        group.SetName(name);
        if (note is not null) group.SetDescription(note);
        foreach (var item in items)
        {
            var row = Adw.ActionRow.New();
            row.SetUseMarkup(false);
            row.SetTitle(item.Title);
            row.SetSubtitle(item.Detail);
            var mark = ProviderIcons.Create(item.Provider.Id, 20);
            mark.SetMarginEnd(4);
            row.AddPrefix(mark);
            if (item.RemainingPercent is { } left && left > 0)
            {
                var value = Cards.Label($"{left}%", "caption", Cards.LevelClass(Cards.Level(left)));
                value.SetWrap(false);
                value.SetValign(Gtk.Align.Center);
                row.AddSuffix(value);
            }
            if (item.Link is { } link && Uri.TryCreate(link, UriKind.Absolute, out var uri))
            {
                var open = Gtk.Button.NewFromIconName("adw-external-link-symbolic");
                open.SetTooltipText("Open status page");
                open.AddCssClass("flat");
                open.SetValign(Gtk.Align.Center);
                open.OnClicked += (_, _) => _ = Browser.OpenAsync(uri);
                row.AddSuffix(open);
            }
            group.Add(row);
        }
        Add(group);
    }
}
