using System.Diagnostics;
using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Core.Updates;

namespace CodexMeter.App.Services;

public sealed class ProviderEntry(UsageProvider provider)
{
    public UsageProvider Provider { get; } = provider;
    public AuthTokens? Account { get; set; }
    public ProviderCacheEntry? Cache { get; set; }
    public ProviderHistory History { get; set; } = new();
    public bool Refreshing { get; set; }
    public bool RefreshingParked { get; set; }
    public bool Busy => Refreshing || RefreshingParked;
    public bool SigningIn { get; set; }
    public DateTimeOffset? RateLimitedAt { get; set; }
    public DateTimeOffset? RefillHeldSince { get; set; }
    public DateTimeOffset? SkipRefillHoldUntil { get; set; }
    public bool SignedIn => Account is { IsUsable: true };
    public UsageSnapshot? Usage => Cache?.Usage;

    public bool HasError => SignedIn && Cache?.LastError is not null && (Usage is null || Cache.LastErrorAt > Usage.FetchedAt);

    public bool IsLow => Usage is { } usage && (usage.LimitReached
        || new[] { usage.FiveHour, usage.Weekly, usage.Monthly }.Any(w => w is { RemainingPercent: <= 15 }));
}

public sealed class AppState
{
    private readonly Dictionary<string, ProviderEntry> entries;
    private readonly HashSet<string> announced = [];
    private readonly HashSet<string> autoUsedCredits = [];
    private bool autoUsing;
    private bool autoUsingClaude;
    private bool checkingService;
    private readonly Dictionary<string, IReadOnlyList<ProviderAccount>> rosters = new();

    public AppState(ProviderHub hub, SettingsStore settings, UsageHistoryStore history)
    {
        Hub = hub;
        Settings = settings;
        HistoryStore = history;
        entries = hub.Providers.ToDictionary(p => p.Id, p => new ProviderEntry(p));
        CodexMeter.App.Assets.ProviderIcons.GrokLogo = Settings.Current.GrokLogo;
        Settings.Changed += (_, _) =>
        {
            CodexMeter.App.Assets.ProviderIcons.GrokLogo = Settings.Current.GrokLogo;
            if (Diagnostics is { } log) log.Enabled = Settings.Current.DiagnosticLogging;
            ProvidersChanged?.Invoke();
        };
    }

    public ProviderHub Hub { get; }
    public SettingsStore Settings { get; }
    public UsageHistoryStore HistoryStore { get; }
    public bool IsDemo => Hub.IsDemo;

    public DesktopUpdater? Updater { get; set; }

    public ModelDiscoveryStore? Models { get; set; }

    public ProviderStatusStore? Status { get; set; }

    public ModelSpeedStore? Speed { get; set; }

    public DiagnosticLog? Diagnostics
    {
        get => diagnostics;
        set
        {
            diagnostics = value;
            DiagnosticLog.Shared = value;
            if (value is not null) value.Enabled = Settings.Current.DiagnosticLogging;
        }
    }

    private DiagnosticLog? diagnostics;

    public PriorityReport Priority(DateTimeOffset now)
    {
        var signedIn = EnabledProviders.Where(p => this[p].SignedIn).ToList();
        var models = Models is { } store ? ModelDiscovery.Items(store.State, signedIn, now) : [];
        return PriorityReport.Build(signedIn.Select(p => (p, this[p].Usage, this[p].Cache?.Credits)), models, now, Settings.Current.PaceSensitivity)
            .WithService(signedIn.Select(p => (p, ServiceStatus(p, now), Slowdowns(p, now))))
            .WithMeters(signedIn.Select(p => (p, this[p].Usage)), Settings.Current.PriorityMeters, now);
    }

    /// <summary>The meters Priority can pin: what each signed-in provider reports, pinned ones first.</summary>
    public List<PriorityMeterChoice> PriorityMeterChoices() =>
        PriorityMeters.Choices(EnabledProviders.Where(p => this[p].SignedIn).Select(p => (p, this[p].Usage)), Settings.Current.PriorityMeters);

    public void SetPriorityMeters(List<string> ids) => Settings.Update(s => s with { PriorityMeters = ids });

    public void SetPriorityPinnedCarousel(bool on) => Settings.Update(s => s with { PriorityPinnedCarousel = on });

    public ProviderStatus? ServiceStatus(UsageProvider provider, DateTimeOffset now) =>
        !Settings.Current.ShowServiceStatus ? null
        : IsDemo ? DemoData.Status(provider, now)
        : Status?.For(provider, now);

    private IReadOnlyList<ModelSlowdown> Slowdowns(UsageProvider provider, DateTimeOffset now) =>
        Settings.Current.ShowSlowdowns && Speed is { } speed && Models is { } models ? speed.Slowdowns(models.State, provider, now) : [];

    public event Action? ServiceChanged;

    public async Task RefreshServiceAsync(bool foreground)
    {
        var settings = Settings.Current;
        if (checkingService || !(settings.ShowServiceStatus || settings.ShowSlowdowns)) return;
        checkingService = true;
        try
        {
            var signedIn = foreground ? SignedIn : BackgroundProviders;
            var now = DateTimeOffset.UtcNow;
            var changed = settings.ShowServiceStatus && Status is { } status && await status.RefreshAsync(signedIn, foreground, now);
            if (settings.ShowSlowdowns && Speed is { } speed && Models is { } models) changed |= await speed.RefreshAsync(models.State, signedIn, now);
            if (changed) ServiceChanged?.Invoke();
        }
        catch (Exception error)
        {
            Debug.WriteLine("Service status check failed: " + error.GetType().Name);
        }
        finally
        {
            checkingService = false;
        }
    }

    public event Action<UsageProvider>? ProviderChanged;

    public event Action? ProvidersChanged;

    public event Action<IReadOnlyList<UsageAlert>>? Alerts;

    public ProviderEntry this[UsageProvider provider] => entries[provider.Id];

    public bool Supports(UsageProvider provider) => entries.ContainsKey(provider.Id);

    public IEnumerable<ProviderEntry> Entries => Hub.Providers.Select(p => entries[p.Id]);

    public IReadOnlyList<UsageProvider> SignedIn => Entries.Where(e => e.SignedIn).Select(e => e.Provider).ToList();

    public IReadOnlyList<UsageProvider> StoredEnabled
    {
        get
        {
            var settings = Settings.Current;
            var enabled = UsageProvider.EnabledFromIds(settings.EnabledProviders, SignedIn.ToHashSet());
            return UsageProvider.OrderFromIds(settings.ProviderOrder).Where(p => enabled.Contains(p) && Supports(p)).ToList();
        }
    }

    public UsageProvider Shown(UsageProvider provider)
    {
        var shown = ProviderFamily.ShownMember(provider, Settings.Current, SignedIn);
        return Supports(shown) ? shown : ProviderFamily.Family(provider).FirstOrDefault(Supports) ?? provider;
    }

    public UsageProvider? ShownFor(string? tag) =>
        ProviderFamily.FromFamilyId(tag) is { } provider && ProviderFamily.Family(provider).Any(Supports) ? Shown(provider) : null;

    public IReadOnlyList<UsageProvider> EnabledProviders => ProviderFamily.Shown(StoredEnabled, Shown);

    public IReadOnlyList<UsageProvider> RefreshTargets =>
        ProviderFamily.Expanded(EnabledProviders).Where(p => Supports(p) && this[p].SignedIn).ToList();

    public bool RunsInBackground(UsageProvider provider) => EnabledProviders.Contains(provider);

    public IReadOnlyList<UsageProvider> BackgroundProviders => EnabledProviders.Where(p => this[p].SignedIn).ToList();

    public IReadOnlyList<UsageProvider> SidebarCandidates
    {
        get
        {
            var enabled = StoredEnabled;
            var connected = SignedIn;
            return ProviderFamily.Shown(UsageProvider.OrderFromIds(Settings.Current.ProviderOrder).Where(p => Supports(p)
                && (ProviderFamily.ContainsFamily(enabled, p) || ProviderFamily.ContainsFamily(connected, p) || ProviderFamily.Primary(p).IsBuiltIn)), Shown);
        }
    }

    public string LogoId(UsageProvider provider) => ProviderFamily.LogoProvider(provider, Settings.Current.GrokLogo).Id;

    public IReadOnlyList<UsageProvider> AccountBackends(UsageProvider provider)
    {
        var kinds = UsageProvider.SignInKinds(provider).Where(Supports).ToList();
        return kinds.Count == 0 ? new List<UsageProvider> { provider } : kinds;
    }

    public IReadOnlyList<ProviderAccount> Roster(UsageProvider provider) => rosters.GetValueOrDefault(ProviderFamily.Id(provider)) ?? Array.Empty<ProviderAccount>();

    public bool OffersAll(UsageProvider provider) => Roster(provider).Count >= 2;

    public bool IsAll(UsageProvider provider) => ProviderFamily.IsViewAll(Settings.Current, provider) && OffersAll(provider);

    public void SetAll(UsageProvider provider, bool all)
    {
        if (ProviderFamily.IsViewAll(Settings.Current, provider) == all) return;
        Settings.Update(s => ProviderFamily.WithViewAll(s, provider, all));
        ProviderChanged?.Invoke(Shown(provider));
        AccountsChanged?.Invoke(Shown(provider));
    }

    public PooledUsage.Pool Pool(UsageProvider provider, DateTimeOffset now) => PooledUsage.Build(Roster(provider).Select(a => a.Member), now);

    public string LiveAccountChoice(UsageProvider provider) =>
        PooledUsage.Resolve(Settings.Current.LiveAccountFor(provider), Roster(provider).Select(a => a.MemberId).ToList(), IsAll(provider));

    public UsageSnapshot? LiveUsageFor(UsageProvider provider)
    {
        var choice = LiveAccountChoice(provider);
        if (choice == PooledUsage.AllChoice && Pool(provider, DateTimeOffset.UtcNow).Snapshot() is { } pooled) return pooled;
        if (choice != PooledUsage.ActiveChoice && choice != PooledUsage.AllChoice
            && Roster(provider).FirstOrDefault(a => a.MemberId == choice) is { Snapshot: { } snapshot }) return snapshot;
        return this[provider].Usage;
    }

    public async Task InitializeAsync()
    {
        foreach (var entry in Entries)
        {
            var service = Hub[entry.Provider];
            entry.Account = await service.AccountAsync();
            entry.Cache = await service.CachedAsync();
            entry.History = await HistoryStore.LoadAsync(entry.Provider.Id);
        }
        foreach (var provider in Hub.Providers) await AccountsAsync(provider);
    }

    public bool IsStale(UsageProvider provider)
    {
        var entry = this[provider];
        return entry.Usage is not { } usage || DateTimeOffset.UtcNow - usage.FetchedAt > Hub[provider].StaleAfter;
    }

    public async Task RefreshAsync(UsageProvider provider, bool force)
    {
        var entry = this[provider];
        if (!entry.SignedIn || entry.Refreshing) return;
        if (!force && !IsStale(provider)) return;
        entry.Refreshing = true;
        ProviderChanged?.Invoke(provider);
        var previous = entry.Usage;
        var previousCredits = entry.Cache?.Credits;
        var service = Hub[provider];
        var held = false;
        try
        {
            var snapshot = await service.RefreshAsync();
            entry.RateLimitedAt = null;
            var now = DateTimeOffset.UtcNow;
            var wasHeld = entry.RefillHeldSince;
            var verdict = entry.SkipRefillHoldUntil > now
                ? new RefillGuard.Verdict(false, null)
                : RefillGuard.Check(previous, snapshot, entry.RefillHeldSince, now);
            entry.RefillHeldSince = verdict.HeldSince;
            if (!verdict.Hold && wasHeld is { } since && RefillGuard.Confirms(since, now) && RefillGuard.Suspect(previous, snapshot))
                DiagnosticLog.Decision("refill_confirmed", ("provider", provider.Id), ("held_ms", (long)(now - since).TotalMilliseconds),
                    ("before", RefillGuard.Describe(previous)), ("after", RefillGuard.Describe(snapshot)));
            if (verdict.Hold)
            {
                DiagnosticLog.Decision("refill_held", ("provider", provider.Id),
                    ("before", RefillGuard.Describe(previous)), ("after", RefillGuard.Describe(snapshot)));
                held = true;
                _ = RecheckRefillAsync(provider);
                return;
            }
            entry.History = await HistoryStore.RecordAsync(provider.Id, snapshot);
            if (!RunsInBackground(provider)) return;
            var alerts = RefreshAlerts.AfterRefresh(Settings, provider, previous, snapshot, DateTimeOffset.UtcNow)
                .Where(a => announced.Add(a.Key + ":" + snapshot.FetchedAt.ToUnixTimeSeconds() / 3600))
                .ToList();
            if (alerts.Count > 0) Alerts?.Invoke(alerts);
            var credits = (await service.CachedAsync())?.Credits;
            var gained = RefreshAlerts.NewResets(Settings, provider, previousCredits, credits).Where(a => announced.Add(a.Key)).ToList();
            if (gained.Count > 0) Alerts?.Invoke(gained);
        }
        catch (ProviderException error)
        {
            if (error.Message.Contains("rate-limiting", StringComparison.OrdinalIgnoreCase)) entry.RateLimitedAt = DateTimeOffset.UtcNow;
            Debug.WriteLine($"{provider.Id} refresh failed: {error.Message}");
        }
        finally
        {
            entry.Refreshing = false;
            entry.Account = await service.AccountAsync();
            entry.Cache = await service.CachedAsync();
            if (held && entry.Cache is { } cache) entry.Cache = cache with { Usage = previous };
            await AccountsAsync(provider);
            ProviderChanged?.Invoke(provider);
        }
        if (held) return;
        if (RunsInBackground(provider))
        {
            if (provider == UsageProvider.Codex) await AutoUseResetsAsync();
            if (provider == UsageProvider.ClaudeCode) await AutoUseClaudeResetsAsync();
        }
        await RefreshParkedAsync(provider);
    }

    public async Task RefreshParkedAsync(UsageProvider provider)
    {
        if (Hub.Accounts is not { } slots) return;
        var entry = this[provider];
        if (entry.Busy || !entry.SignedIn) return;
        entry.RefreshingParked = true;
        var changed = false;
        try
        {
            changed = await slots.RefreshParkedAsync(provider, Hub[provider], DateTimeOffset.UtcNow, log: Hub.Context.Log) > 0;
        }
        catch (Exception error)
        {
            Debug.WriteLine($"{provider.Id} parked account refresh failed: {error.GetType().Name}");
        }
        finally
        {
            entry.RefreshingParked = false;
        }
        if (!changed) return;
        await AccountsAsync(provider);
        ProviderChanged?.Invoke(provider);
        AccountsChanged?.Invoke(provider);
    }

    private async Task RecheckRefillAsync(UsageProvider provider)
    {
        await Task.Delay(RefillGuard.ConfirmDelay);
        if (this[provider].RefillHeldSince is null || !RunsInBackground(provider)) return;
        if (this[provider].Refreshing)
        {
            await Task.Delay(TimeSpan.FromSeconds(10));
        }
        if (this[provider].RefillHeldSince is not null && RunsInBackground(provider)) await RefreshAsync(provider, force: true);
    }

    public Task RefreshAllAsync(bool force) =>
        Task.WhenAll(RefreshTargets.Select(p => RefreshAsync(p, force)));

    public async Task BackgroundTickAsync()
    {
        var minutes = Math.Max(5, Settings.Current.RefreshMinutes);
        foreach (var provider in RefreshTargets)
        {
            var entry = this[provider];
            if (!entry.SignedIn || entry.Refreshing) continue;
            var interval = TimeSpan.FromMinutes(Math.Max(minutes, Hub[provider].BackgroundInterval.TotalMinutes));
            if (entry.RateLimitedAt is { } limited && DateTimeOffset.UtcNow - limited < TimeSpan.FromHours(1)) continue;
            var last = entry.Usage?.FetchedAt ?? entry.Cache?.LastErrorAt;
            if (last is null || DateTimeOffset.UtcNow - last >= interval) await RefreshAsync(provider, force: true);
        }
        await AutoUseResetsAsync();
        var back = RefreshAlerts.Tick(Settings, DateTimeOffset.UtcNow, EnabledProviders).Where(a => announced.Add(a.Key)).ToList();
        if (back.Count > 0) Alerts?.Invoke(back);
        var expiring = RefreshAlerts.ExpiringResets(Settings, BackgroundProviders.Select(p => (p, this[p].Cache?.Credits)), DateTimeOffset.UtcNow)
            .Where(a => announced.Add(a.Key)).ToList();
        if (expiring.Count > 0) Alerts?.Invoke(expiring);
        if (Updater is { } updater) await updater.TickAsync(DateTimeOffset.UtcNow);
        await RefreshServiceAsync(foreground: false);
        if (Models is { } models && BackgroundProviders.Any(p => ModelDiscovery.MakerFor(p) is not null))
        {
            var confirmed = await models.RefreshAsync(DateTimeOffset.UtcNow);
            var alerts = Settings.Current.NotifyNewModels ? RefreshAlerts.NewModels(confirmed, BackgroundProviders) : [];
            if (alerts.Count > 0) Alerts?.Invoke(alerts);
            if (confirmed.Count > 0) ProvidersChanged?.Invoke();
        }
    }

    public async Task SignInAsync(UsageProvider provider, SignInPrompt prompt, CancellationToken cancellationToken)
    {
        var entry = this[provider];
        entry.SigningIn = true;
        ProviderChanged?.Invoke(provider);
        try
        {
            entry.Account = await Hub[provider].SignInAsync(prompt, cancellationToken);
            await AfterSignInAsync(provider);
        }
        finally
        {
            entry.SigningIn = false;
            await AccountsAsync(provider);
            ProviderChanged?.Invoke(provider);
            ProvidersChanged?.Invoke();
            AccountsChanged?.Invoke(provider);
        }
        await RefreshAsync(provider, force: true);
    }

    public async Task SignInWithApiKeyAsync(UsageProvider provider, string key, CancellationToken cancellationToken)
    {
        var entry = this[provider];
        entry.SigningIn = true;
        ProviderChanged?.Invoke(provider);
        try
        {
            entry.Account = await Hub[provider].SignInWithApiKeyAsync(key, cancellationToken);
            await AfterSignInAsync(provider);
        }
        finally
        {
            entry.SigningIn = false;
            await AccountsAsync(provider);
            ProviderChanged?.Invoke(provider);
            ProvidersChanged?.Invoke();
            AccountsChanged?.Invoke(provider);
        }
        await RefreshAsync(provider, force: true);
    }

    private async Task AfterSignInAsync(UsageProvider provider)
    {
        var entry = this[provider];
        if (Hub.Accounts is null)
        {
            entry.Cache = null;
            await HistoryStore.ClearAsync(provider.Id);
            entry.History = new ProviderHistory();
        }
        else
        {
            await ReloadAsync(provider);
        }
        Settings.Update(s =>
        {
            var enabled = UsageProvider.EnabledFromIds(s.EnabledProviders, SignedIn.ToHashSet());
            return ProviderFamily.WithViewAll(ProviderFamily.WithShown(s, provider), provider, false) with
            {
                EnabledProviders = UsageProvider.WithEnabled(enabled, provider, true).Select(p => p.Id).ToList(),
                OnboardingDone = true,
            };
        });
    }

    public async Task<IReadOnlyList<ProviderAccount>> AccountsAsync(UsageProvider provider)
    {
        var backends = AccountBackends(provider);
        var shown = backends.Count > 1 ? Shown(provider) : provider;
        var result = new List<ProviderAccount>();
        foreach (var backend in backends)
        {
            foreach (var account in await BackendAccountsAsync(backend))
            {
                result.Add(account with
                {
                    Backend = backend,
                    Kind = backends.Count > 1 ? backend.BackendName : "",
                    Active = account.Active && backend == shown,
                    Parked = !account.Active,
                });
            }
        }
        rosters[ProviderFamily.Id(provider)] = result;
        return result;
    }

    private async Task<IReadOnlyList<ProviderAccount>> BackendAccountsAsync(UsageProvider provider)
    {
        if (Hub.Accounts is { } slots) return await slots.AccountsAsync(provider);
        var entry = this[provider];
        return entry.Account is { IsUsable: true } account
            ? new List<ProviderAccount>
            {
                new(AccountSlots.KeyOf(account), AccountSlots.LabelOf(provider, account), "", true) { Backend = provider, Snapshot = entry.Usage },
            }
            : new List<ProviderAccount>();
    }

    public event Action<UsageProvider>? AccountsChanged;

    public async Task ShowAccountAsync(ProviderAccount account)
    {
        if (account.Backend is not { } backend) return;
        var reshown = Shown(backend) != backend;
        var wasAll = ProviderFamily.IsViewAll(Settings.Current, backend);
        if (reshown || wasAll) Settings.Update(s => ProviderFamily.WithViewAll(ProviderFamily.WithShown(s, backend), backend, false));
        if (account.Parked)
        {
            await SwitchAccountAsync(backend, account.Key);
            return;
        }
        await AccountsAsync(backend);
        ProviderChanged?.Invoke(backend);
        AccountsChanged?.Invoke(backend);
        if (reshown) await RefreshAsync(backend, force: false);
    }

    public async Task SwitchAccountAsync(UsageProvider provider, string key)
    {
        if (Hub.Accounts is not { } slots) return;
        var entry = this[provider];
        while (entry.Busy) await Task.Delay(100);
        entry.Refreshing = true;
        try
        {
            if (!await slots.SwitchAsync(provider, key)) return;
            entry.RefillHeldSince = null;
            entry.SkipRefillHoldUntil = null;
            entry.RateLimitedAt = null;
            await ReloadAsync(provider);
        }
        finally { entry.Refreshing = false; }
        ProviderChanged?.Invoke(provider);
        AccountsChanged?.Invoke(provider);
        await RefreshAsync(provider, force: false);
    }

    private async Task ReloadAsync(UsageProvider provider)
    {
        var entry = this[provider];
        var service = Hub[provider];
        entry.Account = await service.AccountAsync();
        entry.Cache = await service.CachedAsync();
        entry.History = await HistoryStore.LoadAsync(provider.Id);
        await AccountsAsync(provider);
    }

    public async Task SignOutAsync(UsageProvider provider, string? key)
    {
        var entry = this[provider];
        if (Hub.Accounts is not { } slots || key is null || entry.Account is not { IsUsable: true } active
            || AccountSlots.KeyOf(active) == key)
        {
            var activeKey = entry.Account is { IsUsable: true } shown ? AccountSlots.KeyOf(shown) : null;
            while (entry.Busy) await Task.Delay(100);
            if (Hub.Accounts is { } accounts)
            {
                bool promoted;
                entry.Refreshing = true;
                try
                {
                    await Hub[provider].SignOutAsync();
                    await HistoryStore.ClearAsync(provider.Id);
                    promoted = await accounts.PromoteNextAsync(provider, activeKey);
                    if (promoted)
                    {
                        entry.RefillHeldSince = null;
                        entry.SkipRefillHoldUntil = null;
                        await ReloadAsync(provider);
                    }
                }
                finally { entry.Refreshing = false; }
                if (promoted)
                {
                    ProviderChanged?.Invoke(provider);
                    AccountsChanged?.Invoke(provider);
                    await RefreshAsync(provider, force: false);
                    return;
                }
            }
            await SignOutAsync(provider);
            AccountsChanged?.Invoke(provider);
            return;
        }
        while (entry.RefreshingParked) await Task.Delay(100);
        if (await slots.RemoveParkedAsync(provider, key) is { } removed) await Hub[provider].ForgetAsync(removed);
        await AccountsAsync(provider);
        AccountsChanged?.Invoke(provider);
        ProviderChanged?.Invoke(provider);
    }

    public async Task SignOutAsync(UsageProvider provider)
    {
        await Hub[provider].SignOutAsync();
        await HistoryStore.ClearAsync(provider.Id);
        RefreshAlerts.Forget(Settings, provider);
        Status?.Forget(provider);
        var entry = this[provider];
        entry.Account = null;
        entry.Cache = null;
        entry.History = new ProviderHistory();
        await AccountsAsync(provider);
        if (!ProviderFamily.Family(provider).Any(m => Supports(m) && this[m].SignedIn)
            && ProviderFamily.ContainsFamily(StoredEnabled, provider) && EnabledProviders.Count > 1) SetEnabled(provider, false);
        ProviderChanged?.Invoke(provider);
        ProvidersChanged?.Invoke();
    }

    public async Task ClearHistoryAsync(UsageProvider? provider = null)
    {
        foreach (var entry in provider is null ? Entries : (ProviderEntry[])[this[provider]])
        {
            await HistoryStore.ClearAsync(entry.Provider.Id);
            entry.History = new ProviderHistory();
            ProviderChanged?.Invoke(entry.Provider);
        }
    }

    public Task<ResetConsumeResult> UseResetAsync(string? creditId) => UseResetAsync(UsageProvider.Codex, creditId);

    public async Task<ResetConsumeResult> UseResetAsync(UsageProvider provider, string? creditId)
    {
        var result = await Hub.ConsumeResetAsync(provider, creditId);
        var entry = this[provider];
        entry.SkipRefillHoldUntil = DateTimeOffset.UtcNow.AddMinutes(15);
        entry.RefillHeldSince = null;
        entry.Cache = await Hub[provider].CachedAsync();
        if (entry.Usage is { } usage) entry.History = await HistoryStore.RecordAsync(provider.Id, usage);
        ProviderChanged?.Invoke(provider);
        return result;
    }

    public async Task<string> CheckClaudeResetsAsync()
    {
        if (Hub[UsageProvider.ClaudeCode] is not ClaudeCodeService claude) return "Saved resets are shown with sample data in demo mode.";
        var report = await claude.CheckSavedResetsAsync();
        this[UsageProvider.ClaudeCode].Cache = await claude.CachedAsync();
        ProviderChanged?.Invoke(UsageProvider.ClaudeCode);
        return report;
    }

    private async Task AutoUseClaudeResetsAsync()
    {
        var rules = Settings.Current.ClaudeResets;
        if (autoUsingClaude || !Supports(UsageProvider.ClaudeCode) || !RunsInBackground(UsageProvider.ClaudeCode) || !(rules.AutoUseExpiring || rules.AutoUseWhenLow)) return;
        var entry = this[UsageProvider.ClaudeCode];
        if (!entry.SignedIn) return;
        autoUsingClaude = true;
        try
        {
            var now = DateTimeOffset.UtcNow;
            var decision = ClaudeResetAutoUse.Evaluate(entry.Cache?.SavedResets, entry.Usage, rules.AutoUseExpiring, rules.LeadMinutes,
                rules.AutoUseWhenLow, rules.Threshold, LowUsageAutoUseMetric.Both, rules.LastExpiryKey, rules.LastLowToken, now,
                rules.FiveHourWaitMinutes, rules.WeeklyWaitMinutes);
            var refillWait = RefillWait.After(rules.RefillWait, decision, now);
            if (refillWait != rules.RefillWait) Settings.Update(s => s with { ClaudeResets = s.ClaudeResets with { RefillWait = refillWait } });
            if (!decision.Fires) return;
            var expiring = decision.Outcome == ClaudeAutoUseOutcome.FireExpiring;
            Settings.Update(s => s with
            {
                ClaudeResets = expiring ? s.ClaudeResets with { LastExpiryKey = decision.AttemptKey } : s.ClaudeResets with { LastLowToken = decision.AttemptKey },
            });
            var result = await UseResetAsync(UsageProvider.ClaudeCode, decision.Grant!.Id);
            if (result.Outcome == ResetConsumeOutcome.Unknown)
                Settings.Update(s => s with
                {
                    ClaudeResets = expiring ? s.ClaudeResets with { LastExpiryKey = null } : s.ClaudeResets with { LastLowToken = null },
                });
            Alerts?.Invoke((UsageAlert[])[new UsageAlert(UsageAlertKind.Reset, expiring ? "Used an expiring Claude reset" : "Used a Claude reset",
                !result.Applied ? result.UserMessage
                : expiring ? $"Your {decision.Grant.Title} would have expired soon, so Codex Meter used it. {decision.Grant.RefillsText}"
                : $"Your {decision.WindowLabel} limit was down to {decision.RemainingPercent}%, so Codex Meter used a saved reset. {decision.Grant.RefillsText}",
                "claude-autouse:" + decision.AttemptKey)]);
        }
        catch (Exception error)
        {
            Debug.WriteLine("Claude reset auto-use failed: " + error.Message);
        }
        finally
        {
            autoUsingClaude = false;
        }
    }

    private async Task AutoUseResetsAsync()
    {
        var settings = Settings.Current;
        if (autoUsing || !Supports(UsageProvider.Codex) || !RunsInBackground(UsageProvider.Codex) || !(settings.AutoUseExpiringResets || settings.AutoUseWhenLow)) return;
        var entry = this[UsageProvider.Codex];
        if (!entry.SignedIn) return;
        autoUsing = true;
        try
        {
            var now = DateTimeOffset.UtcNow;
            if (settings.AutoUseExpiringResets && entry.Cache?.Credits is { } credits)
            {
                foreach (var due in CreditExpiryAutoApply.Due(credits.Credits, now, settings.AutoUseLeadMinutes))
                {
                    if (!autoUsedCredits.Add(due.Token)) continue;
                    var result = await UseResetAsync(due.CreditId);
                    Alerts?.Invoke((UsageAlert[])[new UsageAlert(UsageAlertKind.Reset, "Used an expiring ChatGPT reset",
                        result.Applied ? "It would have expired soon, so Codex Meter used it. Your 5-hour and weekly limits are clear."
                            : result.UserMessage, "autouse:" + due.Token)]);
                    return;
                }
            }
            if (settings.AutoUseWhenLow)
            {
                var decision = LowUsageAutoUse.Evaluate(entry.Usage, LowUsageAutoUseMetric.Both, settings.AutoUseThreshold,
                    entry.Cache?.Credits?.AvailableCount ?? entry.Usage?.ResetCreditsAvailable, settings.AutoUseLastToken, now,
                    settings.AutoUseFiveHourWaitMinutes, settings.AutoUseWeeklyWaitMinutes);
                var refillWait = RefillWait.After(settings.AutoUseRefillWait, decision, now);
                if (refillWait != settings.AutoUseRefillWait) Settings.Update(s => s with { AutoUseRefillWait = refillWait });
                if (!decision.Fires) return;
                Settings.Update(s => s with { AutoUseLastToken = decision.WindowToken });
                var result = await UseResetAsync(null);
                Alerts?.Invoke((UsageAlert[])[new UsageAlert(UsageAlertKind.Reset, "Used a ChatGPT reset",
                    result.Applied ? $"Your {decision.WindowLabel} limit was down to {decision.RemainingPercent}%, so Codex Meter used a banked reset."
                        : result.UserMessage, "autouse:" + decision.WindowToken)]);
            }
        }
        catch (Exception error)
        {
            Debug.WriteLine("Reset auto-use failed: " + error.Message);
        }
        finally
        {
            autoUsing = false;
        }
    }

    public void SetEnabled(UsageProvider provider, bool on)
    {
        Settings.Update(s =>
        {
            var enabled = UsageProvider.EnabledFromIds(s.EnabledProviders, SignedIn.ToHashSet());
            var next = ProviderFamily.WithEnabled(enabled, provider, on);
            return next.Count == 0 ? s : s with { EnabledProviders = next.Select(p => p.Id).ToList() };
        });
        if (on || RunsInBackground(provider) || !Supports(provider)) return;
        this[provider].RefillHeldSince = null;
        RefreshAlerts.Forget(Settings, provider);
    }

    public void SetOrder(IEnumerable<UsageProvider> order)
    {
        var ids = ProviderFamily.Expanded(order).Select(p => p.Id).ToList();
        Settings.Update(s => s with { ProviderOrder = UsageProvider.OrderFromIds(ids.Concat(s.ProviderOrder)).Select(p => p.Id).ToList() });
    }

    public void Move(UsageProvider provider, int delta)
    {
        var order = SidebarCandidates.ToList();
        var index = order.IndexOf(provider);
        if (index < 0) return;
        var target = Math.Clamp(index + delta, 0, order.Count - 1);
        if (index == target) return;
        order.RemoveAt(index);
        order.Insert(target, provider);
        SetOrder(order);
    }

    public List<string> VisibleSections(UsageProvider provider)
    {
        var entry = this[provider];
        var settings = Settings.Current;
        return DashboardSections.Visible(entry.Usage, HasResetCredits(provider), settings.SectionOrderFor(provider.Id),
            settings.HiddenSectionsFor(provider.Id), providerId: provider.Id);
    }

    public List<PooledUsage.Meter> VisiblePooledMeters(UsageProvider provider, PooledUsage.Pool pool)
    {
        var settings = Settings.Current;
        var hidden = settings.HiddenSectionsFor(provider.Id);
        var available = pool.Meters.Select(m => m.SectionKey).Distinct().Where(k => !hidden.Contains(k)).ToList();
        return DashboardSections.ResolveOrder(settings.SectionOrderFor(provider.Id), available)
            .SelectMany(key => pool.Meters.Where(m => m.SectionKey == key)).ToList();
    }

    public bool ShowsFreeLimit(UsageProvider provider) =>
        provider.HasFreeLimit && !Settings.Current.HiddenSectionsFor(provider.Id).Contains(DashboardSections.FreeLimit);

    public bool HasResetCredits(UsageProvider provider) =>
        provider == UsageProvider.Codex ? this[provider].Cache?.Credits is not null || this[provider].Usage?.ResetCreditsAvailable is not null
        : provider == UsageProvider.ClaudeCode && (this[provider].Cache?.SavedResets is { Eligible: true } || this[provider].Cache?.Credits is { AvailableCount: > 0 });
}
