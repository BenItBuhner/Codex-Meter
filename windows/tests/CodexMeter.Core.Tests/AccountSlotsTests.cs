using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

/// <summary>Several accounts per provider: the same slot-swap behaviour as Android's ProviderAccountSlotsTest.</summary>
public sealed class AccountSlotsTests : IDisposable
{
    private static readonly DateTimeOffset Now = DateTimeOffset.FromUnixTimeSeconds(1_900_000_000);
    private readonly string dir = Directory.CreateTempSubdirectory("slots").FullName;

    public void Dispose() => Directory.Delete(dir, recursive: true);

    private static AuthTokens Account(string email, string id = "") =>
        new("access-" + email, "refresh-" + email, "", AuthTokens.NeverExpires, id, email);

    private static UsageSnapshot Reading(int used, string plan) =>
        new(plan, true, false, new UsageWindow(used, 18_000, 3_600), new UsageWindow(used, 604_800, 86_400), null, null, null, null, null, Now);

    private (AccountSlots Slots, FileTokenStore Tokens, ProviderCacheStore Cache, UsageHistoryStore History) Fresh()
    {
        var tokens = new FileTokenStore(dir, new PassthroughProtector());
        var cache = new ProviderCacheStore(dir);
        var history = new UsageHistoryStore(dir);
        return (new AccountSlots(tokens, cache, history, dir), tokens, cache, history);
    }

    private static readonly UsageProvider Claude = UsageProvider.ClaudeCode;

    [Fact]
    public async Task SecondSignInSetsTheFirstAsideWithItsNumbersAndHistory()
    {
        var (slots, tokens, cache, history) = Fresh();
        Assert.True(await slots.ReceiveSignInAsync(Claude, Account("me@home.example")));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(40, "Max") });
        await history.RecordAsync(Claude.Id, Reading(40, "Max"));

        Assert.True(await slots.ReceiveSignInAsync(Claude, Account("me@work.example")));

        Assert.Equal("me@work.example", (await tokens.LoadAsync(Claude.Id))!.Email);
        Assert.Null(await cache.LoadAsync(Claude.Id));
        Assert.True((await history.LoadAsync(Claude.Id)).IsEmpty);
        var accounts = await slots.AccountsAsync(Claude);
        Assert.Equal(["me@home.example", "me@work.example"], accounts.Select(a => a.Label));
        Assert.Equal([false, true], accounts.Select(a => a.Active));
        Assert.Equal("Max", accounts[0].Plan);
    }

    [Fact]
    public async Task SwitchingBringsEachAccountBackAsItWasLeft()
    {
        var (slots, tokens, cache, history) = Fresh();
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(40, "Max") });
        await history.RecordAsync(Claude.Id, Reading(40, "Max"));
        await slots.ReceiveSignInAsync(Claude, Account("me@work.example"));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(10, "Team") });

        var home = AccountSlots.KeyOf(Account("me@home.example"));
        Assert.True(await slots.SwitchAsync(Claude, home));

        Assert.Equal("me@home.example", (await tokens.LoadAsync(Claude.Id))!.Email);
        Assert.Equal(40, (await cache.LoadAsync(Claude.Id))!.Usage!.FiveHour!.UsedPercent);
        Assert.False((await history.LoadAsync(Claude.Id)).IsEmpty);

        // A fresh set of stores (an app restart) sees the same thing.
        var (again, _, cacheAgain, _) = Fresh();
        var accounts = await again.AccountsAsync(Claude);
        Assert.Equal([true, false], accounts.Select(a => a.Active));
        Assert.Equal("Team", accounts[1].Plan);
        Assert.True(await again.SwitchAsync(Claude, accounts[1].Key));
        Assert.Equal(10, (await cacheAgain.LoadAsync(Claude.Id))!.Usage!.FiveHour!.UsedPercent);
    }

    [Fact]
    public async Task SigningInAgainToTheSameAccountKeepsItsNumbers()
    {
        var (slots, _, cache, _) = Fresh();
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(40, "Max") });
        Assert.False(await slots.ReceiveSignInAsync(Claude, Account("ME@home.example") with { AccessToken = "new" }));
        Assert.NotNull((await cache.LoadAsync(Claude.Id))!.Usage);
        Assert.Single(await slots.AccountsAsync(Claude));
    }

    [Fact]
    public async Task ReturningAccountComesBackWithItsHistory()
    {
        var (slots, tokens, _, history) = Fresh();
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await history.RecordAsync(Claude.Id, Reading(40, "Max"));
        await slots.ReceiveSignInAsync(Claude, Account("me@work.example"));
        Assert.False(await slots.ReceiveSignInAsync(Claude, Account("me@home.example") with { AccessToken = "fresh" }));
        Assert.Equal("fresh", (await tokens.LoadAsync(Claude.Id))!.AccessToken);
        Assert.False((await history.LoadAsync(Claude.Id)).IsEmpty);
        Assert.Equal(2, (await slots.AccountsAsync(Claude)).Count);
    }

    [Fact]
    public async Task RemovingASetAsideAccountLeavesTheShownOne()
    {
        var (slots, tokens, _, _) = Fresh();
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await slots.ReceiveSignInAsync(Claude, Account("me@work.example"));
        var removed = await slots.RemoveParkedAsync(Claude, AccountSlots.KeyOf(Account("me@home.example")));
        Assert.Equal("me@home.example", removed!.Email);
        Assert.Equal("me@work.example", (await tokens.LoadAsync(Claude.Id))!.Email);
        Assert.Equal(["me@work.example"], (await slots.AccountsAsync(Claude)).Select(a => a.Label));
        Assert.Empty(Directory.GetFiles(dir, "*acct-*"));
    }

    [Fact]
    public async Task SigningOutTheShownAccountShowsTheNextOne()
    {
        var (slots, tokens, cache, _) = Fresh();
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(40, "Max") });
        await slots.ReceiveSignInAsync(Claude, Account("me@work.example"));
        // What the service's sign-out does to the shown account.
        await tokens.DeleteAsync(Claude.Id);
        await cache.ClearAsync(Claude.Id);

        Assert.True(await slots.PromoteNextAsync(Claude, AccountSlots.KeyOf(Account("me@work.example"))));
        Assert.Equal("me@home.example", (await tokens.LoadAsync(Claude.Id))!.Email);
        Assert.Equal(40, (await cache.LoadAsync(Claude.Id))!.Usage!.FiveHour!.UsedPercent);
        Assert.Equal(["me@home.example"], (await slots.AccountsAsync(Claude)).Select(a => a.Label));

        await tokens.DeleteAsync(Claude.Id);
        Assert.False(await slots.PromoteNextAsync(Claude, AccountSlots.KeyOf(Account("me@home.example"))));
        Assert.Empty(await slots.AccountsAsync(Claude));
    }

    [Fact]
    public async Task ProvidersKeepTheirAccountsApart()
    {
        var (slots, _, _, _) = Fresh();
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await slots.ReceiveSignInAsync(Claude, Account("me@work.example"));
        await slots.ReceiveSignInAsync(UsageProvider.Codex, Account("me@home.example", "acct_1"));
        Assert.Equal(2, (await slots.AccountsAsync(Claude)).Count);
        Assert.Single(await slots.AccountsAsync(UsageProvider.Codex));
    }

    [Fact]
    public void KeysPreferIdThenEmailThenKeyFingerprint()
    {
        Assert.Equal("id:acct_1", AccountSlots.KeyOf(Account("a@b.c", "acct_1")));
        Assert.Equal("email:a@b.c", AccountSlots.KeyOf(Account("A@B.c ")));
        var keyA = new AuthTokens("sk-aaaa1111", "sk-aaaa1111", "", AuthTokens.NeverExpires, AuthTokens.ApiKeyAccount);
        var keyB = keyA with { AccessToken = "sk-bbbb2222" };
        Assert.StartsWith("key:", AccountSlots.KeyOf(keyA));
        Assert.NotEqual(AccountSlots.KeyOf(keyA), AccountSlots.KeyOf(keyB));
        Assert.Equal("API key ending 1111", AccountSlots.LabelOf(UsageProvider.ClaudeCode, keyA));
    }

    [Fact]
    public async Task DemoSignInAddsAWorkAccountWithItsOwnNumbers()
    {
        var tokens = new MemoryTokenStore();
        var cache = new ProviderCacheStore(null);
        var history = new UsageHistoryStore(null);
        var context = new ProviderContext(new HttpClient(), tokens, cache, () => Now) { Accounts = new AccountSlots(tokens, cache, history, null) };
        var service = new DemoProviderService(Claude, context);
        await service.SignInAsync(_ => Task.CompletedTask, CancellationToken.None);
        var personal = await service.RefreshAsync();
        await service.SignInAsync(_ => Task.CompletedTask, CancellationToken.None);
        var work = await service.RefreshAsync();
        Assert.NotEqual(personal.FiveHour!.UsedPercent, work.FiveHour!.UsedPercent);
        Assert.Equal(["alex@example.com", "alex@work.example"], (await context.Accounts.AccountsAsync(Claude)).Select(a => a.Label));
    }
}
