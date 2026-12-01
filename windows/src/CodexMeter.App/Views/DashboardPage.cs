using CodexMeter.App.Assets;
using CodexMeter.App.Controls;
using CodexMeter.App.Services;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Models;
using CodexMeter.Core.Parsing;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Automation.Peers;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Windows.System;

namespace CodexMeter.App.Views;

/// <summary>
/// One provider's usage, like the phone apps' dashboard: a card per window and limit, credits,
/// the usage history chart and Codex reset credits, in the order chosen in Edit dashboard.
/// </summary>
public sealed class DashboardPage : PageBase
{
    private readonly UsageProvider provider;
    private readonly Border iconHost = new() { Width = 40, Height = 40, VerticalAlignment = VerticalAlignment.Center };
    private readonly TextBlock title = Cards.Text("", "TitleTextBlockStyle", wrap: false);
    private readonly TextBlock planText = Cards.Text("", "CaptionTextBlockStyle", wrap: false);
    private readonly Border planBadge;
    private readonly TextBlock subtitle = Cards.Text("", "CaptionSecondaryTextStyle", wrap: false);
    private readonly ProgressRing refreshing = new() { Width = 18, Height = 18, IsActive = false, VerticalAlignment = VerticalAlignment.Center };
    private readonly AppBarButton refreshButton;
    private readonly AppBarButton editButton;
    private readonly InfoBar status = new() { IsClosable = true, IsOpen = false, Margin = new Thickness(0, 8, 0, 4) };
    private readonly InfoBar service = new() { IsClosable = false, IsOpen = false, Margin = new Thickness(0, 8, 0, 4) };
    private readonly StackPanel signedOutPanel = new() { Spacing = 12, HorizontalAlignment = HorizontalAlignment.Center, MaxWidth = 460 };
    private readonly Border signedOutCard;
    private readonly CardPanel cards = new() { MinColumnWidth = 300, Spacing = 12, Margin = new Thickness(0, 8, 0, 0) };
    private DispatcherTimer? ticker;
    private string? transientMessage;
    private InfoBarSeverity transientSeverity;
    private (ProviderHistory History, IReadOnlyList<string> Overrides, bool Clock, AppTheme Theme, HistoryCard Card)? historyCard;

    public DashboardPage(UsageProvider provider) : base(1240)
    {
        this.provider = provider;
        Body.Spacing = 0;

        planBadge = new Border
        {
            CornerRadius = new CornerRadius(10),
            Padding = new Thickness(8, 1, 8, 3),
            VerticalAlignment = VerticalAlignment.Center,
            Visibility = Visibility.Collapsed,
            Child = planText,
        };
        planText.FontWeight = Microsoft.UI.Text.FontWeights.SemiBold;
        AutomationProperties.SetAutomationId(planText, "PlanBadge");
        AutomationProperties.SetAutomationId(title, "DashboardTitle");
        AutomationProperties.SetHeadingLevel(title, AutomationHeadingLevel.Level1);
        AutomationProperties.SetAutomationId(subtitle, "DashboardSubtitle");
        AutomationProperties.SetAutomationId(status, "StatusBar");
        AutomationProperties.SetAutomationId(service, "ServiceStatusBar");

        refreshButton = new AppBarButton { Label = "Refresh", Icon = new SymbolIcon(Symbol.Refresh) };
        refreshButton.KeyboardAccelerators.Add(new KeyboardAccelerator { Key = VirtualKey.F5 });
        AutomationProperties.SetAutomationId(refreshButton, "RefreshButton");
        ToolTipService.SetToolTip(refreshButton, "Refresh (F5)");
        refreshButton.Click += async (_, _) =>
        {
            transientMessage = null;
            await State.RefreshAsync(provider, force: true);
        };
        editButton = new AppBarButton { Label = "Edit dashboard", Icon = new FontIcon { Glyph = "" } };
        AutomationProperties.SetAutomationId(editButton, "EditDashboardButton");
        ToolTipService.SetToolTip(editButton, "Choose and reorder the cards on this page");
        editButton.Click += async (_, _) => await EditDashboardDialog.ShowAsync(provider, XamlRoot);

        var commands = new CommandBar
        {
            DefaultLabelPosition = CommandBarDefaultLabelPosition.Right,
            Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent),
            IsDynamicOverflowEnabled = true,
            VerticalAlignment = VerticalAlignment.Center,
            OverflowButtonVisibility = CommandBarOverflowButtonVisibility.Auto,
        };
        commands.PrimaryCommands.Add(refreshButton);
        commands.PrimaryCommands.Add(editButton);

        var header = new Grid { ColumnSpacing = 14 };
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        header.Children.Add(iconHost);
        var titles = new StackPanel { Spacing = 2, VerticalAlignment = VerticalAlignment.Center };
        var titleRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10 };
        titleRow.Children.Add(title);
        titleRow.Children.Add(planBadge);
        titles.Children.Add(titleRow);
        titles.Children.Add(subtitle);
        Grid.SetColumn(titles, 1);
        header.Children.Add(titles);
        Grid.SetColumn(refreshing, 2);
        header.Children.Add(refreshing);
        Grid.SetColumn(commands, 3);
        header.Children.Add(commands);
        Body.Children.Add(header);
        Body.Children.Add(status);
        Body.Children.Add(service);

        signedOutCard = Cards.Card(signedOutPanel);
        signedOutCard.Padding = new Thickness(36);
        signedOutCard.Margin = new Thickness(0, 12, 0, 0);
        Body.Children.Add(signedOutCard);
        Body.Children.Add(cards);
    }

    public UsageProvider Provider => provider;

    protected override void Attach()
    {
        State.ProviderChanged += OnProviderChanged;
        State.Settings.Changed += OnSettingsChanged;
        State.ServiceChanged += OnServiceChanged;
        ticker = new DispatcherTimer { Interval = TimeSpan.FromSeconds(30) };
        ticker.Tick += (_, _) => Render();
        ticker.Start();
        Render();
        _ = State.RefreshAsync(provider, force: false);
        _ = State.RefreshServiceAsync(foreground: true);
    }

    protected override void Detach()
    {
        State.ProviderChanged -= OnProviderChanged;
        State.Settings.Changed -= OnSettingsChanged;
        State.ServiceChanged -= OnServiceChanged;
        ticker?.Stop();
        ticker = null;
    }

    private void OnProviderChanged(UsageProvider changed)
    {
        if (changed == provider) Render();
    }

    private void OnSettingsChanged(object? sender, AppSettings settings) => Render();

    private void OnServiceChanged() => DispatcherQueue.TryEnqueue(Render);

    private void ShowMessage(string message, InfoBarSeverity severity)
    {
        transientMessage = message;
        transientSeverity = severity;
        Render();
    }

    private void Render()
    {
        var entry = State[provider];
        var settings = State.Settings.Current;
        var usage = entry.Usage;
        var now = DateTimeOffset.UtcNow;

        if (iconHost.Child is null) iconHost.Child = ProviderIcons.Create(provider.Id, 32);
        title.Text = provider.DisplayName;
        var plan = usage is null ? "" : provider == UsageProvider.Codex ? UsageFormat.PlanLabel(usage.PlanType) : usage.PlanType;
        planText.Text = plan;
        planBadge.Background = Cards.Brush("AccentFillColorDefaultBrush");
        planText.Foreground = Cards.Brush("TextOnAccentFillColorPrimaryBrush");
        planBadge.Visibility = plan.Length > 0 && entry.SignedIn ? Visibility.Visible : Visibility.Collapsed;
        refreshing.IsActive = entry.Refreshing;
        refreshButton.IsEnabled = entry.SignedIn && !entry.Refreshing;
        editButton.Visibility = entry.SignedIn ? Visibility.Visible : Visibility.Collapsed;

        var parts = new List<string>();
        if (entry.SignedIn)
        {
            if (entry.Account!.Email.Length > 0) parts.Add(entry.Account.Email);
            parts.Add(entry.Refreshing && usage is null ? "Loading usage…" : UsageFormat.Updated(usage?.FetchedAt, now));
        }
        else parts.Add("Not connected");
        subtitle.Text = string.Join("  ·  ", parts);

        RenderStatus(entry);
        RenderService(entry, now);
        signedOutCard.Visibility = entry.SignedIn ? Visibility.Collapsed : Visibility.Visible;
        if (!entry.SignedIn) RenderSignedOut(entry);

        cards.Children.Clear();
        if (!entry.SignedIn || usage is null) return;

        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, settings.ShowPace, settings.PaceSensitivity);
        void AddMeter(string name, UsageWindow? window, string id, bool reached = false, UsageHistory? history = null, bool paused = false)
        {
            if (window is null) return;
            cards.Children.Add(Cards.Meter(name, Cards.Glyph(window.WindowSeconds), window, usage.FetchedAt, options, reached, id,
                history?.UsageStart(window, usage.FetchedAt), paused));
        }

        foreach (var key in State.VisibleSections(provider))
        {
            switch (key)
            {
                case DashboardSections.FiveHour:
                    AddMeter(provider.MeterTitle(usage.FiveHour is { } five ? UsageFormat.WindowName(five.WindowSeconds) : "5-hour"), usage.FiveHour, "Meter_fiveHour", history: entry.History.FiveHour);
                    if (usage.FiveHour is null && DashboardSections.PausedShortWindow(usage, key) is { } pausedFive)
                        AddMeter(provider.MeterTitle("5-hour"), pausedFive, "Meter_fiveHour", paused: true);
                    if (provider == UsageProvider.ClaudeCode && usage.FiveHour is null && usage.Weekly is not null)
                    {
                        cards.Children.Add(Cards.Text(ClaudeUsageParser.NoSessionLimitNote, "CaptionSecondaryTextStyle"));
                    }
                    break;
                case DashboardSections.Weekly:
                    AddMeter(provider.MeterTitle("Weekly"), usage.Weekly, "Meter_weekly", history: entry.History.Weekly);
                    break;
                case DashboardSections.Monthly:
                    AddMeter(provider.MeterTitle("Monthly"), usage.Monthly, "Meter_monthly", history: entry.History.Monthly);
                    break;
                case DashboardSections.SpendControl when usage.SpendControlLimit is { } spend:
                    AddMeter("Monthly credit limit", new UsageWindow(spend.UsedPercent, 2_592_000, spend.ResetAfterSeconds, spend.ResetAt),
                        "Meter_spendControl", usage.SpendControl!.Reached);
                    break;
                case DashboardSections.UsageCredits when usage.UsageCredits is { } credits:
                    cards.Children.Add(PurchasedCreditsCard(credits));
                    break;
                case DashboardSections.UsageHistory:
                    cards.Children.Add(History(entry, settings).Root);
                    break;
                case DashboardSections.ResetCredits:
                    cards.Children.Add(ResetCreditsCard(entry.Cache, usage.ResetCreditsAvailable ?? 0));
                    break;
                case DashboardSections.ValueEstimate when PlanPricing.ForProvider(provider.Id, usage) is { } pricing:
                    cards.Children.Add(ValueCard(pricing, usage));
                    break;
                default:
                    if (!DashboardSections.IsLimitKey(key)) break;
                    foreach (var limit in usage.AdditionalLimits.Where(l => DashboardSections.LimitKey(l) == key))
                    {
                        var pausedShort = DashboardSections.PausedShortWindow(usage, key);
                        if (pausedShort is not null)
                            AddMeter($"{limit.DisplayName} · 5-hour", pausedShort, "Meter_" + limit.Id + "_paused", paused: true);
                        var both = limit.Primary is not null && limit.Secondary is not null;
                        // Next to a paused 5-hour card, the other window names its cadence too.
                        var namedPrimary = limit.Primary is not null && (both || pausedShort is not null);
                        AddMeter(namedPrimary ? $"{limit.DisplayName} · {UsageFormat.WindowName(limit.Primary!.WindowSeconds)}" : limit.DisplayName,
                            limit.Primary, "Meter_" + limit.Id + "_primary", limit.LimitReached);
                        AddMeter(both ? $"{limit.DisplayName} · {UsageFormat.WindowName(limit.Secondary!.WindowSeconds)}" : limit.DisplayName,
                            limit.Secondary, "Meter_" + limit.Id + "_secondary", limit.LimitReached);
                    }
                    break;
            }
        }
        if (provider == UsageProvider.OpencodeFree) cards.Children.Add(OpenCodeFreeCard(settings.ResetDisplay, settings.Use24HourClock));
    }

    /// <summary>OpenCode Free has no meter: only when its daily limit resets (<see cref="OpenCodeFree"/>).</summary>
    private static Border OpenCodeFreeCard(ResetDisplayMode mode, bool use24Hour)
    {
        var now = DateTimeOffset.UtcNow;
        var panel = new StackPanel { Spacing = 6 };
        panel.Children.Add(Cards.Header("\uE823", OpenCodeFree.CardTitle));
        var figure = Cards.Text(UsageFormat.ResetText(OpenCodeFree.NextReset(now),
            mode == ResetDisplayMode.Relative ? ResetDisplayMode.Both : mode, now, use24Hour), "SubtitleTextBlockStyle");
        figure.Margin = new Thickness(0, 4, 0, 0);
        panel.Children.Add(figure);
        panel.Children.Add(Cards.Text(OpenCodeFree.Explanation, "SecondaryTextStyle"));
        var card = Cards.Card(panel, "OpenCodeFreeCard");
        AutomationProperties.SetName(card, OpenCodeFree.CardTitle);
        return card;
    }

    /// <summary>The chart keeps its selected window and hover while nothing it shows has changed.</summary>
    private HistoryCard History(ProviderEntry entry, AppSettings settings)
    {
        if (historyCard is { } cached && ReferenceEquals(cached.History, entry.History) && ReferenceEquals(cached.Overrides, settings.HistoryOverrides)
            && cached.Clock == settings.Use24HourClock && cached.Theme == settings.Theme)
        {
            if (cached.Card.Root.Parent is Panel parent) parent.Children.Remove(cached.Card.Root);
            return cached.Card;
        }
        var card = new HistoryCard(entry.History, settings.HistoryOverrides, settings.Use24HourClock,
            (key, on) => State.Settings.Update(s => s with { HistoryOverrides = HistorySections.SetVisible(s.HistoryOverrides, key, on) }),
            () => _ = ConfirmClearHistoryAsync());
        historyCard = (entry.History, settings.HistoryOverrides, settings.Use24HourClock, settings.Theme, card);
        return card;
    }

    private async Task ConfirmClearHistoryAsync()
    {
        var dialog = SignInFlow.Dialog(XamlRoot, $"Clear {provider.DisplayName} history?",
            Cards.Text("The chart starts over from the next refresh. Your current usage isn't affected.", "BodyTextBlockStyle"), "ClearHistoryDialog");
        dialog.PrimaryButtonText = "Clear history";
        dialog.DefaultButton = ContentDialogButton.Close;
        if (await dialog.ShowAsync() == ContentDialogResult.Primary) await State.ClearHistoryAsync(provider);
    }

    private void RenderSignedOut(ProviderEntry entry)
    {
        signedOutPanel.Children.Clear();
        signedOutPanel.Children.Add(new Border { Width = 56, Height = 56, HorizontalAlignment = HorizontalAlignment.Center, Child = ProviderIcons.Create(provider.Id, 48) });
        var heading = Cards.Text($"Connect your {provider.AccountName} account", "SubtitleTextBlockStyle");
        heading.TextAlignment = TextAlignment.Center;
        signedOutPanel.Children.Add(heading);
        var body = Cards.Text($"See your {provider.DisplayName} limits here: {provider.Meters.ToLowerInvariant()}. Codex Meter reads the same usage {provider.VendorName} shows you.", "SecondaryTextStyle");
        body.TextAlignment = TextAlignment.Center;
        signedOutPanel.Children.Add(body);
        var button = new Button
        {
            Content = entry.SigningIn ? "Signing in…" : provider.SignInLabel,
            Style = Cards.Style("AccentButtonStyle"),
            HorizontalAlignment = HorizontalAlignment.Center,
            Padding = new Thickness(20, 6, 20, 7),
            IsEnabled = !entry.SigningIn,
        };
        AutomationProperties.SetAutomationId(button, "SignInButton");
        button.Click += async (_, _) =>
        {
            var error = await SignInFlow.RunAsync(provider, XamlRoot);
            if (error is not null) ShowMessage(error, InfoBarSeverity.Error);
        };
        signedOutPanel.Children.Add(button);
        var hint = Cards.Text(provider.SignInSummary, "CaptionSecondaryTextStyle");
        hint.TextAlignment = TextAlignment.Center;
        signedOutPanel.Children.Add(hint);
    }

    private void RenderStatus(ProviderEntry entry)
    {
        void Show(string heading, string message, InfoBarSeverity severity)
        {
            status.Title = heading;
            status.Message = message;
            status.Severity = severity;
            status.IsOpen = true;
        }

        if (transientMessage is not null)
        {
            Show(transientSeverity == InfoBarSeverity.Success ? "Done" : "Something went wrong", transientMessage, transientSeverity);
            return;
        }
        if (entry.SigningIn)
        {
            Show("Signing in", $"Finish signing in with {provider.AccountName}.", InfoBarSeverity.Informational);
            return;
        }
        if (entry.HasError)
        {
            Show(entry.Usage is null ? "Couldn't load usage" : "Showing the last update", entry.Cache!.LastError!,
                entry.Usage is null ? InfoBarSeverity.Error : InfoBarSeverity.Warning);
            return;
        }
        if (entry.Usage is { LimitReached: true })
        {
            Show("Limit reached", entry.Usage.NextReset(DateTimeOffset.UtcNow) is { } reset
                ? $"{provider.DisplayName} usage is paused until a window resets ({UsageFormat.Relative(reset, DateTimeOffset.UtcNow)})."
                : $"{provider.DisplayName} usage is paused until a window resets.", InfoBarSeverity.Warning);
            return;
        }
        status.IsOpen = false;
    }

    /// <summary>An official outage or maintenance on a component this service depends on.</summary>
    private void RenderService(ProviderEntry entry, DateTimeOffset now)
    {
        if (!entry.SignedIn || State.ServiceStatus(provider, now) is not { ShouldShowCard: true } report)
        {
            service.IsOpen = false;
            return;
        }
        service.Title = report.Headline(provider.DisplayName);
        service.Message = report.Detail;
        service.Severity = report.State is ServiceState.MajorOutage or ServiceState.PartialOutage ? InfoBarSeverity.Error
            : report.State == ServiceState.Maintenance ? InfoBarSeverity.Informational : InfoBarSeverity.Warning;
        var link = report.Issues.Select(i => i.Link).FirstOrDefault(l => l.StartsWith("https://", StringComparison.Ordinal)) ?? report.PageUrl;
        service.ActionButton = Uri.TryCreate(link, UriKind.Absolute, out var uri)
            ? new HyperlinkButton { Content = "Status page", NavigateUri = uri }
            : null;
        service.IsOpen = true;
    }

    private Border ResetCreditsCard(ProviderCacheEntry? cache, int fallbackCount)
    {
        var model = Core.Models.ResetCreditsCard.For(provider, cache, fallbackCount, State.Settings.Current, DateTimeOffset.UtcNow);
        var panel = new StackPanel { Spacing = 6 };
        panel.Children.Add(Cards.Header("\uE777", "Reset credits"));
        var countText = Cards.Text(model.Count, "SubtitleTextBlockStyle");
        countText.Margin = new Thickness(0, 4, 0, 0);
        AutomationProperties.SetAutomationId(countText, "ResetCreditCount");
        panel.Children.Add(countText);
        panel.Children.Add(Cards.Text(model.Description, "SecondaryTextStyle"));
        foreach (var line in model.Lines) panel.Children.Add(Cards.Text(line, "CaptionSecondaryTextStyle"));
        if (model.AutoUse is { } auto)
            panel.Children.Add(Cards.Status(auto, "CaptionSecondaryTextStyle", "\uE945", "AccentTextFillColorPrimaryBrush"));
        if (model.Held is { } held) panel.Children.Add(Cards.Text(held, "CaptionSecondaryTextStyle"));
        var button = new Button
        {
            Content = "Use a reset",
            Style = Cards.Style("AccentButtonStyle"),
            Margin = new Thickness(0, 8, 0, 0),
            IsEnabled = model.CanUse,
        };
        AutomationProperties.SetAutomationId(button, "UseResetButton");
        button.Click += async (_, _) =>
        {
            var confirm = SignInFlow.Dialog(XamlRoot, "Use a reset now?", Cards.Text(model.ConfirmText, "BodyTextBlockStyle"), "UseResetDialog");
            confirm.PrimaryButtonText = "Use reset";
            confirm.DefaultButton = ContentDialogButton.Primary;
            if (await confirm.ShowAsync() != ContentDialogResult.Primary) return;
            button.IsEnabled = false;
            try
            {
                var result = await State.UseResetAsync(provider, model.CreditId);
                ShowMessage(result.UserMessage, result.Applied ? InfoBarSeverity.Success : InfoBarSeverity.Warning);
            }
            catch (Exception error)
            {
                ShowMessage(error.Message, InfoBarSeverity.Error);
            }
        };
        panel.Children.Add(button);
        var card = Cards.Card(panel, "ResetCreditsCard");
        AutomationProperties.SetName(card, "Reset credits");
        return card;
    }

    /// <summary>Estimated value of the plan the user is on (Codex, Claude Pro/Max/Ultra, or Cursor's own figure).</summary>
    private static Border ValueCard(PlanPricing pricing, UsageSnapshot usage)
    {
        var panel = new StackPanel { Spacing = 6 };
        panel.Children.Add(Cards.Header("\uE8C7", pricing.Reported ? "Included value" : "Estimated value"));
        var heading = Cards.Text(pricing.Title, "BodyStrongTextBlockStyle");
        heading.Margin = new Thickness(0, 4, 0, 2);
        AutomationProperties.SetAutomationId(heading, "ValuePlan");
        panel.Children.Add(heading);
        var grid = new Grid { ColumnSpacing = 12, RowSpacing = 4 };
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var rows = pricing.SummaryRows(usage);
        for (var i = 0; i < rows.Count; i++)
        {
            grid.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            var label = Cards.Text(rows[i].Label, "SecondaryTextStyle");
            var value = Cards.Text(rows[i].Value, "BodyTextBlockStyle", wrap: false);
            value.HorizontalAlignment = HorizontalAlignment.Right;
            Grid.SetRow(label, i);
            Grid.SetRow(value, i);
            Grid.SetColumn(value, 1);
            grid.Children.Add(label);
            grid.Children.Add(value);
        }
        panel.Children.Add(grid);
        panel.Children.Add(Cards.Text(pricing.Basis, "CaptionSecondaryTextStyle"));
        var card = Cards.Card(panel, "ValueEstimateCard");
        AutomationProperties.SetName(card, "Estimated value");
        return card;
    }

    private static Border PurchasedCreditsCard(UsageCredits credits)
    {
        var panel = new StackPanel { Spacing = 6 };
        panel.Children.Add(Cards.Header("", "Credits"));
        var amount = credits.Unlimited ? "Unlimited"
            : credits.NumericBalance is { } value ? UsageFormat.CreditAmount(value) + " credits"
            : credits.Balance ?? "Available";
        var figure = Cards.Text(amount, "SubtitleTextBlockStyle");
        figure.Margin = new Thickness(0, 4, 0, 0);
        panel.Children.Add(figure);
        panel.Children.Add(Cards.Text("Purchased credits keep you going after a limit is reached.", "SecondaryTextStyle"));
        var card = Cards.Card(panel, "UsageCreditsCard");
        AutomationProperties.SetName(card, "Credits");
        return card;
    }
}
