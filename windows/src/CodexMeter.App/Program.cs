using Microsoft.UI.Dispatching;
using Microsoft.UI.Xaml;
using Microsoft.Windows.AppLifecycle;

namespace CodexMeter.App;

public static class Program
{
    [STAThread]
    private static int Main(string[] args)
    {
        WinRT.ComWrappersSupport.InitializeComWrappers();
        var options = LaunchOptions.Parse(args);
        if (!options.AllowMultipleInstances)
        {
            var main = AppInstance.FindOrRegisterForKey("CodexMeter.Main");
            if (!main.IsCurrent)
            {
                var activation = AppInstance.GetCurrent().GetActivatedEventArgs();
                Task.Run(() => main.RedirectActivationToAsync(activation).AsTask()).Wait();
                return 0;
            }
            main.Activated += (_, _) => App.Current?.ShowMainWindowFromRedirect();
        }

        Application.Start(_ignored =>
        {
            var context = new DispatcherQueueSynchronizationContext(DispatcherQueue.GetForCurrentThread());
            SynchronizationContext.SetSynchronizationContext(context);
            _ = new App(options);
        });
        return App.ExitCode;
    }
}

public sealed record LaunchOptions(bool Demo, string? ScreenshotDirectory, bool StartHidden, string? Theme, string? Page,
    bool SignedOutDemo)
{
    public string? UpdateFeed { get; init; }

    public string? InstalledVersionOverride { get; init; }

    public string? PerfBudgetFile { get; init; }

    public bool DemoAccounts { get; init; }

    public bool AllowMultipleInstances => Demo || ScreenshotDirectory is not null;

    public static LaunchOptions Parse(string[] args)
    {
        string? Value(string name)
        {
            var index = Array.FindIndex(args, a => string.Equals(a, name, StringComparison.OrdinalIgnoreCase));
            return index >= 0 && index + 1 < args.Length ? args[index + 1] : null;
        }
        bool Flag(string name) => args.Any(a => string.Equals(a, name, StringComparison.OrdinalIgnoreCase));
        var screenshots = Value("--screenshots");
        var feed = Value("--update-feed");
        var perf = Value("--perf-budget");
        var demoAccounts = Flag("--demo-accounts");
        return new LaunchOptions(Flag("--demo") || demoAccounts || screenshots is not null || perf is not null, screenshots, Flag("--minimized"),
            Value("--theme"), Value("--page"), Flag("--demo-signed-out"))
        {
            UpdateFeed = feed,
            InstalledVersionOverride = feed is null ? null : Value("--installed-version"),
            PerfBudgetFile = perf,
            DemoAccounts = demoAccounts,
        };
    }
}
