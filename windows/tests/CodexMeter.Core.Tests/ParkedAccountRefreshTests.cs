using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

public class ParkedAccountRefreshTests
{
    private static readonly DateTimeOffset Now = DateTimeOffset.FromUnixTimeSeconds(1_900_000_000);
    private static readonly UsageProvider Claude = UsageProvider.ClaudeCode;

    private sealed class ScriptedService(ProviderContext context) : ProviderService(Claude, context)
    {
        public List<string> Fetched { get; } = [];
        public Func<AuthTokens, UsageSnapshot> Answer { get; set; } = _ => Reading(10, "Team");
        public bool Rotate { get; set; }
        public bool SeesOwnCache { get; private set; }

        protected override async Task<UsageSnapshot> FetchAsync(AuthTokens tokens)
        {
            Fetched.Add(tokens.Email);
            var loaded = await LoadTokensAsync();
            SeesOwnCache = loaded == tokens && (await CachedAsync())?.Usage?.PlanType is null or "Team" or "Max";
            if (Rotate) await SaveTokensAsync(tokens with { AccessToken = "rotated-" + tokens.Email });
            await UpdateCacheAsync(e => e with { CreditsError = "seen " + tokens.Email });
            return Answer(tokens);
        }
    }

    private static AuthTokens Account(string email) => new("access-" + email, "refresh-" + email, "", AuthTokens.NeverExpires, "", email);

    private static UsageSnapshot Reading(int used, string plan, DateTimeOffset? at = null) =>
        new(plan, true, false, new UsageWindow(used, 18_000, 3_600), new UsageWindow(used, 604_800, 86_400), null, null, null, null, null, at ?? Now);

    private static async Task<(AccountSlots Slots, MemoryTokenStore Tokens, ProviderCacheStore Cache, ScriptedService Service, string Slot)> TwoAccountsAsync()
    {
        var tokens = new MemoryTokenStore();
        var cache = new ProviderCacheStore(null);
        var slots = new AccountSlots(tokens, cache, new UsageHistoryStore(null), null);
        var context = new ProviderContext(new HttpClient(), tokens, cache, () => Now) { Accounts = slots };
        await slots.ReceiveSignInAsync(Claude, Account("me@work.example"));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(80, "Team", Now.AddHours(-5)), UpdatedAt = Now.AddHours(-5) });
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        await cache.UpdateAsync(Claude.Id, e => e with { Usage = Reading(40, "Max"), UpdatedAt = Now });
        return (slots, tokens, cache, new ScriptedService(context), AccountSlots.SlotId(Claude.Id, AccountSlots.KeyOf(Account("me@work.example"))));
    }

    [Fact]
    public async Task AParkedAccountIsFetchedWithItsOwnTokensAndKeepsItsOwnSnapshot()
    {
        var (slots, tokens, cache, service, slot) = await TwoAccountsAsync();
        service.Rotate = true;

        Assert.Equal(1, await slots.RefreshParkedAsync(Claude, service, Now));

        Assert.Equal(["me@work.example"], service.Fetched);
        Assert.True(service.SeesOwnCache);
        Assert.Equal("rotated-me@work.example", (await tokens.LoadAsync(slot))!.AccessToken);
        Assert.Equal("access-me@home.example", (await tokens.LoadAsync(Claude.Id))!.AccessToken);
        var parked = (await cache.LoadAsync(slot))!;
        Assert.Equal(10, parked.Usage!.FiveHour!.UsedPercent);
        Assert.Equal(Now, parked.UpdatedAt);
        Assert.Equal("seen me@work.example", parked.CreditsError);
        var active = (await cache.LoadAsync(Claude.Id))!;
        Assert.Equal(40, active.Usage!.FiveHour!.UsedPercent);
        Assert.Null(active.CreditsError);
        var accounts = await slots.AccountsAsync(Claude);
        Assert.Equal([10, 40], accounts.Select(a => a.Snapshot!.FiveHour!.UsedPercent));
        Assert.Equal([true, false], accounts.Select(a => a.Parked));
        Assert.All(accounts, a => Assert.Equal(Claude, a.Backend));
    }

    [Fact]
    public async Task AHealthyParkedAccountIsFetchedAtMostOnceAMinute()
    {
        var (slots, _, _, service, _) = await TwoAccountsAsync();
        Assert.Equal(1, await slots.RefreshParkedAsync(Claude, service, Now));
        Assert.Equal(0, await slots.RefreshParkedAsync(Claude, service, Now.AddSeconds(59)));
        Assert.Single(service.Fetched);
        Assert.Equal(1, await slots.RefreshParkedAsync(Claude, service, Now.AddSeconds(60)));
        Assert.Equal(2, service.Fetched.Count);
        Assert.True(AccountSlots.ParkedFetchDue(Now, null, 0, 0));
    }

    [Fact]
    public async Task ARejectedParkedAccountNeedsSignInAgainAndIsNeverDeleted()
    {
        var (slots, tokens, cache, service, slot) = await TwoAccountsAsync();
        service.Answer = _ => throw new ProviderUnauthorizedException("Claude rejected the saved sign-in.");

        Assert.Equal(1, await slots.RefreshParkedAsync(Claude, service, Now));

        Assert.NotNull(await tokens.LoadAsync(slot));
        var parked = (await slots.AccountsAsync(Claude)).Single(a => a.Parked);
        Assert.True(parked.NeedsSignIn);
        Assert.Equal(PooledUsage.SignInAgain, parked.Subtitle);
        Assert.Equal(80, (await cache.LoadAsync(slot))!.Usage!.FiveHour!.UsedPercent);
        Assert.Equal(PooledUsage.SignInAgain, PooledUsage.LineValue(PooledUsage.Idle([parked.Member])[0], Now));

        Assert.False(await slots.ReceiveSignInAsync(Claude, Account("me@work.example") with { AccessToken = "fresh" }));
        service.Answer = _ => Reading(5, "Team");
        await service.RefreshAsync();
        Assert.DoesNotContain(await slots.AccountsAsync(Claude), a => a.NeedsSignIn);
        Assert.False((await cache.LoadAsync(Claude.Id))!.NeedsSignIn);
    }

    [Fact]
    public async Task AFailedParkedFetchKeepsTheLastSnapshotAndBacksOff()
    {
        var (slots, tokens, cache, service, slot) = await TwoAccountsAsync();
        service.Answer = _ => throw new ProviderException("Couldn't reach the server.");

        Assert.Equal(0, await slots.RefreshParkedAsync(Claude, service, Now, () => 0));

        var entry = (await cache.LoadAsync(slot))!;
        Assert.Equal(80, entry.Usage!.FiveHour!.UsedPercent);
        Assert.Equal(1, entry.ParkedFailures);
        Assert.False(entry.NeedsSignIn);
        Assert.Equal("access-me@work.example", (await tokens.LoadAsync(slot))!.AccessToken);
        Assert.Equal(0, await slots.RefreshParkedAsync(Claude, service, Now.AddMinutes(9), () => 0));
        Assert.Single(service.Fetched);

        service.Answer = _ => Reading(12, "Team", Now.AddMinutes(10));
        Assert.Equal(1, await slots.RefreshParkedAsync(Claude, service, Now.AddMinutes(10), () => 0));
        entry = (await cache.LoadAsync(slot))!;
        Assert.Equal((12, 0), (entry.Usage!.FiveHour!.UsedPercent, entry.ParkedFailures));
    }

    [Fact]
    public async Task ParkingAndBringingBackNeverBlanksAnAccount()
    {
        var (slots, _, cache, service, _) = await TwoAccountsAsync();
        await slots.RefreshParkedAsync(Claude, service, Now);
        var work = AccountSlots.KeyOf(Account("me@work.example"));

        Assert.True(await slots.SwitchAsync(Claude, work));

        Assert.Equal(10, (await cache.LoadAsync(Claude.Id))!.Usage!.FiveHour!.UsedPercent);
        var accounts = await slots.AccountsAsync(Claude);
        Assert.Equal([10, 40], accounts.Select(a => a.Snapshot!.FiveHour!.UsedPercent));
        Assert.Equal([true, false], accounts.Select(a => a.Active));
        var pool = PooledUsage.Build(accounts.Select(a => a.Member), Now);
        Assert.Equal(75, pool.MeterFor(DashboardSections.FiveHour)!.RemainingPercent);
    }

    [Fact]
    public async Task ASingleAccountHasNothingToRefresh()
    {
        var tokens = new MemoryTokenStore();
        var cache = new ProviderCacheStore(null);
        var slots = new AccountSlots(tokens, cache, new UsageHistoryStore(null), null);
        await slots.ReceiveSignInAsync(Claude, Account("me@home.example"));
        var service = new ScriptedService(new ProviderContext(new HttpClient(), tokens, cache, () => Now) { Accounts = slots });
        Assert.Equal(0, await slots.RefreshParkedAsync(Claude, service, Now));
        Assert.Empty(service.Fetched);
    }
}
