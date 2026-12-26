using CodexMeter.App.Assets;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Widgets;

namespace CodexMeter.Linux.Views;

public sealed class DashboardPage : IPage
{
    private readonly AppState state;
    private readonly MainWindow window;
    private readonly UsageProvider provider;
    private readonly PageScaffold scaffold;
    private readonly Gtk.Button refreshButton;
    private readonly Gtk.Spinner spinner;
    private readonly Gtk.Button editButton;
    private readonly AccountSwitcher switcher;
    private readonly Action<UsageProvider> onAccountsChanged;
    private (ProviderHistory History, IReadOnlyList<string> Overrides, bool Clock, HistoryCard Card)? historyCard;
    private readonly uint ticker;
    private readonly Action<UsageProvider> onProviderChanged;
    private readonly EventHandler<AppSettings> onSettingsChanged;
    private string? transientMessage;
    private string transientKind = "info";
    private bool detached;

    public DashboardPage(AppState state, MainWindow window, UsageProvider provider)
    {
        this.state = state;
        this.window = window;
        this.provider = provider;
        scaffold = new PageScaffold(provider.DisplayName, provider.Id);

        refreshButton = Gtk.Button.NewFromIconName("view-refresh-symbolic");
        refreshButton.SetTooltipText("Refresh");
        refreshButton.SetName("RefreshButton");
        refreshButton.OnClicked += async (_, _) =>
        {
            transientMessage = null;
            if (!state.IsAll(provider))
            {
                await state.RefreshAsync(provider, force: true);
                return;
            }
            foreach (var backend in state.AccountBackends(provider).Where(b => state[b].SignedIn))
                await state.RefreshAsync(backend, force: true);
        };
        spinner = Gtk.Spinner.New();
        editButton = Gtk.Button.NewFromIconName("document-edit-symbolic");
        editButton.SetTooltipText("Edit Dashboard");
        editButton.SetName("EditDashboardButton");
        editButton.OnClicked += (_, _) => EditDashboardDialog.Present(state, provider, window.Window);
        switcher = new AccountSwitcher(state, window, provider);
        scaffold.Header.PackEnd(switcher.Button);
        scaffold.Header.PackEnd(editButton);
        scaffold.Header.PackEnd(refreshButton);
        scaffold.Header.PackEnd(spinner);

        onProviderChanged = changed => { if (ProviderFamily.Same(changed, provider)) Render(); };
        onAccountsChanged = changed =>
        {
            if (!ProviderFamily.Same(changed, provider)) return;
            _ = switcher.RefreshAsync();
            Render();
        };
        state.AccountsChanged += onAccountsChanged;
        _ = switcher.RefreshAsync();
        onSettingsChanged = (_, _) => Render();
        state.ProviderChanged += onProviderChanged;
        state.Settings.Changed += onSettingsChanged;
        ticker = GLib.Functions.TimeoutAddSeconds(GLib.Constants.PRIORITY_DEFAULT, 30, () =>
        {
            if (detached) return false;
            Render();
            return true;
        });
        Render();
        _ = state.RefreshAsync(provider, force: false);
    }

    public string Tag => provider.Id;
    public UsageProvider Provider => provider;
    public Adw.NavigationPage Page => scaffold.Page;
    public Gtk.ScrolledWindow Scroller => scaffold.Scroller;
    public AccountSwitcher Switcher => switcher;

    public void Detach()
    {
        detached = true;
        state.ProviderChanged -= onProviderChanged;
        state.AccountsChanged -= onAccountsChanged;
        state.Settings.Changed -= onSettingsChanged;
        GLib.Functions.SourceRemove(ticker);
    }

    private void ShowMessage(string message, string kind)
    {
        transientMessage = message;
        transientKind = kind;
        Render();
    }

    private void Render()
    {
        if (detached) return;
        var entry = state[provider];
        var settings = state.Settings.Current;
        var usage = entry.Usage;
        var now = DateTimeOffset.UtcNow;
        var body = scaffold.Body;
        PageScaffold.Clear(body);
        if (state.IsAll(provider))
        {
            RenderPooled(entry, settings, now);
            return;
        }

        spinner.SetSpinning(entry.Refreshing);
        spinner.SetVisible(entry.Refreshing);
        refreshButton.SetSensitive(entry.SignedIn && !entry.Refreshing);
        refreshButton.SetVisible(entry.SignedIn);
        editButton.SetVisible(entry.SignedIn);

        var hero = Gtk.Box.New(Gtk.Orientation.Horizontal, 14);
        hero.AddCssClass("provider-hero");
        hero.Append(ProviderIcons.Create(provider.Id, 36));
        var titles = Gtk.Box.New(Gtk.Orientation.Vertical, 2);
        titles.SetValign(Gtk.Align.Center);
        var titleRow = Gtk.Box.New(Gtk.Orientation.Horizontal, 10);
        var title = Gtk.Label.New(provider.DisplayName);
        title.AddCssClass("title-1");
        title.SetXalign(0);
        titleRow.Append(title);
        var plan = usage is null ? "" : provider == UsageProvider.Codex ? UsageFormat.PlanLabel(usage.PlanType) : usage.PlanType;
        if (plan.Length > 0 && entry.SignedIn)
        {
            var badge = Gtk.Label.New(plan);
            badge.AddCssClass("plan-badge");
            badge.SetValign(Gtk.Align.Center);
            badge.SetName("PlanBadge");
            titleRow.Append(badge);
        }
        titles.Append(titleRow);
        var subtitle = new List<string>();
        if (entry.SignedIn)
        {
            if (entry.Account!.Email.Length > 0) subtitle.Add(entry.Account.Email);
            subtitle.Add(entry.Refreshing && usage is null ? "Loading usage…" : UsageFormat.Updated(usage?.FetchedAt, now));
        }
        else subtitle.Add("Not connected");
        var sub = Cards.Label(string.Join("  ·  ", subtitle), "dim-label");
        sub.SetName("DashboardSubtitle");
        titles.Append(sub);
        hero.Append(titles);
        body.Append(hero);

        if (StatusNotice(entry) is { } notice) body.Append(notice);
        if (ServiceNotice(entry, now) is { } serviceNotice) body.Append(serviceNotice);

        if (!entry.SignedIn)
        {
            body.Append(SignedOut(entry));
            if (state.ShowsFreeLimit(provider))
            {
                var free = OpenCodeFreeCard(settings.Use24HourClock);
                free.SetMarginTop(24);
                body.Append(free);
            }
            return;
        }
        if (usage is null)
        {
            if (state.ShowsFreeLimit(provider)) body.Append(OpenCodeFreeCard(settings.Use24HourClock));
            return;
        }

        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, settings.ShowPace, settings.PaceSensitivity);
        Gtk.FlowBox? flow = null;
        var flows = 0;
        void Add(Gtk.Widget card, bool wide = false)
        {
            if (wide)
            {
                flow = null;
                card.SetMarginTop(4);
                card.SetMarginStart(3);
                card.SetMarginEnd(3);
                body.Append(card);
                return;
            }
            if (flow is null)
            {
                flow = Cards.Flow(flows++ == 0 ? "MeterCards" : "MeterCards" + flows);
                body.Append(flow);
            }
            Cards.AddToFlow(flow, card);
        }
        void AddMeters(string key)
        {
            foreach (var meter in MeterCards.For(usage, key))
                Add(Cards.Meter(meter, usage.FetchedAt, options, MeterCards.History(entry.History, key)));
        }
        void AddMeter(string text, UsageWindow? usageWindow, string id, bool reached = false, UsageHistory? history = null)
        {
            if (usageWindow is null) return;
            Add(Cards.Meter(text, Cards.Icon(usageWindow.WindowSeconds), usageWindow, usage.FetchedAt, options, reached, id,
                history?.UsageStart(usageWindow, usage.FetchedAt)));
        }

        foreach (var key in state.VisibleSections(provider))
        {
            switch (key)
            {
                case DashboardSections.FiveHour:
                case DashboardSections.Weekly:
                case DashboardSections.Monthly:
                    AddMeters(key);
                    break;
                case DashboardSections.SpendControl when usage.SpendControlLimit is { } spend:
                    AddMeter("Monthly credit limit", new UsageWindow(spend.UsedPercent, 2_592_000, spend.ResetAfterSeconds, spend.ResetAt),
                        "Meter_spendControl", usage.SpendControl!.Reached);
                    break;
                case DashboardSections.UsageCredits when usage.UsageCredits is { } credits:
                    Add(PurchasedCreditsCard(credits));
                    break;
                case DashboardSections.UsageHistory:
                    Add(History(entry, settings).Root, wide: true);
                    break;
                case DashboardSections.ResetCredits:
                    Add(ResetCreditsCard(entry.Cache, usage.ResetCreditsAvailable ?? 0));
                    break;
                case DashboardSections.ValueEstimate when PlanPricing.ForProvider(provider.Id, usage) is { } pricing:
                    Add(ValueCard(pricing, usage));
                    break;
                case DashboardSections.FreeLimit:
                    Add(OpenCodeFreeCard(settings.Use24HourClock));
                    break;
                default:
                    AddMeters(key);
                    break;
            }
        }
    }

    private void RenderPooled(ProviderEntry entry, AppSettings settings, DateTimeOffset now)
    {
        var body = scaffold.Body;
        var backends = state.AccountBackends(provider);
        var refreshing = backends.Any(b => state[b].Busy);
        spinner.SetSpinning(refreshing);
        spinner.SetVisible(refreshing);
        refreshButton.SetSensitive(!refreshing);
        refreshButton.SetVisible(true);
        editButton.SetVisible(true);

        var pool = state.Pool(provider, now);
        var hero = Gtk.Box.New(Gtk.Orientation.Horizontal, 14);
        hero.AddCssClass("provider-hero");
        hero.Append(ProviderIcons.Create(provider.Id, 36));
        var titles = Gtk.Box.New(Gtk.Orientation.Vertical, 2);
        titles.SetValign(Gtk.Align.Center);
        var title = Gtk.Label.New(provider.DisplayName);
        title.AddCssClass("title-1");
        title.SetXalign(0);
        titles.Append(title);
        var sub = Cards.Label($"{PooledUsage.Heading}  ·  {UsageFormat.Updated(pool.FetchedAt, now)}", "dim-label");
        sub.SetName("DashboardSubtitle");
        titles.Append(sub);
        hero.Append(titles);
        body.Append(hero);
        if (StatusNotice(entry, pooled: true) is { } notice) body.Append(notice);
        if (ServiceNotice(entry, now) is { } serviceNotice) body.Append(serviceNotice);

        var options = new Cards.MeterOptions(settings.DisplayMode, settings.ResetDisplay, settings.Use24HourClock, false, settings.PaceSensitivity);
        var roster = state.Roster(provider);
        var meters = state.VisiblePooledMeters(provider, pool);
        var index = 0;
        foreach (var meter in meters)
        {
            var group = Gtk.Box.New(Gtk.Orientation.Vertical, 8);
            group.SetName("Pooled_" + meter.SectionKey);
            var card = Cards.Meter(meter.Title, Cards.Icon(meter.WindowSeconds), meter.Window(), pool.FetchedAt ?? now, options,
                meter.LimitReached, $"PooledMeter_{index++}");
            group.Append(card);
            group.Append(PooledRows(meter.Lines, roster, now, meter.SectionKey));
            group.SetMarginStart(3);
            group.SetMarginEnd(3);
            body.Append(group);
        }
        if (meters.Count == 0)
        {
            var empty = Cards.Label(PooledUsage.Empty, "dim-label");
            empty.SetName("PooledEmpty");
            body.Append(empty);
            body.Append(PooledRows(PooledUsage.Idle(pool.Members), roster, now, "idle"));
        }
        if (state.ShowsFreeLimit(provider)) body.Append(OpenCodeFreeCard(settings.Use24HourClock));
    }

    private Gtk.Widget PooledRows(IReadOnlyList<PooledUsage.Line> lines, IReadOnlyList<ProviderAccount> roster, DateTimeOffset now, string key)
    {
        var list = Gtk.ListBox.New();
        list.AddCssClass("boxed-list");
        list.SetSelectionMode(Gtk.SelectionMode.None);
        list.SetName("PooledRows_" + key);
        for (var i = 0; i < lines.Count; i++)
        {
            var line = lines[i];
            var row = Adw.ActionRow.New();
            row.SetTitle(GLib.Markup.EscapeText(line.Member.Title));
            row.SetSubtitle(GLib.Markup.EscapeText(PooledUsage.LineValue(line, now)));
            row.SetName($"PooledRow_{key}_{i}");
            row.AddSuffix(Gtk.Image.NewFromIconName("go-next-symbolic"));
            if (roster.FirstOrDefault(a => a.MemberId == line.Member.Id) is { } account)
            {
                row.SetActivatable(true);
                row.OnActivated += async (_, _) =>
                {
                    await state.ShowAccountAsync(account);
                    window.ShowToast($"Showing {account.Label}.");
                };
            }
            list.Append(row);
        }
        return list;
    }

    private static Gtk.Widget OpenCodeFreeCard(bool use24Hour)
    {
        var now = DateTimeOffset.UtcNow;
        var panel = Gtk.Box.New(Gtk.Orientation.Vertical, 6);
        var header = Gtk.Box.New(Gtk.Orientation.Horizontal, 8);
        header.Append(Gtk.Image.NewFromIconName("alarm-symbolic"));
        header.Append(Cards.Label(OpenCodeFree.CardTitle, "heading"));
        panel.Append(header);
        var reset = Cards.Label(UsageFormat.ResetText(OpenCodeFree.NextReset(now), ResetDisplayMode.Absolute, now, use24Hour), "title-3");
        reset.SetWrap(true);
        panel.Append(reset);
        var note = Cards.Label(OpenCodeFree.Explanation, "dim-label");
        note.SetWrap(true);
        panel.Append(note);
        var card = Cards.Card(panel, "OpenCodeFreeCard");
        card.RemoveCssClass("meter-card");
        card.AddCssClass("extra-card");
        return card;
    }

    private HistoryCard History(ProviderEntry entry, AppSettings settings)
    {
        if (historyCard is { } cached && ReferenceEquals(cached.History, entry.History)
            && ReferenceEquals(cached.Overrides, settings.HistoryOverrides) && cached.Clock == settings.Use24HourClock)
        {
            (cached.Card.Root.GetParent() as Gtk.Box)?.Remove(cached.Card.Root);
            return cached.Card;
        }
        var card = new HistoryCard(entry.History, settings.HistoryOverrides, settings.Use24HourClock,
            (key, on) => state.Settings.Update(s => s with { HistoryOverrides = HistorySections.SetVisible(s.HistoryOverrides, key, on) }),
            ConfirmClearHistory);
        historyCard = (entry.History, settings.HistoryOverrides, settings.Use24HourClock, card);
        return card;
    }

    private void ConfirmClearHistory()
    {
        var confirm = Adw.AlertDialog.New($"Clear {provider.DisplayName} history?",
            "The chart starts over from the next refresh. Your current usage isn't affected.");
        confirm.AddResponse("cancel", "_Cancel");
        confirm.AddResponse("clear", "_Clear History");
        confirm.SetResponseAppearance("clear", Adw.ResponseAppearance.Destructive);
        confirm.SetDefaultResponse("cancel");
        confirm.SetCloseResponse("cancel");
        confirm.OnResponse += async (_, args) =>
        {
            if (args.Response == "clear") await state.ClearHistoryAsync(provider);
        };
        confirm.Present(window.Window);
    }

    private Gtk.Widget? ServiceNotice(ProviderEntry entry, DateTimeOffset now)
    {
        if (!entry.SignedIn || state.ServiceStatus(provider, now) is not { ShouldShowCard: true } report) return null;
        var kind = report.State is ServiceState.MajorOutage or ServiceState.PartialOutage ? "error"
            : report.State == ServiceState.Maintenance ? "info" : "warning";
        return PageScaffold.Status(kind, report.Headline(provider.DisplayName), report.Detail, "ServiceNotice");
    }

    private Gtk.Widget? StatusNotice(ProviderEntry entry, bool pooled = false)
    {
        if (transientMessage is not null)
            return PageScaffold.Status(transientKind, transientKind == "error" ? "Something went wrong" : "Done", transientMessage, "StatusNotice");
        if (entry.SigningIn)
            return PageScaffold.Status("info", "Signing in", $"Finish signing in with {provider.AccountName} in your browser.", "StatusNotice");
        if (pooled) return null;
        var cache = entry.Cache;
        if (entry.SignedIn && cache?.LastError is { } error && (entry.Usage is null || cache.LastErrorAt > entry.Usage.FetchedAt))
            return PageScaffold.Status(entry.Usage is null ? "error" : "warning",
                entry.Usage is null ? "Couldn't load usage" : "Showing the last update", error, "StatusNotice");
        if (entry.Usage is { LimitReached: true })
        {
            var message = entry.Usage.NextReset(DateTimeOffset.UtcNow) is { } reset
                ? $"{provider.DisplayName} usage is paused until a window resets ({UsageFormat.Relative(reset, DateTimeOffset.UtcNow)})."
                : $"{provider.DisplayName} usage is paused until a window resets.";
            return PageScaffold.Status("warning", "Limit reached", message, "StatusNotice");
        }
        return null;
    }

    private Gtk.Widget SignedOut(ProviderEntry entry)
    {
        var box = Gtk.Box.New(Gtk.Orientation.Vertical, 12);
        box.SetHalign(Gtk.Align.Center);
        box.SetValign(Gtk.Align.Center);
        box.SetVexpand(true);
        box.SetMarginTop(48);
        box.SetName("SignedOutPanel");
        var icon = ProviderIcons.Create(provider.Id, 72);
        icon.AddCssClass("dim-label");
        icon.SetMarginBottom(12);
        box.Append(icon);
        var chooses = UsageProvider.SignInKinds(provider).Count > 1;
        var title = Gtk.Label.New($"Connect your {(chooses ? provider.DisplayName : provider.AccountName)} account");
        title.AddCssClass("title-1");
        title.SetWrap(true);
        title.SetJustify(Gtk.Justification.Center);
        box.Append(title);
        var description = Gtk.Label.New(provider.SignInIntro);
        description.SetName("SignedOutIntro");
        description.SetWrap(true);
        description.SetJustify(Gtk.Justification.Center);
        description.SetMaxWidthChars(52);
        box.Append(description);
        var button = Gtk.Button.NewWithLabel(entry.SigningIn ? "Signing in…" : provider.FamilySignInLabel);
        button.AddCssClass("suggested-action");
        button.AddCssClass("pill");
        button.SetHalign(Gtk.Align.Center);
        button.SetMarginTop(12);
        button.SetSensitive(!entry.SigningIn);
        button.SetName("SignInButton");
        button.OnClicked += async (_, _) =>
        {
            var error = await SignInDialog.RunAsync(state, provider, window.Window);
            if (error is not null) ShowMessage(error, "error");
        };
        box.Append(button);
        if (!chooses)
        {
            var hint = Gtk.Label.New(provider.SignInSummary);
            hint.AddCssClass("caption");
            hint.AddCssClass("dim-label");
            box.Append(hint);
        }
        return box;
    }

    private Gtk.Widget ResetCreditsCard(ProviderCacheEntry? cache, int fallbackCount)
    {
        var model = Core.Models.ResetCreditsCard.For(provider, cache, fallbackCount, state.Settings.Current, DateTimeOffset.UtcNow);
        var panel = Gtk.Box.New(Gtk.Orientation.Vertical, 6);
        var header = Gtk.Box.New(Gtk.Orientation.Horizontal, 8);
        header.Append(Gtk.Image.NewFromIconName("emblem-synchronizing-symbolic"));
        header.Append(Cards.Label("Reset credits", "heading"));
        panel.Append(header);
        var countText = Cards.Label(model.Count, "title-3");
        countText.SetName("ResetCreditCount");
        panel.Append(countText);
        panel.Append(Cards.Label(model.Description, "dim-label"));
        foreach (var line in model.Lines) panel.Append(Cards.Label(line, "caption", "dim-label"));
        if (model.AutoUse is { } rules)
        {
            var auto = Cards.Label(rules, "caption", "accent");
            auto.SetName("AutoUseStatus");
            panel.Append(auto);
        }
        if (model.Held is { } held) panel.Append(Cards.Label(held, "caption", "dim-label"));
        var button = Gtk.Button.NewWithLabel("Use a Reset");
        button.AddCssClass("suggested-action");
        button.SetHalign(Gtk.Align.Start);
        button.SetMarginTop(8);
        button.SetSensitive(model.CanUse);
        button.SetName("UseResetButton");
        button.OnClicked += (_, _) => ConfirmUseReset(button);
        panel.Append(button);
        var card = Cards.Card(panel, "ResetCreditsCard");
        card.RemoveCssClass("meter-card");
        card.AddCssClass("extra-card");
        return card;
    }

    public Adw.AlertDialog ConfirmUseReset(Gtk.Button? button = null)
    {
        var model = Core.Models.ResetCreditsCard.For(provider, state[provider].Cache, state[provider].Usage?.ResetCreditsAvailable ?? 0,
            state.Settings.Current, DateTimeOffset.UtcNow);
        var confirm = Adw.AlertDialog.New("Use a reset now?", model.ConfirmText);
        confirm.AddResponse("cancel", "_Cancel");
        confirm.AddResponse("use", "_Use Reset");
        confirm.SetResponseAppearance("use", Adw.ResponseAppearance.Suggested);
        confirm.SetDefaultResponse("use");
        confirm.SetCloseResponse("cancel");
        confirm.OnResponse += async (_, args) =>
        {
            if (args.Response != "use") return;
            button?.SetSensitive(false);
            try
            {
                var result = await state.UseResetAsync(provider, model.CreditId);
                ShowMessage(result.UserMessage, result.Applied ? "info" : "warning");
            }
            catch (Exception error)
            {
                ShowMessage(error.Message, "error");
            }
        };
        confirm.Present(window.Window);
        return confirm;
    }

    private static Gtk.Widget ValueCard(PlanPricing pricing, UsageSnapshot usage)
    {
        var panel = Gtk.Box.New(Gtk.Orientation.Vertical, 6);
        var header = Gtk.Box.New(Gtk.Orientation.Horizontal, 8);
        header.Append(Gtk.Image.NewFromIconName("emblem-documents-symbolic"));
        header.Append(Cards.Label(pricing.Reported ? "Included value" : "Estimated value", "heading"));
        panel.Append(header);
        var plan = Cards.Label(pricing.Title, "title-4");
        plan.SetName("ValuePlan");
        panel.Append(plan);
        var grid = Gtk.Grid.New();
        grid.SetColumnSpacing(12);
        grid.SetRowSpacing(4);
        var rows = pricing.SummaryRows(usage);
        for (var i = 0; i < rows.Count; i++)
        {
            var label = Cards.Label(rows[i].Label, "dim-label");
            label.SetHexpand(true);
            var value = Gtk.Label.New(rows[i].Value);
            value.SetXalign(1);
            grid.Attach(label, 0, i, 1, 1);
            grid.Attach(value, 1, i, 1, 1);
        }
        panel.Append(grid);
        panel.Append(Cards.Label(pricing.Basis, "caption", "dim-label"));
        var card = Cards.Card(panel, "ValueEstimateCard");
        card.RemoveCssClass("meter-card");
        card.AddCssClass("extra-card");
        return card;
    }

    private static Gtk.Widget PurchasedCreditsCard(UsageCredits credits)
    {
        var panel = Gtk.Box.New(Gtk.Orientation.Vertical, 6);
        var header = Gtk.Box.New(Gtk.Orientation.Horizontal, 8);
        header.Append(Gtk.Image.NewFromIconName("starred-symbolic"));
        header.Append(Cards.Label("Credits", "heading"));
        panel.Append(header);
        var amount = credits.Unlimited ? "Unlimited"
            : credits.NumericBalance is { } value ? UsageFormat.CreditAmount(value) + " credits"
            : credits.Balance ?? "Available";
        panel.Append(Cards.Label(amount, "title-3"));
        panel.Append(Cards.Label("Purchased credits keep ChatGPT going after a limit is reached.", "dim-label"));
        var card = Cards.Card(panel, "UsageCreditsCard");
        card.RemoveCssClass("meter-card");
        card.AddCssClass("extra-card");
        return card;
    }
}
