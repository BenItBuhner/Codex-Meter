using CodexMeter.Core.Models;

namespace CodexMeter.Core.Services;

public static class RefillGuard
{
    public static readonly TimeSpan OnTimeTolerance = TimeSpan.FromMinutes(5);
    public static readonly TimeSpan ConfirmDelay = TimeSpan.FromSeconds(120);
    public static readonly TimeSpan MinConfirmGap = TimeSpan.FromSeconds(90);
    public static readonly TimeSpan HoldExpires = TimeSpan.FromMinutes(30);
    public const int MinRefillUsedPercent = 3;

    public static bool Refilled(UsageWindow before, UsageWindow after) =>
        before.UsedPercent >= MinRefillUsedPercent && after.UsedPercent == 0;

    public static string Noise(UsageSnapshot? previous, UsageSnapshot? current, UsageWindow? before, UsageWindow? after)
    {
        if (previous is null || current is null || before is null || after is null) return "";
        if (RouteChanged(previous, current)) return "route_changed";
        if (BlockedByLonger(current, after) || BlockedByLonger(previous, before)) return "longer_limit_used_up";
        return "";
    }

    public static bool RouteChanged(UsageSnapshot? previous, UsageSnapshot? current) =>
        previous is not null && current is not null
        && ((previous.Weekly is null) != (current.Weekly is null) || (previous.FiveHour is null) != (current.FiveHour is null));

    public static bool BlockedByLonger(UsageSnapshot? snapshot, UsageWindow? window)
    {
        if (snapshot is null || window is null || window.WindowSeconds <= 0) return false;
        UsageWindow?[] main = [snapshot.FiveHour, snapshot.Weekly, snapshot.Monthly];
        if (main.Any(w => ReferenceEquals(w, window))) return main.Any(w => UsedUpLonger(w, window));
        return snapshot.AdditionalLimits.Any(l => UsedUpLonger(l.Primary, window));
    }

    private static bool UsedUpLonger(UsageWindow? other, UsageWindow window) =>
        other is not null && !ReferenceEquals(other, window) && other.WindowSeconds > window.WindowSeconds && other.RemainingPercent <= 0;

    public static string Describe(UsageSnapshot? s)
    {
        if (s is null) return "none";
        var parts = new List<string>();
        void Part(string name, UsageWindow? w)
        {
            if (w is null) return;
            var text = $"{name}={w.UsedPercent}%used";
            if (w.EffectiveResetDate(s.FetchedAt) is { } reset) text += $"/reset+{(long)(reset - s.FetchedAt).TotalMinutes}m";
            parts.Add(text);
        }
        Part("5h", s.FiveHour);
        Part("wk", s.Weekly);
        Part("mo", s.Monthly);
        foreach (var limit in s.AdditionalLimits) Part(limit.Id, limit.Primary);
        parts.Add($"at={s.FetchedAt.ToUnixTimeMilliseconds()}");
        return string.Join(' ', parts);
    }

    public readonly record struct Verdict(bool Hold, DateTimeOffset? HeldSince);

    public static Verdict Check(UsageSnapshot? previous, UsageSnapshot current, DateTimeOffset? heldSince, DateTimeOffset now)
    {
        if (!Suspect(previous, current)) return new(false, null);
        if (Confirms(heldSince, now)) return new(false, null);
        var fresh = heldSince is not { } since || since > now || now - since > HoldExpires;
        return new(true, fresh ? now : heldSince);
    }

    public static bool Confirms(DateTimeOffset? heldSince, DateTimeOffset now) =>
        heldSince is { } since && since <= now && now - since >= MinConfirmGap && now - since <= HoldExpires;

    public static bool Suspect(UsageSnapshot? previous, UsageSnapshot current)
    {
        if (previous is null) return false;
        if (RouteChanged(previous, current)) return true;
        var at = current.FetchedAt;
        if (Suspect(previous, previous.FiveHour, current.FiveHour, at)
            || Suspect(previous, previous.Weekly, current.Weekly, at)
            || Suspect(previous, previous.Monthly, current.Monthly, at)) return true;
        foreach (var now in current.AdditionalLimits)
        {
            if (now.Id.Length == 0) continue;
            var before = previous.AdditionalLimits.FirstOrDefault(l => l.Id == now.Id);
            if (before is not null && Suspect(previous, before.Primary, now.Primary, at)) return true;
        }
        return false;
    }

    public static bool Suspect(UsageSnapshot previous, UsageWindow? before, UsageWindow? after, DateTimeOffset observedAt)
    {
        if (before is null || after is null) return false;
        var refilled = Refilled(before, after);
        var back = before.WindowSeconds > 0 && before.RemainingPercent <= 0 && after.RemainingPercent > 0;
        if (!refilled && !back) return false;
        if (before.EffectiveResetDate(previous.FetchedAt) is not { } due) return back;
        return WellBeforeReset(due, observedAt);
    }

    public static bool WellBeforeReset(DateTimeOffset due, DateTimeOffset observedAt) => due - OnTimeTolerance > observedAt;
}
