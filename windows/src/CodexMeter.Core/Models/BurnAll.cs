namespace CodexMeter.Core.Models;

/// <summary>
/// "Burn all": a weekly or longer limit that resets soon with a lot left over. At the pace used so far this
/// window, part of the allowance would go unused, so it is worth spending now. Same rule as Android and Apple:
/// the window is a day or longer, at most a quarter of it is left, and the pace so far would still leave at
/// least <see cref="MinUnused"/>% unused at the reset.
/// </summary>
public static class BurnAll
{
    public const string Section = "burn";
    public const string Title = "Burn all";
    /// <summary>The card line on every meter in surplus, on Priority and on the provider's own page.</summary>
    public const string Label = "Surplus to burn";

    public const long MinWindowSeconds = 86_400;
    public const double MaxTimeLeft = 0.25;
    public const int MinUnused = 25;

    /// <summary>The percent that would go unused at the reset at the pace so far, or null when not in surplus.</summary>
    public static int? Surplus(UsageWindow? window, DateTimeOffset fetchedAt, DateTimeOffset now)
    {
        if (window is null || window.WindowSeconds < MinWindowSeconds) return null;
        if (window.EffectiveResetDate(fetchedAt) is not { } resetAt) return null;
        var length = (double)window.WindowSeconds;
        var left = (resetAt - now).TotalSeconds;
        if (left <= 0 || left > length * MaxTimeLeft) return null;
        var elapsed = Math.Max(1, length - left);
        var unused = (int)Math.Floor(window.RemainingPercent - window.UsedPercent * left / elapsed);
        return unused >= MinUnused ? unused : null;
    }

    public static string UnusedText(int surplus) => $"~{surplus}% unused";

    public static string Line(int surplus) => $"{Label} · {UnusedText(surplus)}";
}
