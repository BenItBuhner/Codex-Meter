using CodexMeter.App.Assets;
using CodexMeter.App.Controls;
using CodexMeter.Core.Models;
using CodexMeter.Core.Services;
using CodexMeter.Core.Updates;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace CodexMeter.App.Views;

public sealed class PriorityPage : PageBase
{
    private readonly StackPanel content = new() { Spacing = 4 };
    private readonly StackPanel update = new();
    private readonly DropDownButton addMeter = new()
    {
        Content = PriorityMeters.AddLabel,
        HorizontalAlignment = HorizontalAlignment.Left,
        Margin = new Thickness(0, 0, 0, 12),
    };
    private DispatcherTimer? ticker;

    public PriorityPage() : base(1000)
    {
        Body.Children.Add(PageTitle("Priority", "PriorityTitle"));
        AutomationProperties.SetAutomationId(addMeter, "PriorityAddMeter");
        Body.Children.Add(addMeter);
        Body.Children.Add(update);
        Body.Children.Add(content);
    }

    protected override void Attach()
    {
        State.ProviderChanged += OnChanged;
        State.ProvidersChanged += Render;
        State.ServiceChanged += OnServiceChanged;
        ticker = new DispatcherTimer { Interval = TimeSpan.FromSeconds(30) };
        ticker.Tick += (_, _) => Render();
        ticker.Start();
        if (State.Updater is { } updater) updater.Changed += RenderUpdate;
        RenderUpdate();
        Render();
        _ = State.RefreshAllAsync(force: false);
        _ = State.RefreshServiceAsync(foreground: true);
    }

    protected override void Detach()
    {
        State.ProviderChanged -= OnChanged;
        State.ProvidersChanged -= Render;
        State.ServiceChanged -= OnServiceChanged;
        ticker?.Stop();
        ticker = null;
        if (State.Updater is { } updater) updater.Changed -= RenderUpdate;
    }

    private void RenderUpdate()
    {
        update.Children.Clear();
        if (State.Updater is not { CardTitle: { } title } updater) return;
        var stack = new StackPanel { Spacing = 8 };
        stack.Children.Add(Cards.Header("\uE896", title));
        stack.Children.Add(Cards.Text(updater.CardDetail, "SecondaryTextStyle"));
        if (updater.Status is UpdateStatus.Downloading or UpdateStatus.Installing)
            stack.Children.Add(new ProgressBar { Minimum = 0, Maximum = 1, Value = updater.Progress, IsIndeterminate = updater.Status == UpdateStatus.Installing });
        var review = new Button { Content = "Review update", Style = Cards.Style("AccentButtonStyle"), Margin = new Thickness(0, 4, 0, 0) };
        AutomationProperties.SetAutomationId(review, "PriorityUpdateButton");
        review.Click += (_, _) => App.Current?.Window?.OpenUpdates();
        stack.Children.Add(review);
        var card = Cards.Card(stack, "PriorityUpdateCard");
        AutomationProperties.SetName(card, title);
        card.Margin = new Thickness(0, 0, 0, 12);
        update.Children.Add(card);
    }

    private void OnChanged(Core.Providers.UsageProvider _) => Render();

    private void OnServiceChanged() => DispatcherQueue.TryEnqueue(Render);

    private void Render()
    {
        var report = State.Priority(DateTimeOffset.UtcNow);
        content.Children.Clear();
        var headline = Cards.Text(report.Headline, "SecondaryTextStyle");
        AutomationProperties.SetAutomationId(headline, "PriorityHeadline");
        content.Children.Add(headline);
        if (addMeter.Flyout is not MenuFlyout { IsOpen: true }) FillMeterMenu();
        Meters(report);
        Section("Service status", "\uE7BA", report.Service, "PriorityService");
        if (Section("Running slow", "\uE916", report.Slow, "PrioritySlow"))
            content.Children.Add(Cards.Text(PriorityReport.SlowNote, "CaptionSecondaryTextStyle"));
        Section("Limits to watch", "", report.Watch, "PriorityWatch");
        Section("Used up", "", report.UsedUp, "PriorityUsedUp");
        Section("Coming up", "", report.ComingUp, "PriorityComingUp");
        if (Section("New models", "", report.NewModels, "PriorityNewModels"))
            content.Children.Add(Cards.Text(ModelDiscovery.Note(report.NewModels), "CaptionSecondaryTextStyle"));
    }

    /// <summary>The Add meter menu: every meter signed-in providers report, ticked while it is pinned.</summary>
    private void FillMeterMenu()
    {
        var flyout = new MenuFlyout();
        var choices = State.PriorityMeterChoices();
        if (choices.Count == 0) flyout.Items.Add(new MenuFlyoutItem { Text = PriorityMeters.NoMetersLine, IsEnabled = false });
        foreach (var choice in choices)
        {
            var toggle = new ToggleMenuFlyoutItem { Text = choice.Title, IsChecked = choice.Pinned };
            AutomationProperties.SetAutomationId(toggle, "MeterChoice_" + choice.Id);
            toggle.Click += (_, _) =>
            {
                State.SetPriorityMeters(PriorityMeters.SetPinned(State.Settings.Current.PriorityMeters, choice.Id, toggle.IsChecked));
                Render();
            };
            flyout.Items.Add(toggle);
        }
        addMeter.Flyout = flyout;
    }

    /// <summary>
    /// Pinned meters: each provider's name once, then the usage cards its own page draws for those
    /// limits. The first card of a meter carries its menu in the corner.
    /// </summary>
    private void Meters(PriorityReport report)
    {
        var runs = PriorityMeters.Runs(report.Meters);
        var shown = runs.SelectMany(r => r.MeterIds).ToList();
        var settings = State.Settings.Current;
        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, settings.ShowPace, settings.PaceSensitivity);
        foreach (var run in runs)
        {
            var entry = State[run.Provider];
            if (entry.Usage is not { } usage) continue;
            var name = SectionHeader(run.Provider.DisplayName);
            var header = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, Margin = name.Margin };
            name.Margin = new Thickness(0);
            name.VerticalAlignment = VerticalAlignment.Center;
            var icon = ProviderIcons.Create(run.Provider.Id, 16);
            icon.VerticalAlignment = VerticalAlignment.Center;
            header.Children.Add(icon);
            header.Children.Add(name);
            content.Children.Add(header);
            var panel = new CardPanel { MinColumnWidth = 300, Spacing = 12 };
            foreach (var id in run.MeterIds)
            {
                var key = PriorityMeters.MeterKey(id);
                var menu = MeterMenu(id, shown);
                foreach (var meter in MeterCards.For(usage, key))
                {
                    var card = Cards.Meter(meter, usage.FetchedAt, options, MeterCards.History(entry.History, key), $"PriorityMeter_{id}_{meter.Id}");
                    if (menu is null)
                    {
                        panel.Children.Add(card);
                        continue;
                    }
                    var host = new Grid();
                    host.Children.Add(card);
                    host.Children.Add(menu);
                    menu = null;
                    panel.Children.Add(host);
                }
            }
            content.Children.Add(panel);
        }
    }

    private Button MeterMenu(string id, List<string> shown)
    {
        var more = new Button
        {
            Content = new FontIcon { Glyph = "\uE712", FontSize = 14 },
            Padding = new Thickness(8, 6, 8, 6),
            Margin = new Thickness(0, 6, 6, 0),
            Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent),
            BorderThickness = new Thickness(0),
            HorizontalAlignment = HorizontalAlignment.Right,
            VerticalAlignment = VerticalAlignment.Top,
        };
        AutomationProperties.SetName(more, "Meter options");
        AutomationProperties.SetAutomationId(more, "MeterOptions_" + id);
        var saved = State.Settings.Current.PriorityMeters;
        var index = shown.IndexOf(id);
        var flyout = new MenuFlyout();
        void Add(string text, bool enabled, Func<List<string>> change)
        {
            var entry = new MenuFlyoutItem { Text = text, IsEnabled = enabled };
            entry.Click += (_, _) =>
            {
                State.SetPriorityMeters(change());
                Render();
            };
            flyout.Items.Add(entry);
        }
        if (shown.Count > 1)
        {
            Add("Move up", index > 0, () => PriorityMeters.Move(saved, shown, id, -1));
            Add("Move down", index < shown.Count - 1, () => PriorityMeters.Move(saved, shown, id, 1));
        }
        Add("Remove from Priority", true, () => PriorityMeters.SetPinned(saved, id, false));
        more.Flyout = flyout;
        return more;
    }

    private bool Section(string title, string glyph, IReadOnlyList<PriorityItem> items, string id)
    {
        if (items.Count == 0) return false;
        content.Children.Add(SectionHeader(title));
        var list = new StackPanel { Spacing = 10 };
        foreach (var item in items)
        {
            var row = new Grid { ColumnSpacing = 12 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            var icon = ProviderIcons.Create(item.Provider.Id, 24);
            icon.VerticalAlignment = VerticalAlignment.Center;
            row.Children.Add(icon);
            var texts = new StackPanel { Spacing = 1 };
            texts.Children.Add(Cards.Text(item.Title, "BodyStrongTextBlockStyle"));
            texts.Children.Add(Cards.Text(item.Detail, "SecondaryTextStyle"));
            if (item.Link is { } link && Uri.TryCreate(link, UriKind.Absolute, out var uri))
                texts.Children.Add(new HyperlinkButton { Content = "Open status page", NavigateUri = uri, Padding = new Thickness(0, 2, 0, 0) });
            if (item.RemainingPercent is { } left && left > 0) texts.Children.Add(Cards.Bar(left, Cards.Level(left)));
            Grid.SetColumn(texts, 1);
            row.Children.Add(texts);
            list.Children.Add(row);
        }
        var header = new StackPanel { Spacing = 10 };
        header.Children.Add(Cards.Header(glyph, title));
        header.Children.Add(list);
        var card = Cards.Card(header, id);
        AutomationProperties.SetName(card, title);
        content.Children.Add(card);
        return true;
    }
}
