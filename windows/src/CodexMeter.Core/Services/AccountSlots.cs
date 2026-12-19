using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

public sealed record ProviderAccount(string Key, string Label, string Plan, bool Active)
{
    public UsageProvider? Backend { get; init; }
    public string Kind { get; init; } = "";
    public bool Parked { get; init; }
    public bool NeedsSignIn { get; init; }
    public UsageSnapshot? Snapshot { get; init; }

    public string Subtitle => NeedsSignIn ? JoinParts(Kind, PooledUsage.SignInAgain) : JoinParts(Kind, Plan);

    public string Summary => Subtitle.Length == 0 ? Label : $"{Label} · {Subtitle}";

    public string MemberId => PooledUsage.MemberId(Backend?.Id ?? "", Key);

    public PooledUsage.Member Member => new(MemberId, Label, Kind, Snapshot, NeedsSignIn);

    private static string JoinParts(params string[] parts) => string.Join(" · ", parts.Where(p => p.Length > 0));
}

public sealed class AccountSlots(ITokenStore tokens, ProviderCacheStore cache, UsageHistoryStore history, string? directory)
{
    public static readonly TimeSpan MinParkedGap = TimeSpan.FromSeconds(60);

    private readonly SemaphoreSlim gate = new(1, 1);
    private readonly Dictionary<string, List<string>> memory = new();

    public static bool ParkedFetchDue(DateTimeOffset now, DateTimeOffset? attemptAt, int failures, double random01) =>
        failures <= 0
            ? attemptAt is not { } last || now - last >= MinParkedGap
            : StatusPollPolicy.ShouldFetch(now, attemptAt, failures, null, true, random01);

    public static string KeyOf(AuthTokens tokens)
    {
        if (!tokens.IsApiKey && tokens.AccountId.Length > 0) return "id:" + tokens.AccountId;
        if (tokens.Email.Length > 0) return "email:" + tokens.Email.Trim().ToLowerInvariant();
        return "key:" + Fingerprint(tokens.AccessToken);
    }

    private static string Fingerprint(string secret) =>
        Convert.ToHexStringLower(SHA256.HashData(Encoding.UTF8.GetBytes(secret)))[..16];

    public static string SlotId(string providerId, string key) => $"{providerId}.acct-{Fingerprint(key)[..12]}";

    public static string LabelOf(UsageProvider provider, AuthTokens tokens)
    {
        if (tokens.Email.Length > 0) return tokens.Email;
        if (tokens.IsApiKey && tokens.AccessToken.Length >= 4) return $"API key ending {tokens.AccessToken[^4..]}";
        return $"{provider.AccountName} account";
    }

    private static string PlanOf(UsageProvider provider, ProviderCacheEntry? entry) =>
        entry?.Usage is not { } usage ? ""
        : provider == UsageProvider.Codex ? Formatting.UsageFormat.PlanLabel(usage.PlanType)
        : usage.PlanType;

    private static ProviderAccount Describe(UsageProvider provider, string key, AuthTokens account, ProviderCacheEntry? entry, bool active) =>
        new(key, LabelOf(provider, account), PlanOf(provider, entry), active)
        {
            Backend = provider,
            Parked = !active,
            NeedsSignIn = !active && entry?.NeedsSignIn == true,
            Snapshot = entry?.Usage,
        };

    public async Task<int> RefreshParkedAsync(UsageProvider provider, ProviderService service, DateTimeOffset now,
        Func<double>? random = null, Action<string, string>? log = null)
    {
        List<string> keys;
        await gate.WaitAsync().ConfigureAwait(false);
        try { keys = (await OrderLockedAsync(provider.Id).ConfigureAwait(false)).ToList(); }
        finally { gate.Release(); }
        var updated = 0;
        foreach (var key in keys)
        {
            if (await RefreshOneAsync(provider, service, key, now, random?.Invoke() ?? Random.Shared.NextDouble(), log).ConfigureAwait(false)) updated++;
        }
        return updated;
    }

    private async Task<bool> RefreshOneAsync(UsageProvider provider, ProviderService service, string key, DateTimeOffset now,
        double random01, Action<string, string>? log)
    {
        var slot = SlotId(provider.Id, key);
        AuthTokens parked;
        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            if (await tokens.LoadAsync(slot).ConfigureAwait(false) is not { IsUsable: true } found) return false;
            var entry = await cache.LoadAsync(slot).ConfigureAwait(false);
            if (!ParkedFetchDue(now, entry?.ParkedAttemptAt, entry?.ParkedFailures ?? 0, random01)) return false;
            parked = found;
            await cache.UpdateAsync(slot, e => e with { ParkedAttemptAt = now }).ConfigureAwait(false);
        }
        finally { gate.Release(); }

        ParkedFetch? fetched = null;
        Exception? failure = null;
        try { fetched = await service.FetchParkedAsync(slot, parked).ConfigureAwait(false); }
        catch (Exception error) when (error is not OperationCanceledException) { failure = error; }

        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            var target = slot;
            if (await tokens.LoadAsync(slot).ConfigureAwait(false) is not { IsUsable: true })
            {
                if (await tokens.LoadAsync(provider.Id).ConfigureAwait(false) is not { IsUsable: true } active || KeyOf(active) != key) return false;
                target = provider.Id;
            }
            if (fetched is not null)
            {
                if (fetched.Tokens != parked) await tokens.SaveAsync(target, fetched.Tokens).ConfigureAwait(false);
                await cache.UpdateAsync(target, e =>
                {
                    foreach (var change in fetched.Changes) e = change(e);
                    return e with
                    {
                        Usage = fetched.Snapshot,
                        LastError = null,
                        LastErrorAt = null,
                        UpdatedAt = now,
                        NeedsSignIn = false,
                        ParkedFailures = 0,
                    };
                }).ConfigureAwait(false);
                return true;
            }
            var rejected = failure is ProviderException { SignedOut: true };
            log?.Invoke("usage", $"{provider.Id} parked account {(rejected ? "needs sign-in" : "refresh failed")}: {failure!.GetType().Name}");
            if (target == slot)
                await cache.UpdateAsync(slot, e => e with { ParkedFailures = e.ParkedFailures + 1, NeedsSignIn = e.NeedsSignIn || rejected }).ConfigureAwait(false);
            return rejected;
        }
        finally { gate.Release(); }
    }

    private string? OrderPath(string providerId) =>
        directory is null ? null : Path.Combine(directory, $"accounts-{providerId}.json");

    private async Task<List<string>> OrderLockedAsync(string providerId)
    {
        if (memory.TryGetValue(providerId, out var cached)) return cached;
        var order = new List<string>();
        if (OrderPath(providerId) is { } path && File.Exists(path))
        {
            try { order = JsonSerializer.Deserialize<List<string>>(await File.ReadAllBytesAsync(path).ConfigureAwait(false)) ?? order; }
            catch (JsonException) { }
        }
        memory[providerId] = order;
        return order;
    }

    private async Task SaveOrderLockedAsync(string providerId, List<string> order)
    {
        memory[providerId] = order;
        if (OrderPath(providerId) is not { } path) return;
        Directory.CreateDirectory(directory!);
        if (order.Count == 0) File.Delete(path);
        else await Storage.WriteAtomicAsync(path, JsonSerializer.SerializeToUtf8Bytes(order)).ConfigureAwait(false);
    }

    public async Task<IReadOnlyList<ProviderAccount>> AccountsAsync(UsageProvider provider)
    {
        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            var active = await tokens.LoadAsync(provider.Id).ConfigureAwait(false);
            var activeKey = active is { IsUsable: true } ? KeyOf(active) : null;
            var order = await OrderLockedAsync(provider.Id).ConfigureAwait(false);
            var result = new List<ProviderAccount>();
            var listedActive = false;
            foreach (var key in order)
            {
                if (key == activeKey)
                {
                    result.Add(Describe(provider, key, active!, await cache.LoadAsync(provider.Id).ConfigureAwait(false), true));
                    listedActive = true;
                    continue;
                }
                var slot = SlotId(provider.Id, key);
                if (await tokens.LoadAsync(slot).ConfigureAwait(false) is not { IsUsable: true } parked) continue;
                result.Add(Describe(provider, key, parked, await cache.LoadAsync(slot).ConfigureAwait(false), false));
            }
            if (activeKey is not null && !listedActive)
                result.Insert(0, Describe(provider, activeKey, active!, await cache.LoadAsync(provider.Id).ConfigureAwait(false), true));
            return result;
        }
        finally { gate.Release(); }
    }

    public async Task<bool> ReceiveSignInAsync(UsageProvider provider, AuthTokens signedIn)
    {
        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            var key = KeyOf(signedIn);
            var order = await OrderLockedAsync(provider.Id).ConfigureAwait(false);
            var active = await tokens.LoadAsync(provider.Id).ConfigureAwait(false);
            if (active is { IsUsable: true } && KeyOf(active) == key)
            {
                await tokens.SaveAsync(provider.Id, signedIn).ConfigureAwait(false);
                if (!order.Contains(key)) { order.Add(key); await SaveOrderLockedAsync(provider.Id, order).ConfigureAwait(false); }
                return false;
            }
            if (active is { IsUsable: true })
            {
                var activeKey = KeyOf(active);
                await MoveLockedAsync(provider.Id, SlotId(provider.Id, activeKey), active).ConfigureAwait(false);
                if (!order.Contains(activeKey)) order.Add(activeKey);
            }
            var slot = SlotId(provider.Id, key);
            var returning = await tokens.LoadAsync(slot).ConfigureAwait(false) is { IsUsable: true };
            if (returning)
            {
                await MoveLockedAsync(slot, provider.Id, signedIn).ConfigureAwait(false);
            }
            else
            {
                await tokens.SaveAsync(provider.Id, signedIn).ConfigureAwait(false);
                await cache.ClearAsync(provider.Id).ConfigureAwait(false);
                await history.ClearAsync(provider.Id).ConfigureAwait(false);
            }
            if (!order.Contains(key)) order.Add(key);
            await SaveOrderLockedAsync(provider.Id, order).ConfigureAwait(false);
            return !returning;
        }
        finally { gate.Release(); }
    }

    public async Task<bool> SwitchAsync(UsageProvider provider, string key)
    {
        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            var slot = SlotId(provider.Id, key);
            if (await tokens.LoadAsync(slot).ConfigureAwait(false) is not { IsUsable: true } target) return false;
            var active = await tokens.LoadAsync(provider.Id).ConfigureAwait(false);
            if (active is { IsUsable: true })
            {
                if (KeyOf(active) == key) return true;
                await MoveLockedAsync(provider.Id, SlotId(provider.Id, KeyOf(active)), active).ConfigureAwait(false);
            }
            await MoveLockedAsync(slot, provider.Id, target).ConfigureAwait(false);
            return true;
        }
        finally { gate.Release(); }
    }

    public async Task<AuthTokens?> RemoveParkedAsync(UsageProvider provider, string key)
    {
        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            var slot = SlotId(provider.Id, key);
            var parked = await tokens.LoadAsync(slot).ConfigureAwait(false);
            await tokens.DeleteAsync(slot).ConfigureAwait(false);
            await cache.ClearAsync(slot).ConfigureAwait(false);
            await history.ClearAsync(slot).ConfigureAwait(false);
            var order = await OrderLockedAsync(provider.Id).ConfigureAwait(false);
            if (order.Remove(key)) await SaveOrderLockedAsync(provider.Id, order).ConfigureAwait(false);
            return parked;
        }
        finally { gate.Release(); }
    }

    public async Task<bool> PromoteNextAsync(UsageProvider provider, string? removedKey)
    {
        await gate.WaitAsync().ConfigureAwait(false);
        try
        {
            var order = await OrderLockedAsync(provider.Id).ConfigureAwait(false);
            if (removedKey is not null) order.Remove(removedKey);
            await SaveOrderLockedAsync(provider.Id, order).ConfigureAwait(false);
            if (await tokens.LoadAsync(provider.Id).ConfigureAwait(false) is { IsUsable: true }) return false;
            foreach (var key in order)
            {
                var slot = SlotId(provider.Id, key);
                if (await tokens.LoadAsync(slot).ConfigureAwait(false) is not { IsUsable: true } next) continue;
                await MoveLockedAsync(slot, provider.Id, next).ConfigureAwait(false);
                return true;
            }
            return false;
        }
        finally { gate.Release(); }
    }

    private async Task MoveLockedAsync(string from, string to, AuthTokens accountTokens)
    {
        var entry = await cache.LoadAsync(from).ConfigureAwait(false);
        var samples = await history.LoadAsync(from).ConfigureAwait(false);
        await tokens.SaveAsync(to, accountTokens).ConfigureAwait(false);
        if (entry is null) await cache.ClearAsync(to).ConfigureAwait(false);
        else await cache.UpdateAsync(to, _ => entry).ConfigureAwait(false);
        await history.SetAsync(to, samples).ConfigureAwait(false);
        await tokens.DeleteAsync(from).ConfigureAwait(false);
        await cache.ClearAsync(from).ConfigureAwait(false);
        await history.ClearAsync(from).ConfigureAwait(false);
    }
}
