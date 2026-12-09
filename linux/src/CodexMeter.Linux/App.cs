using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;
using CodexMeter.Core.Updates;
using CodexMeter.Linux.Services;
using CodexMeter.Linux.Views;
using CodexMeter.Linux.Widgets;

namespace CodexMeter.Linux;

/// <summary>
/// The GTK application. It is single-instance (a second launch presents the running window), keeps
/// running in the background when the tray is on, and refreshes usage once a minute.
/// </summary>
public sealed class App
{
    private readonly LaunchOptions options;
    private readonly Adw.Application application;
    private MainWindow? window;
    private TrayIcon? tray;
    private bool started;
    private bool held;

    public App(LaunchOptions options)
    {
        this.options = options;
        Current = this;
        application = Adw.Application.New(AppPaths.AppId,
            options.AllowMultipleInstances ? Gio.ApplicationFlags.NonUnique : Gio.ApplicationFlags.DefaultFlags);
        GLib.Functions.SetApplicationName("Codex Meter");
        application.OnStartup += (_, _) =>
        {
            Style.Install();
            if (Gdk.Display.GetDefault() is { } display)
                Gtk.IconTheme.GetForDisplay(display).AddSearchPath(Path.Combine(AppContext.BaseDirectory, "icons"));
            Gtk.Window.SetDefaultIconName(AppPaths.AppId);
        };
        application.OnActivate += (_, _) => OnActivate();
        AddAction("refresh", () => _ = State?.RefreshAllAsync(force: true));
        AddAction("about", ShowAbout);
        AddAction("quit", Quit);
        application.SetAccelsForAction("app.quit", ["<Control>q"]);
        application.SetAccelsForAction("app.refresh", ["<Control>r", "F5"]);
        AddAction("show", () => window?.ShowAndActivate());
        AddAction("install-update", () =>
        {
            window?.ShowAndActivate();
            window?.OpenUpdates();
            if (State?.Updater is { Status: UpdateStatus.Available } updater) _ = updater.DownloadAndInstallAsync();
        });
    }

    public static App? Current { get; private set; }

    public AppState? State { get; private set; }

    public KeyLocation? KeyLocation { get; private set; }

    public int ExitCode { get; private set; }

    public Adw.Application Application => application;

    private void AddAction(string name, Action action)
    {
        var simple = Gio.SimpleAction.New(name, null);
        simple.OnActivate += (_, _) => action();
        application.AddAction(simple);
    }

    public int Run()
    {
        var code = application.RunWithSynchronizationContext([]);
        return ExitCode != 0 ? ExitCode : code;
    }

    private void OnActivate()
    {
        if (started)
        {
            // A second launch (app menu, autostart, desktop file) brings the window back.
            window?.ShowAndActivate();
            return;
        }
        started = true;
        // Keep the app alive while the asynchronous start-up runs (and later while hidden in the tray).
        application.Hold();
        held = true;
        _ = StartAsync();
    }

    private async Task StartAsync()
    {
        try
        {
            State = await CreateStateAsync();
            await State.InitializeAsync();
            ApplyThemeOverride();
            ApplyTheme();
            State.Settings.Changed += (_, _) => ApplyTheme();

            CreateUpdater();
            window = new MainWindow(application, State);
            var notifier = new Notifier(application, enabled: !State.IsDemo || options.UpdateFeed is not null);
            State.Alerts += alerts => { foreach (var alert in alerts) notifier.Show(alert); };
            if (State.Updater is { } updater)
            {
                updater.UpdateFound += release => notifier.Show(new UsageAlert(UsageAlertKind.Update,
                    $"Codex Meter {release.Version.Normalized} is available",
                    "Install it from Settings → Updates. The download is checked against the release's SHA-256 checksums.",
                    "update"));
                updater.QuitRequested += Quit;
                updater.IsShowingUpdate = () => window?.ShowsUpdate == true;
            }

            if (options.ScreenshotDirectory is null)
            {
                tray = new TrayIcon(State, () => window.ShowAndActivate(), () => _ = State.RefreshAllAsync(force: true), Quit);
                _ = tray.StartAsync();
                try
                {
                    tray.Foreground = ForegroundApp.TryStart();
                }
                catch (Exception error)
                {
                    AppLog.Write("Foreground app tracking unavailable: " + error.Message);
                }
                window.TrayAvailable = () => tray.IsShowing;
                GLib.Functions.TimeoutAddSeconds(GLib.Constants.PRIORITY_DEFAULT, 60, () =>
                {
                    _ = State.BackgroundTickAsync();
                    return true;
                });
            }

            window.ShowInitialPage(options.Page);
            if (options.ScreenshotDirectory is null) window.ShowWhatsNewIfDue();
            var hidden = options.StartHidden && State.Settings.Current.ShowTrayIcon;
            if (!hidden) window.ShowAndActivate();
            else
            {
                // Give the tray a moment to register; with no tray host the window must still appear.
                GLib.Functions.TimeoutAddSeconds(GLib.Constants.PRIORITY_DEFAULT, 5, () =>
                {
                    if (tray is not { IsShowing: true }) window.ShowAndActivate();
                    return false;
                });
            }

            _ = State.RefreshAllAsync(force: false);

            if (options.PerfBudgetFile is { } perfFile)
            {
                // Redraws run at a higher priority than idle work, so this runs once the first frame is drawn.
                GLib.Functions.IdleAdd(GLib.Constants.PRIORITY_DEFAULT_IDLE, () =>
                {
                    _ = ReportPerfBudgetAsync(perfFile, PerfBudget.MillisecondsSinceProcessStart());
                    return false;
                });
            }

            if (options.ScreenshotDirectory is { } directory)
            {
                ExitCode = await new ScreenshotRunner(window, State, directory, options.SignedOutDemo ? "signed-out-" : "").RunAsync();
                Quit();
                return;
            }
            // From now on the window (or the tray) keeps the app running; release the start-up hold
            // unless the tray should keep us alive while the window is closed.
            UpdateHold();
            State.Settings.Changed += (_, _) => UpdateHold();
        }
        catch (Exception error)
        {
            AppLog.Write("Launch failed: " + error);
            ExitCode = 2;
            Quit();
        }
    }

    private async Task ReportPerfBudgetAsync(string path, double firstFrameMilliseconds)
    {
        try
        {
            await PerfBudget.WriteAfterSettleAsync(path, firstFrameMilliseconds);
        }
        catch (Exception error)
        {
            AppLog.Write("Performance budget report failed: " + error);
            ExitCode = 4;
        }
        Quit();
    }

    /// <summary>Holds the application open while "keep running" is on, so hiding the window doesn't quit.</summary>
    private void UpdateHold()
    {
        var settings = State!.Settings.Current;
        var keep = settings.CloseToTray && settings.ShowTrayIcon;
        if (keep && !held) { application.Hold(); held = true; }
        else if (!keep && held) { application.Release(); held = false; }
    }

    /// <summary>The in-app updater; demo mode never checks on its own unless given a test feed.</summary>
    private void CreateUpdater()
    {
        try
        {
            var version = SettingsPage.VersionText().Replace("Version ", "");
            version = version.Contains(' ') ? version[..version.IndexOf(' ')] : version;
            var client = new UpdateClient($"codex-meter-linux-updater/{version}", testFeed: options.UpdateFeed);
            State!.Updater = new DesktopUpdater(client, new LinuxUpdateInstaller(), options.InstalledVersionOverride ?? version,
                () => State.Settings.Current.Updates, change => State.Settings.Update(s => s with { Updates = change(s.Updates) }));
            if (State.IsDemo && options.UpdateFeed is null)
                State.Settings.Update(s => s with { Updates = s.Updates with { AutoCheck = false } });
        }
        catch (Exception error)
        {
            AppLog.Write("Updater unavailable: " + error.Message);
        }
    }

    private static readonly string[] DemoConnected = ["codex", "claude_code", "cursor", "copilot", "kimi", "zai"];

    private async Task<AppState> CreateStateAsync()
    {
        if (options.Demo)
        {
            var demoHistory = new UsageHistoryStore(null);
            var demoTokens = new MemoryTokenStore();
            var demoCache = new ProviderCacheStore(null);
            var context = new ProviderContext(CreateHttpClient(), demoTokens, demoCache)
            {
                Accounts = new AccountSlots(demoTokens, demoCache, demoHistory, null),
            };
            var signedOut = UsageProvider.All.Select(p => p.Id)
                .Where(id => options.SignedOutDemo || !DemoConnected.Contains(id));
            var hub = await ProviderHub.DemoAsync(context, signedOut);
            var settings = new SettingsStore(null);
            var connected = options.SignedOutDemo ? new List<string>() : DemoConnected.Where(id => hub.Providers.Any(p => p.Id == id)).ToList();
            settings.Update(s => s with
            {
                CloseToTray = false,
                OnboardingDone = !options.SignedOutDemo,
                // Demo mode opens on the dashboards; the screenshots open What's new themselves.
                WhatsNewSeen = WhatsNew.Release,
                EnabledProviders = connected.Count > 0 ? connected : s.EnabledProviders,
                ProviderOrder = connected.Concat(s.ProviderOrder).Distinct().ToList(),
            });
            // A few weeks of sample demoHistory so the chart and its highlights have something to show.
            var now = DateTimeOffset.UtcNow;
            foreach (var provider in hub.Providers.Where(p => connected.Contains(p.Id)))
                await demoHistory.SetAsync(provider.Id, DemoData.History(provider, now));
            // --demo-accounts: Codex and Claude Code each have a second (work) account to switch to.
            if (options.DemoAccounts && !options.SignedOutDemo)
            {
                foreach (var provider in hub.Providers.Where(p => p == Core.Providers.UsageProvider.Codex || p == Core.Providers.UsageProvider.ClaudeCode))
                {
                    await context.Accounts.ReceiveSignInAsync(provider, DemoData.WorkAccount(provider, now));
                    await demoCache.UpdateAsync(provider.Id, e => e with { Usage = DemoData.WorkSnapshot(provider, now), UpdatedAt = now });
                    await context.Accounts.SwitchAsync(provider, AccountSlots.KeyOf(DemoData.Account(provider, now)));
                }
            }
            // Demo mode saves nothing: the diagnostic log switch works but keeps no file.
            return new AppState(hub, settings, demoHistory) { Diagnostics = new DiagnosticLog(null) };
        }

        AppPaths.EnsurePrivate(AppPaths.DataDirectory);
        AppPaths.EnsurePrivate(AppPaths.ConfigDirectory);
        AppPaths.EnsurePrivate(AppPaths.CacheDirectory);
        var protector = await Task.Run(() => AesKeyProtector.Open(AppPaths.DataDirectory));
        KeyLocation = protector.Location;
        var diagnostics = new DiagnosticLog(AppPaths.CacheDirectory);
        AppLog.Diagnostics = diagnostics;
        var tokens = new FileTokenStore(AppPaths.DataDirectory, protector);
        var cache = new ProviderCacheStore(AppPaths.CacheDirectory);
        var history = new UsageHistoryStore(AppPaths.DataDirectory);
        var live = new ProviderContext(CreateHttpClient(), tokens, cache)
        { Accounts = new AccountSlots(tokens, cache, history, AppPaths.DataDirectory), Log = (category, message) => AppLog.Write($"[{category}] {message}") };
        // Status feeds and OpenRouter speed figures are public: their own client, no account headers.
        var publicHttp = CreateHttpClient();
        return new AppState(ProviderHub.Live(live), new SettingsStore(Path.Combine(AppPaths.ConfigDirectory, "settings.json")),
            history)
        {
            Models = new ModelDiscoveryStore(AppPaths.CacheDirectory, CreateHttpClient()),
            Status = new ProviderStatusStore(AppPaths.CacheDirectory, publicHttp),
            Speed = new ModelSpeedStore(AppPaths.CacheDirectory, publicHttp),
            Diagnostics = diagnostics,
        };
    }

    private static HttpClient CreateHttpClient()
    {
        var client = ProviderHttp.CreateClient();
        client.DefaultRequestHeaders.UserAgent.Clear();
        var version = typeof(App).Assembly.GetName().Version;
        client.DefaultRequestHeaders.UserAgent.ParseAdd($"codex-meter-linux/{version?.ToString(3) ?? "0"}");
        return client;
    }

    private void ApplyThemeOverride()
    {
        var theme = options.Theme?.ToLowerInvariant() switch
        {
            "light" => AppTheme.Light,
            "dark" => AppTheme.Dark,
            "system" => AppTheme.System,
            _ => (AppTheme?)null,
        };
        if (theme is { } value) State!.Settings.Update(s => s with { Theme = value });
    }

    private void ApplyTheme()
    {
        var scheme = State!.Settings.Current.Theme switch
        {
            AppTheme.Light => Adw.ColorScheme.ForceLight,
            AppTheme.Dark => Adw.ColorScheme.ForceDark,
            _ => Adw.ColorScheme.Default,
        };
        var manager = Adw.StyleManager.GetDefault();
        if (manager.GetColorScheme() != scheme) manager.SetColorScheme(scheme);
    }

    private void ShowAbout()
    {
        var about = Adw.AboutDialog.New();
        about.SetApplicationName("Codex Meter");
        about.SetApplicationIcon(AppPaths.AppId);
        about.SetVersion(SettingsPage.VersionText().Replace("Version ", ""));
        about.SetDeveloperName("Codex Meter contributors");
        about.SetComments("See your Codex, Claude Code and Grok Build usage limits at a glance. Unofficial; not affiliated with OpenAI, Anthropic or SpaceX.");
        about.SetWebsite("https://github.com/BenItBuhner/Codex-Meter");
        about.SetIssueUrl("https://github.com/BenItBuhner/Codex-Meter/issues");
        about.SetLicenseType(Gtk.License.Custom);
        about.SetLicense("See the LICENSE file in the source repository.");
        if (window is not null) about.Present(window.Window);
    }

    public void Quit()
    {
        tray?.Foreground?.Dispose();
        tray?.Dispose();
        tray = null;
        if (window is not null)
        {
            window.AllowClose = true;
            window.Window.Close();
        }
        if (held)
        {
            application.Release();
            held = false;
        }
        application.Quit();
    }
}
