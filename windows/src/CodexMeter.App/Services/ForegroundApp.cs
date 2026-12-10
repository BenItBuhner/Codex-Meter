using System.Collections.Concurrent;
using System.Diagnostics;
using System.Text;
using System.Runtime.InteropServices;
using CodexMeter.Core.Formatting;
using CodexMeter.Core.Providers;

namespace CodexMeter.App.Services;

public sealed partial class ForegroundApp : IDisposable
{
    private const uint EventSystemForeground = 0x0003;
    private const uint WinEventOutOfContext = 0x0000;
    private const uint WinEventSkipOwnProcess = 0x0002;

    private static readonly HashSet<string> Shell = new(StringComparer.OrdinalIgnoreCase)
    {
        "explorer", "ShellExperienceHost", "StartMenuExperienceHost", "SearchHost", "SearchApp", "TextInputHost",
        "LockApp", "Widgets", "ShellHost",
    };

    private const uint ProcessQueryLimitedInformation = 0x1000;

    private static readonly ConcurrentDictionary<string, (string? Product, string? Company)> VersionInfo =
        new(StringComparer.OrdinalIgnoreCase);

    private readonly WinEventProc callback;
    private IntPtr hook;
    private (string Name, string? Path)? front;

    public ForegroundApp()
    {
        callback = OnForegroundChanged;
        hook = SetWinEventHook(EventSystemForeground, EventSystemForeground, IntPtr.Zero, callback, 0, 0,
            WinEventOutOfContext | WinEventSkipOwnProcess);
        front = AppInfo(GetForegroundWindow());
    }

    public event Action? Changed;

    private void OnForegroundChanged(IntPtr hook, uint type, IntPtr window, int objectId, int childId, uint thread, uint time)
    {
        var app = AppInfo(window);
        if (app is null || Shell.Contains(app.Value.Name)) return;
        if (front is { } previous && previous.Name == app.Value.Name && previous.Path == app.Value.Path) return;
        front = app;
        Changed?.Invoke();
    }

    public UsageProvider? ProviderFor(AppMatcher matcher)
    {
        if (front is not { } app) return null;
        if (matcher.TryMatch(app.Name, out var byName)) return byName;
        if (app.Path is null) return null;
        var (product, company) = VersionInfo.GetOrAdd(app.Path, ReadVersionInfo);
        return matcher.ProviderForApp(null, product, company);
    }

    private static (string? Product, string? Company) ReadVersionInfo(string path)
    {
        try
        {
            var info = FileVersionInfo.GetVersionInfo(path);
            return (info.ProductName, info.CompanyName);
        }
        catch (Exception error) when (error is FileNotFoundException or IOException or UnauthorizedAccessException or ArgumentException)
        {
            return (null, null);
        }
    }

    private static (string Name, string? Path)? AppInfo(IntPtr window)
    {
        if (window == IntPtr.Zero) return null;
        GetWindowThreadProcessId(window, out var pid);
        if (pid == 0 || pid == Environment.ProcessId) return null;
        string name;
        try
        {
            using var process = Process.GetProcessById((int)pid);
            name = process.ProcessName;
        }
        catch (Exception error) when (error is ArgumentException or InvalidOperationException or System.ComponentModel.Win32Exception)
        {
            return null;
        }
        return (name, ImagePath(pid));
    }

    private static string? ImagePath(uint pid)
    {
        var handle = OpenProcess(ProcessQueryLimitedInformation, false, pid);
        if (handle == IntPtr.Zero) return null;
        try
        {
            var buffer = new StringBuilder(1024);
            var size = (uint)buffer.Capacity;
            return QueryFullProcessImageName(handle, 0, buffer, ref size) ? buffer.ToString(0, (int)size) : null;
        }
        finally
        {
            CloseHandle(handle);
        }
    }

    public void Dispose()
    {
        if (hook != IntPtr.Zero) UnhookWinEvent(hook);
        hook = IntPtr.Zero;
    }

    private delegate void WinEventProc(IntPtr hook, uint type, IntPtr window, int objectId, int childId, uint thread, uint time);

    [DllImport("user32.dll")]
    private static extern IntPtr SetWinEventHook(uint eventMin, uint eventMax, IntPtr module, WinEventProc callback,
        uint processId, uint threadId, uint flags);

    [DllImport("user32.dll")]
    private static extern bool UnhookWinEvent(IntPtr hook);

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr window, out uint processId);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern IntPtr OpenProcess(uint access, bool inheritHandle, uint processId);

    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode, EntryPoint = "QueryFullProcessImageNameW")]
    private static extern bool QueryFullProcessImageName(IntPtr process, uint flags, StringBuilder name, ref uint size);

    [DllImport("kernel32.dll")]
    private static extern bool CloseHandle(IntPtr handle);
}
