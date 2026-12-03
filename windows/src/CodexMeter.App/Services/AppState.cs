using System.Diagnostics;
using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Core.Updates;

namespace CodexMeter.App.Services;

/// <summary>What the UI knows about one provider right now.</summary>
public sealed class ProviderEntry(UsageProvider provider)
{
    public UsageProvider Provider { get; } = provider;
    public AuthTokens? Account { get; set; }
    public ProviderCacheEntry? Cache { get; set; }
    public ProviderHistory History { get; set; } = new();
    public bool Refreshing { get; set; }
    public bool SigningIn { get; set; }
    public DateTimeOffset? RateLimitedAt { get; set; }
    /// <summary>When a reading that showed an early refill was first held (<see cref="RefillGuard"/>), or null.</summary>
    public DateTimeOffset? RefillHeldSince { get; set; }
    /// <summary>After the user spends a reset, its refill is expected and shows at once.</summary>
    public DateTimeOffset? SkipRefillHoldUntil { get; set; }
    public bool SignedIn => Account is { IsUsable: true };
    public UsageSnapshot? Usage => Cache?.Usage;

    /// <summary>The last refresh failed after the shown data was fetched.</summary>
    public bool HasError => SignedIn && Cache?.LastError is not null && (Usage is null || Cache.LastErrorAt > Usage.FetchedAt);

    /// <summary>Some window is at or under 15% left, or a limit is reached.</summary>
    public bool IsLow => Usage is { } usage && (usage.LimitReached
        || new[] { usage.FiveHour, usage.Weekly, usage.Monthly }.Any(w => w is { RemainingPercent: <= 15 }));
}

/// <summary>
/// The app's single source of truth: accounts, cached usage, history, refresh scheduling, alerts
/// and reset auto-use. Everything runs on the UI thread; awaits resume there through the
/// dispatcher context.
/// </summary>
public sealed class AppState
{
    private readonly Dictionary<string, ProviderEntry> entries;
    private readonly HashSet<string> announced = [];
    private readonly HashSet<string> autoUsedCredits = [];
    private bool autoUsing;
    private bool autoUsingClaude;
    private bool checkingService;

    public AppState(ProviderHub hub, SettingsStore settings, UsageHistoryStore history)
    {
        Hub = hub;
        Settings = settings;
        HistoryStore = history;
        entries = hub.Providers.ToDictionary(p => p.Id, p => new ProviderEntry(p));
        Settings.Changed += (_, _) =>
        {
            if (Diagnostics is { } log) log.Enabled = Settings.Current.DiagnosticLogging;
            ProvidersChanged?.Invoke();
        };
    }

    public ProviderHub Hub { get; }
    public SettingsStore Settings { get; }
    public UsageHistoryStore HistoryStore { get; }
    public bool IsDemo => Hub.IsDemo;

    /// <summary>Settings → Updates; null in screenshot runs.</summary>
    public DesktopUpdater? Updater { get; set; }

    /// <summary>New models for the Priority page and notification; null in demo mode.</summary>
    public ModelDiscoveryStore? Models { get; set; }

    /// <summary>Official status feeds for the providers that have one; null in screenshot runs without demo status.</summary>
    public ProviderStatusStore? Status { get; set; }

    /// <summary>Public OpenRouter speed figures for slowdown warnings; null in demo mode.</summary>
    public ModelSpeedStore? Speed { get; set; }

    /// <summary>Opt-in, privacy-filtered diagnostic logs (Privacy &amp; data); follows the setting.</summary>
    public DiagnosticLog? Diagnostics
    {
        get => diagnostics;
        set
        {
            diagnostics = value;
            if (value is not null) value.Enabled = Settings.Current.DiagnosticLogging;
        }
    }

    private DiagnosticLog? diagnostics;

    /// <summary>The Priority page: service status, slowdowns, limits to watch, used up, coming up and new models across signed-in providers.</summary>
    public PriorityReport Priority(DateTimeOffset now)
    {
        var signedIn = EnabledProviders.Where(p => this[p].SignedIn).ToList();
        var models = Models is { } store ? ModelDiscovery.Items(store.State, signedIn, now) : [];
        return PriorityReport.Build(signedIn.Select(p => (p, this[p].Usage, this[p].Cache?.Credits)), models, now, Settings.Current.PaceSensitivity)
            .WithService(signedIn.Select(p => (p, ServiceStatus(p, now), Slowdowns(p, now))));
    }

    /// <summary>The provider's official status when Service status is on and it is recent enough to trust.</summary>
    public ProviderStatus? ServiceStatus(UsageProvider provider, DateTimeOffset now) =>
        !Settings.Current.ShowServiceStatus ? null
        : IsDemo ? DemoData.Status(provider, now)
        : Status?.For(provider, now);

    private IReadOnlyList<ModelSlowdown> Slowdowns(UsageProvider provider, DateTimeOffset now) =>
        Settings.Current.ShowSlowdowns && Speed is { } speed && Models is { } models ? speed.Slowdowns(models.State, provider, now) : [];

    /// <summary>Official status or speed figures changed.</summary>
    public event Action? ServiceChanged;

    /// <summary>
    /// Checks status feeds and model speed when due: every 5 minutes or so while a page shows them
    /// (<paramref name="foreground"/>), every 30 from the background tick. Off with Service status.
    /// </summary>
    public async Task RefreshServiceAsync(bool foreground)
    {
        var settings = Settings.Current;
        if (checkingService || !(settings.ShowServiceStatus || settings.ShowSlowdowns)) return;
        checkingService = true;
        try
        {
            var signedIn = SignedIn;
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

    /// <summary>One provider's account or usage changed.</summary>
    public event Action<UsageProvider>? ProviderChanged;

    /// <summary>Which providers are shown, or their order, changed.</summary>
    public event Action? ProvidersChanged;

    /// <summary>A refresh produced alerts worth a desktop notification.</summary>
    public event Action<IReadOnlyList<UsageAlert>>? Alerts;

    public ProviderEntry this[UsageProvider provider] => entries[provider.Id];

    public bool Supports(UsageProvider provider) => entries.ContainsKey(provider.Id);

    /// <summary>Every provider this build can connect, in recommended order.</summary>
    public IEnumerable<ProviderEntry> Entries => Hub.Providers.Select(p => entries[p.Id]);

    public IReadOnlyList<UsageProvider> SignedIn => Entries.Where(e => e.SignedIn).Select(e => e.Provider).ToList();

    /// <summary>Providers shown in the navigation pane, in the user's order.</summary>
    public IReadOnlyList<UsageProvider> EnabledProviders
    {
        get
        {
            var settings = Settings.Current;
            var enabled = UsageProvider.EnabledFromIds(settings.EnabledProviders, SignedIn.ToHashSet());
            return UsageProvider.OrderFromIds(settings.ProviderOrder).Where(p => enabled.Contains(p) && Supports(p)).ToList();
        }
    }

    /// <summary>Providers listed in Settings → Sidebar: enabled or connected, in the user's order.</summary>
    public IReadOnlyList<UsageProvider> SidebarCandidates
    {
        get
        {
            var enabled = EnabledProviders;
            var connected = SignedIn;
            return UsageProvider.OrderFromIds(Settings.Current.ProviderOrder)
                .Where(p => Supports(p) && (enabled.Contains(p) || connected.Contains(p) || p.IsBuiltIn)).ToList();
        }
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
    }

    public bool IsStale(UsageProvider provider)
    {
        var entry = this[provider];
        return entry.Usage is not { } usage || DateTimeOffset.UtcNow - usage.FetchedAt > Hub[provider].StaleAfter;
    }

    /// <summary>Refreshes one provider. Without <paramref name="force"/>, fresh data is kept.</summary>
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
            var verdict = entry.SkipRefillHoldUntil > now
                ? new RefillGuard.Verdict(false, null)
                : RefillGuard.Check(previous, snapshot, entry.RefillHeldSince, now);
            entry.RefillHeldSince = verdict.HeldSince;
            if (verdict.Hold)
            {
                // Looks refilled early: keep showing the last reading, and ask again shortly.
                held = true;
                _ = RecheckRefillAsync(provider);
                return;
            }
            entry.History = await HistoryStore.RecordAsync(provider.Id, snapshot);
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
            ProviderChanged?.Invoke(provider);
        }
        if (held) return;
        if (provider == UsageProvider.Codex) await AutoUseResetsAsync();
        if (provider == UsageProvider.ClaudeCode) await AutoUseClaudeResetsAsync();
    }

    /// <summary>The second look at a held refill: it confirms the refill or drops the odd reading.</summary>
    private async Task RecheckRefillAsync(UsageProvider provider)
    {
        await Task.Delay(RefillGuard.ConfirmDelay);
        if (this[provider].RefillHeldSince is null) return;
        if (this[provider].Refreshing)
        {
            // A refresh already running will decide; try once more after it if it could not.
            await Task.Delay(TimeSpan.FromSeconds(10));
        }
        if (this[provider].RefillHeldSince is not null) await RefreshAsync(provider, force: true);
    }

    public Task RefreshAllAsync(bool force) =>
        Task.WhenAll(EnabledProviders.Where(p => this[p].SignedIn).Select(p => RefreshAsync(p, force)));

    /// <summary>Called every minute: refreshes providers whose background interval has passed.</summary>
    public async Task BackgroundTickAsync()
    {
        var minutes = Math.Max(5, Settings.Current.RefreshMinutes);
        foreach (var provider in EnabledProviders)
        {
            var entry = this[provider];
            if (!entry.SignedIn || entry.Refreshing) continue;
            var interval = TimeSpan.FromMinutes(Math.Max(minutes, Hub[provider].BackgroundInterval.TotalMinutes));
            if (entry.RateLimitedAt is { } limited && DateTimeOffset.UtcNow - limited < TimeSpan.FromHours(1)) continue;
            var last = entry.Usage?.FetchedAt ?? entry.Cache?.LastErrorAt;
            if (last is null || DateTimeOffset.UtcNow - last >= interval) await RefreshAsync(provider, force: true);
        }
        await AutoUseResetsAsync();
        var back = RefreshAlerts.Tick(Settings, DateTimeOffset.UtcNow).Where(a => announced.Add(a.Key)).ToList();
        if (back.Count > 0) Alerts?.Invoke(back);
        var expiring = RefreshAlerts.ExpiringResets(Settings, SignedIn.Select(p => (p, this[p].Cache?.Credits)), DateTimeOffset.UtcNow)
            .Where(a => announced.Add(a.Key)).ToList();
        if (expiring.Count > 0) Alerts?.Invoke(expiring);
        if (Updater is { } updater) await updater.TickAsync(DateTimeOffset.UtcNow);
        await RefreshServiceAsync(foreground: false);
        if (Models is { } models && SignedIn.Any(p => ModelDiscovery.MakerFor(p) is not null))
        {
            var confirmed = await models.RefreshAsync(DateTimeOffset.UtcNow);
            var alerts = Settings.Current.NotifyNewModels ? RefreshAlerts.NewModels(confirmed, SignedIn) : [];
            if (alerts.Count > 0) Alerts?.Invoke(alerts);
            if (confirmed.Count > 0) ProvidersChanged?.Invoke();
        }
    }

    /// <summary>Runs any sign-in style: a browser round trip, a device code, or a pasted token.</summary>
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
            ProviderChanged?.Invoke(provider);
            ProvidersChanged?.Invoke();
            AccountsChanged?.Invoke(provider);
        }
        await RefreshAsync(provider, force: true);
    }

    /// <summary>Connects with a pasted API key; the key is checked against the provider first.</summary>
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
            // A different account's history must not carry over.
            await HistoryStore.ClearAsync(provider.Id);
            entry.History = new ProviderHistory();
        }
        else
        {
            // The account slots already set the previous account aside (or brought this one back).
            await ReloadAsync(provider);
        }
        // Signing in to a provider turns its page on.
        Settings.Update(s =>
        {
            var enabled = UsageProvider.EnabledFromIds(s.EnabledProviders, SignedIn.ToHashSet());
            return s with
            {
                EnabledProviders = UsageProvider.WithEnabled(enabled, provider, true).Select(p => p.Id).ToList(),
                OnboardingDone = true,
            };
        });
    }

    /// <summary>Every account of <paramref name="provider"/>, the shown one marked active.</summary>
    public async Task<IReadOnlyList<ProviderAccount>> AccountsAsync(UsageProvider provider) =>
        Hub.Accounts is { } slots ? await slots.AccountsAsync(provider)
        : this[provider].Account is { IsUsable: true } account
            ? new List<ProviderAccount> { new(AccountSlots.KeyOf(account), AccountSlots.LabelOf(provider, account), "", true) }
            : new List<ProviderAccount>();

    /// <summary>Raised when a provider's list of accounts changes (added, switched, removed).</summary>
    public event Action<UsageProvider>? AccountsChanged;

    /// <summary>
    /// Shows another account of <paramref name="provider"/>. A refresh that's running finishes on
    /// the account it started with first, so its reading never lands on the other one.
    /// </summary>
    public async Task SwitchAccountAsync(UsageProvider provider, string key)
    {
        if (Hub.Accounts is not { } slots) return;
        var entry = this[provider];
        while (entry.Refreshing) await Task.Delay(100);
        // Holds refreshes off while the accounts swap: one that started now would fetch with the
        // old account's sign-in and save its numbers over the new account's.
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
    }

    /// <summary>
    /// Signs out of one account. The shown account is signed out (and the next one, if any, takes
    /// its place); a set-aside account is just forgotten. Only the last account hides the page.
    /// </summary>
    public async Task SignOutAsync(UsageProvider provider, string? key)
    {
        var entry = this[provider];
        if (Hub.Accounts is not { } slots || key is null || entry.Account is not { IsUsable: true } active
            || AccountSlots.KeyOf(active) == key)
        {
            var activeKey = entry.Account is { IsUsable: true } shown ? AccountSlots.KeyOf(shown) : null;
            while (entry.Refreshing) await Task.Delay(100);
            if (Hub.Accounts is { } accounts)
            {
                bool promoted;
                // As in SwitchAccountAsync: no refresh may start mid-swap.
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
        if (await slots.RemoveParkedAsync(provider, key) is { } removed) await Hub[provider].ForgetAsync(removed);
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
        // Hide its page unless it's the last one.
        if (EnabledProviders.Contains(provider) && EnabledProviders.Count > 1) SetEnabled(provider, false);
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

    /// <summary>Spends a Codex reset credit or a Claude Code saved reset.</summary>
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

    /// <summary>"Check with Anthropic": a plain report of what the usage route says about saved resets.</summary>
    public async Task<string> CheckClaudeResetsAsync()
    {
        if (Hub[UsageProvider.ClaudeCode] is not ClaudeCodeService claude) return "Saved resets are shown with sample data in demo mode.";
        var report = await claude.CheckSavedResetsAsync();
        this[UsageProvider.ClaudeCode].Cache = await claude.CachedAsync();
        ProviderChanged?.Invoke(UsageProvider.ClaudeCode);
        return report;
    }

    /// <summary>
    /// Claude Code saved-reset auto-use (Settings → Reset credits): uses one about to expire while
    /// Anthropic says it can be used, or one when a window it refills runs low. Each rule fires once
    /// per grant or window; a retryable failure lets the next refresh try again.
    /// </summary>
    private async Task AutoUseClaudeResetsAsync()
    {
        var rules = Settings.Current.ClaudeResets;
        if (autoUsingClaude || !Supports(UsageProvider.ClaudeCode) || !(rules.AutoUseExpiring || rules.AutoUseWhenLow)) return;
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

    /// <summary>
    /// Codex reset auto-use: spends a credit that is about to expire, or one when a window runs
    /// low, as chosen in Settings. Each rule fires at most once per credit or window.
    /// </summary>
    private async Task AutoUseResetsAsync()
    {
        var settings = Settings.Current;
        if (autoUsing || !Supports(UsageProvider.Codex) || !(settings.AutoUseExpiringResets || settings.AutoUseWhenLow)) return;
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
                    Alerts?.Invoke((UsageAlert[])[new UsageAlert(UsageAlertKind.Reset, "Used an expiring Codex reset",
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
                Alerts?.Invoke((UsageAlert[])[new UsageAlert(UsageAlertKind.Reset, "Used a Codex reset",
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
            return s with { EnabledProviders = UsageProvider.WithEnabled(enabled, provider, on).Select(p => p.Id).ToList() };
        });
    }

    /// <summary>Saves a new sidebar order (from drag and drop); providers not listed keep their place after.</summary>
    public void SetOrder(IEnumerable<UsageProvider> order)
    {
        var ids = order.Select(p => p.Id).ToList();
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

    /// <summary>The cards a dashboard shows, in the user's order, without hidden ones.</summary>
    public List<string> VisibleSections(UsageProvider provider)
    {
        var entry = this[provider];
        var settings = Settings.Current;
        return DashboardSections.Visible(entry.Usage, HasResetCredits(provider), settings.SectionOrderFor(provider.Id),
            settings.HiddenSectionsFor(provider.Id), providerId: provider.Id);
    }

    /// <summary>Codex reset credits, or Claude Code saved resets that still have one left.</summary>
    public bool HasResetCredits(UsageProvider provider) =>
        provider == UsageProvider.Codex ? this[provider].Cache?.Credits is not null || this[provider].Usage?.ResetCreditsAvailable is not null
        : provider == UsageProvider.ClaudeCode && (this[provider].Cache?.SavedResets is { Eligible: true } || this[provider].Cache?.Credits is { AvailableCount: > 0 });
}
