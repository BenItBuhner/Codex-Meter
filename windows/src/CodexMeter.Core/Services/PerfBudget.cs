using System.Diagnostics;
using System.Globalization;

namespace CodexMeter.Core.Services;

public static class PerfBudget
{
    public static readonly TimeSpan SettleTime = TimeSpan.FromSeconds(5);

    public static double MillisecondsSinceProcessStart(DateTime? now = null)
    {
        using var process = Process.GetCurrentProcess();
        return ((now ?? DateTime.Now) - process.StartTime).TotalMilliseconds;
    }

    public static string Report(double firstFrameMilliseconds, long workingSetBytes) =>
        string.Create(CultureInfo.InvariantCulture,
            $"first_frame_ms={Math.Round(firstFrameMilliseconds)}\nworking_set_mb={workingSetBytes / 1048576.0:F1}\n");

    public static async Task WriteAfterSettleAsync(string path, double firstFrameMilliseconds)
    {
        await Task.Delay(SettleTime);
        using var process = Process.GetCurrentProcess();
        process.Refresh();
        await File.WriteAllTextAsync(path, Report(firstFrameMilliseconds, process.WorkingSet64));
    }
}
