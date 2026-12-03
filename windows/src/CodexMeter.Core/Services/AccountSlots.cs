using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

/// <summary>One of a provider's accounts, as the switcher and Providers list it.</summary>
/// <param name="Key">Stable across sign-ins of the same account (<see cref="AccountSlots.KeyOf"/>).</param>
/// <param name="Label">The email, or how the account is connected ("API key ending 1a2b").</param>
/// <param name="Plan">The plan badge from its last reading, or "".</param>
/// <param name="Active">The account the app shows and refreshes now.</param>
public sealed record ProviderAccount(string Key, string Label, string Plan, bool Active)
{
    /// <summary>"email · Plan", or the label alone.</summary>
    public string Summary => Plan.Length == 0 ? Label : $"{Label} · {Plan}";
}

/// <summary>
/// More than one account per provider, the same design as Android's <c>ProviderAccountSlots</c>.
/// One account at a time is the provider's account: it lives in the usual places (tokens under the
/// provider's id, its cache and history too), so the dashboard, tray, alerts and background refresh
/// follow it without knowing other accounts exist. Every other account is set aside under a slot id
/// of its own (<c>{provider}.acct-{hash}</c>) in the same stores, so its tokens stay encrypted the
/// same way and its numbers, saved resets and history come back exactly as they were left.
/// Switching swaps the two.
/// </summary>
public sealed class AccountSlots(ITokenStore tokens, ProviderCacheStore cache, UsageHistoryStore history, string? directory)
{
    private readonly SemaphoreSlim gate = new(1, 1);
    private readonly Dictionary<string, List<string>> memory = new();

    /// <summary>
    /// What identifies an account across sign-ins: the provider's account id, else the email, else a
    /// fingerprint of the API key. Two pasted keys for the same provider compare by fingerprint.
    /// </summary>
    public static string KeyOf(AuthTokens tokens)
    {
        if (!tokens.IsApiKey && tokens.AccountId.Length > 0) return "id:" + tokens.AccountId;
        if (tokens.Email.Length > 0) return "email:" + tokens.Email.Trim().ToLowerInvariant();
        return "key:" + Fingerprint(tokens.AccessToken);
    }

    private static string Fingerprint(string secret) =>
        Convert.ToHexStringLower(SHA256.HashData(Encoding.UTF8.GetBytes(secret)))[..16];

    /// <summary>The store id a set-aside account lives under.</summary>
    public static string SlotId(string providerId, string key) => $"{providerId}.acct-{Fingerprint(key)[..12]}";

    /// <summary>"you@example.com", or "API key ending 1a2b" for a pasted key.</summary>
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

    // ------------------------------------------------------------------ order file

    private string? OrderPath(string providerId) =>
        directory is null ? null : Path.Combine(directory, $"accounts-{providerId}.json");

    private async Task<List<string>> OrderLockedAsync(string providerId)
    {
        if (memory.TryGetValue(providerId, out var cached)) return cached;
        var order = new List<string>();
        if (OrderPath(providerId) is { } path && File.Exists(path))
        {
            try { order = JsonSerializer.Deserialize<List<string>>(await File.ReadAllBytesAsync(path).ConfigureAwait(false)) ?? order; }
            catch (JsonException) { /* A damaged list starts over; the slots themselves are intact. */ }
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

    // ------------------------------------------------------------------ reading

    /// <summary>
    /// Every account of <paramref name="provider"/> in the order they were added: the active one (if
    /// signed in) and the ones set aside. Empty when the provider has no account.
    /// </summary>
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
                    result.Add(new ProviderAccount(key, LabelOf(provider, active!), PlanOf(provider, await cache.LoadAsync(provider.Id).ConfigureAwait(false)), true));
                    listedActive = true;
                    continue;
                }
                var slot = SlotId(provider.Id, key);
                if (await tokens.LoadAsync(slot).ConfigureAwait(false) is not { IsUsable: true } parked) continue;
                result.Add(new ProviderAccount(key, LabelOf(provider, parked), PlanOf(provider, await cache.LoadAsync(slot).ConfigureAwait(false)), false));
            }
            if (activeKey is not null && !listedActive)
                result.Insert(0, new ProviderAccount(activeKey, LabelOf(provider, active!), PlanOf(provider, await cache.LoadAsync(provider.Id).ConfigureAwait(false)), true));
            return result;
        }
        finally { gate.Release(); }
    }

    // ------------------------------------------------------------------ changing

    /// <summary>
    /// Stores a finished sign-in. Signing in to the account that's already active keeps its numbers;
    /// a different account sets the active one aside first; an account that was set aside earlier
    /// comes back with its numbers and history. Returns whether it was a new account.
    /// </summary>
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
                // Comes back as it was left, with the fresh tokens.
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

    /// <summary>Shows <paramref name="key"/> instead of the active account. False when it's gone.</summary>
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

    /// <summary>
    /// Forgets a set-aside account: its tokens, numbers and history. Returns its tokens so the caller
    /// can revoke them, or null when it wasn't there. The active account is signed out through its
    /// service instead (<see cref="PromoteNextAsync"/> then shows the next one).
    /// </summary>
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

    /// <summary>
    /// After the active account signed out: drops it from the list and shows the next account that
    /// was set aside, if any. Returns whether one took its place.
    /// </summary>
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

    /// <summary>Moves an account's tokens, cache and history from one store id to another.</summary>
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
