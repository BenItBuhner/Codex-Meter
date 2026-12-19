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
    private readonly AccountSwitcher switcher;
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
            if (!State.IsAll(provider))
            {
                await State.RefreshAsync(provider, force: true);
                return;
            }
            foreach (var backend in State.AccountBackends(provider).Where(b => State[b].SignedIn))
                await State.RefreshAsync(backend, force: true);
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
        switcher = new AccountSwitcher(State, provider, error =>
        {
            if (error is not null) ShowMessage(error, InfoBarSeverity.Error);
            return Task.CompletedTask;
        });
        commands.PrimaryCommands.Add(switcher.Button);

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

    public AccountSwitcher Switcher => switcher;

    protected override void Attach()
    {
        State.ProviderChanged += OnProviderChanged;
        State.Settings.Changed += OnSettingsChanged;
        State.ServiceChanged += OnServiceChanged;
        State.AccountsChanged += OnAccountsChanged;
        _ = switcher.RefreshAsync();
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
        State.AccountsChanged -= OnAccountsChanged;
        ticker?.Stop();
        ticker = null;
    }

    private void OnProviderChanged(UsageProvider changed)
    {
        if (ProviderFamily.Same(changed, provider)) Render();
    }

    private void OnSettingsChanged(object? sender, AppSettings settings) => Render();

    private void OnAccountsChanged(UsageProvider changed)
    {
        if (!ProviderFamily.Same(changed, provider)) return;
        _ = switcher.RefreshAsync();
        Render();
    }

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

        var logo = State.LogoId(provider);
        if (iconHost.Child is null || !Equals(iconHost.Tag, logo))
        {
            iconHost.Child = ProviderIcons.Create(provider.Id, 32);
            iconHost.Tag = logo;
        }
        title.Text = provider.DisplayName;
        if (State.IsAll(provider))
        {
            RenderPooled(entry, settings, now);
            return;
        }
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
        if (!entry.SignedIn || usage is null)
        {
            if (State.ShowsFreeLimit(provider)) cards.Children.Add(OpenCodeFreeCard(settings.Use24HourClock));
            return;
        }

        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, settings.ShowPace, settings.PaceSensitivity);
        void AddMeter(string name, UsageWindow? window, string id, bool reached = false, UsageHistory? history = null)
        {
            if (window is null) return;
            cards.Children.Add(Cards.Meter(name, Cards.Glyph(window.WindowSeconds), window, usage.FetchedAt, options, reached, id,
                history?.UsageStart(window, usage.FetchedAt)));
        }

        void AddMeters(string key)
        {
            foreach (var meter in MeterCards.For(usage, key))
                cards.Children.Add(Cards.Meter(meter, usage.FetchedAt, options, MeterCards.History(entry.History, key)));
        }

        foreach (var key in State.VisibleSections(provider))
        {
            switch (key)
            {
                case DashboardSections.FiveHour:
                    AddMeters(key);
                    if (provider == UsageProvider.ClaudeCode && usage.FiveHour is null && usage.Weekly is not null)
                    {
                        cards.Children.Add(Cards.Text(ClaudeUsageParser.NoSessionLimitNote, "CaptionSecondaryTextStyle"));
                    }
                    break;
                case DashboardSections.Weekly:
                case DashboardSections.Monthly:
                    AddMeters(key);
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
                case DashboardSections.FreeLimit:
                    cards.Children.Add(OpenCodeFreeCard(settings.Use24HourClock));
                    break;
                default:
                    AddMeters(key);
                    break;
            }
        }
    }

    private void RenderPooled(ProviderEntry entry, AppSettings settings, DateTimeOffset now)
    {
        var busy = State.AccountBackends(provider).Any(b => State[b].Busy);
        var pool = State.Pool(provider, now);
        planBadge.Visibility = Visibility.Collapsed;
        refreshing.IsActive = busy;
        refreshButton.IsEnabled = !busy;
        editButton.Visibility = Visibility.Visible;
        subtitle.Text = $"{PooledUsage.Heading}  ·  {UsageFormat.Updated(pool.FetchedAt, now)}";
        if (transientMessage is not null) RenderStatus(entry);
        else status.IsOpen = false;
        RenderService(entry, now);
        signedOutCard.Visibility = Visibility.Collapsed;
        cards.Children.Clear();

        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, false, settings.PaceSensitivity);
        var roster = State.Roster(provider);
        var meters = State.VisiblePooledMeters(provider, pool);
        for (var index = 0; index < meters.Count; index++)
        {
            var meter = meters[index];
            var group = new StackPanel { Spacing = 8 };
            group.Children.Add(Cards.Meter(meter.Title, Cards.Glyph(meter.WindowSeconds), meter.Window(), pool.FetchedAt ?? now, options,
                meter.LimitReached, $"PooledMeter_{index}"));
            group.Children.Add(PooledRows(meter.Lines, roster, now, meter.SectionKey));
            cards.Children.Add(group);
        }
        if (meters.Count == 0)
        {
            var group = new StackPanel { Spacing = 8 };
            var empty = Cards.Text(PooledUsage.Empty, "SecondaryTextStyle");
            AutomationProperties.SetAutomationId(empty, "PooledEmpty");
            group.Children.Add(empty);
            group.Children.Add(PooledRows(PooledUsage.Idle(pool.Members), roster, now, "idle"));
            cards.Children.Add(group);
        }
        if (State.ShowsFreeLimit(provider)) cards.Children.Add(OpenCodeFreeCard(settings.Use24HourClock));
    }

    private StackPanel PooledRows(IReadOnlyList<PooledUsage.Line> lines, IReadOnlyList<ProviderAccount> roster, DateTimeOffset now, string key)
    {
        var rows = new StackPanel { Spacing = 4 };
        AutomationProperties.SetAutomationId(rows, "PooledRows_" + key);
        for (var index = 0; index < lines.Count; index++)
        {
            var line = lines[index];
            var text = new StackPanel { Spacing = 1 };
            text.Children.Add(Cards.Text(line.Member.Title, "BodyTextBlockStyle", wrap: false));
            text.Children.Add(Cards.Text(PooledUsage.LineValue(line, now), "CaptionSecondaryTextStyle", wrap: false));
            var account = roster.FirstOrDefault(a => a.MemberId == line.Member.Id);
            var row = new Button
            {
                Content = text,
                HorizontalAlignment = HorizontalAlignment.Stretch,
                HorizontalContentAlignment = HorizontalAlignment.Left,
                Padding = new Thickness(12, 8, 12, 9),
                IsEnabled = account is not null,
            };
            AutomationProperties.SetAutomationId(row, $"PooledRow_{key}_{index}");
            AutomationProperties.SetName(row, $"{line.Member.Title}, {PooledUsage.LineValue(line, now)}");
            if (account is not null) row.Click += async (_, _) => await State.ShowAccountAsync(account);
            rows.Children.Add(row);
        }
        return rows;
    }

    private static Border OpenCodeFreeCard(bool use24Hour)
    {
        var now = DateTimeOffset.UtcNow;
        var panel = new StackPanel { Spacing = 6 };
        panel.Children.Add(Cards.Header("\uE823", OpenCodeFree.CardTitle));
        var figure = Cards.Text(UsageFormat.ResetText(OpenCodeFree.NextReset(now), ResetDisplayMode.Absolute, now, use24Hour), "SubtitleTextBlockStyle");
        figure.Margin = new Thickness(0, 4, 0, 0);
        panel.Children.Add(figure);
        panel.Children.Add(Cards.Text(OpenCodeFree.Explanation, "SecondaryTextStyle"));
        var card = Cards.Card(panel, "OpenCodeFreeCard");
        AutomationProperties.SetName(card, OpenCodeFree.CardTitle);
        return card;
    }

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
        var chooses = UsageProvider.SignInKinds(provider).Count > 1;
        var heading = Cards.Text($"Connect your {(chooses ? provider.DisplayName : provider.AccountName)} account", "SubtitleTextBlockStyle");
        heading.TextAlignment = TextAlignment.Center;
        signedOutPanel.Children.Add(heading);
        var body = Cards.Text(provider.SignInIntro, "SecondaryTextStyle");
        body.TextAlignment = TextAlignment.Center;
        AutomationProperties.SetAutomationId(body, "SignedOutIntro");
        signedOutPanel.Children.Add(body);
        var button = new Button
        {
            Content = entry.SigningIn ? "Signing in…" : provider.FamilySignInLabel,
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
        if (chooses) return;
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
