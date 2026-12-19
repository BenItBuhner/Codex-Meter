using CodexMeter.Core.Auth;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

public sealed class ProviderContext(HttpClient http, ITokenStore tokens, ProviderCacheStore cache, Func<DateTimeOffset>? now = null)
{
    public HttpClient Http { get; } = http;
    public ITokenStore Tokens { get; } = tokens;
    public ProviderCacheStore Cache { get; } = cache;
    public Func<DateTimeOffset> Now { get; } = now ?? (() => DateTimeOffset.UtcNow);
    public Action<string, string>? Log { get; init; }
    public AccountSlots? Accounts { get; init; }
}

public sealed class SignInPrompt(Func<Uri, Task> openBrowser)
{
    public Func<Uri, Task> OpenBrowser { get; } = openBrowser;

    public Func<DeviceCode, Task>? ShowDeviceCode { get; init; }

    public Func<Uri?, string, CancellationToken, Task<string?>>? RequestPaste { get; init; }
}

public sealed record ParkedFetch(UsageSnapshot Snapshot, AuthTokens Tokens, IReadOnlyList<Func<ProviderCacheEntry, ProviderCacheEntry>> Changes);

public abstract class ProviderService(UsageProvider provider, ProviderContext context)
{
    private sealed class ParkedSession(string slotId, AuthTokens tokens)
    {
        public string SlotId { get; } = slotId;
        public AuthTokens Tokens { get; set; } = tokens;
        public List<Func<ProviderCacheEntry, ProviderCacheEntry>> Changes { get; } = [];
    }

    private static readonly AsyncLocal<ParkedSession?> Parked = new();
    private readonly SemaphoreSlim refreshGate = new(1, 1);
    private Task<UsageSnapshot>? activeRefresh;

    public UsageProvider Provider { get; } = provider;
    protected ProviderContext Context { get; } = context;
    protected DateTimeOffset Now => Context.Now();

    public virtual TimeSpan StaleAfter => TimeSpan.FromMinutes(5);

    public virtual TimeSpan BackgroundInterval => TimeSpan.FromMinutes(15);

    public virtual bool SupportsResetCredits => false;

    public Task<AuthTokens?> AccountAsync() => Context.Tokens.LoadAsync(Provider.Id);

    public Task<ProviderCacheEntry?> CachedAsync() => Context.Cache.LoadAsync(Parked.Value?.SlotId ?? Provider.Id);

    public async Task<ParkedFetch> FetchParkedAsync(string slotId, AuthTokens tokens)
    {
        var session = new ParkedSession(slotId, tokens);
        Parked.Value = session;
        try
        {
            var snapshot = (await FetchAsync(tokens).ConfigureAwait(false)).Resolved();
            return new ParkedFetch(snapshot, session.Tokens, session.Changes);
        }
        finally { Parked.Value = null; }
    }

    protected Task<AuthTokens?> LoadTokensAsync() =>
        Parked.Value is { } session ? Task.FromResult<AuthTokens?>(session.Tokens) : Context.Tokens.LoadAsync(Provider.Id);

    protected Task UpdateCacheAsync(Func<ProviderCacheEntry, ProviderCacheEntry> change)
    {
        if (Parked.Value is not { } session) return Context.Cache.UpdateAsync(Provider.Id, change);
        session.Changes.Add(change);
        return Task.CompletedTask;
    }

    public Task<AuthTokens> SignInAsync(Func<Uri, Task> openBrowser, CancellationToken cancellationToken) =>
        SignInAsync(new SignInPrompt(openBrowser), cancellationToken);

    public async Task<AuthTokens> SignInAsync(SignInPrompt prompt, CancellationToken cancellationToken)
    {
        Context.Log?.Invoke("auth", $"{Provider.Id} sign-in started");
        var tokens = await RunSignInAsync(prompt, cancellationToken).ConfigureAwait(false);
        await StoreSignInAsync(tokens).ConfigureAwait(false);
        Context.Log?.Invoke("auth", $"{Provider.Id} sign-in finished");
        return tokens;
    }

    public async Task<AuthTokens> SignInWithApiKeyAsync(string key, CancellationToken cancellationToken)
    {
        var tokens = await RunApiKeySignInAsync(key, cancellationToken).ConfigureAwait(false);
        await StoreSignInAsync(tokens).ConfigureAwait(false);
        Context.Log?.Invoke("auth", $"{Provider.Id} API key saved");
        return tokens;
    }

    private async Task StoreSignInAsync(AuthTokens tokens)
    {
        if (!tokens.IsUsable) throw new ProviderException($"{Provider.BackendName} didn't return a usable sign-in.");
        if (Context.Accounts is { } accounts)
        {
            await accounts.ReceiveSignInAsync(Provider, tokens).ConfigureAwait(false);
            return;
        }
        await Context.Tokens.SaveAsync(Provider.Id, tokens).ConfigureAwait(false);
        await Context.Cache.ClearAsync(Provider.Id).ConfigureAwait(false);
    }

    protected virtual Task<AuthTokens> RunSignInAsync(SignInPrompt prompt, CancellationToken cancellationToken) =>
        RunSignInAsync(prompt.OpenBrowser, cancellationToken);

    protected virtual Task<AuthTokens> RunSignInAsync(Func<Uri, Task> openBrowser, CancellationToken cancellationToken) =>
        throw new ProviderException($"{Provider.BackendName} has no browser sign-in.");

    protected virtual Task<AuthTokens> RunApiKeySignInAsync(string key, CancellationToken cancellationToken) =>
        throw new ProviderException($"{Provider.BackendName} doesn't take an API key.");

    public async Task<UsageSnapshot> RefreshAsync(CancellationToken cancellationToken = default)
    {
        Task<UsageSnapshot> task;
        await refreshGate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (activeRefresh is null || activeRefresh.IsCompleted) activeRefresh = Task.Run(RefreshCoreAsync);
            task = activeRefresh;
        }
        finally { refreshGate.Release(); }
        try
        {
            return await task.WaitAsync(cancellationToken).ConfigureAwait(false);
        }
        finally
        {
            if (task.IsCompleted)
            {
                await refreshGate.WaitAsync(CancellationToken.None).ConfigureAwait(false);
                if (activeRefresh == task) activeRefresh = null;
                refreshGate.Release();
            }
        }
    }

    private async Task<UsageSnapshot> RefreshCoreAsync()
    {
        try
        {
            var tokens = await Context.Tokens.LoadAsync(Provider.Id).ConfigureAwait(false);
            if (tokens is null || !tokens.IsUsable)
                throw new ProviderException(Provider.SignInLabel + " first.", signedOut: true);
            var snapshot = (await FetchAsync(tokens).ConfigureAwait(false)).Resolved();
            await Context.Cache.UpdateAsync(Provider.Id, entry => entry with
            {
                Usage = snapshot,
                LastError = null,
                LastErrorAt = null,
                UpdatedAt = Now,
                NeedsSignIn = false,
                ParkedFailures = 0,
            }).ConfigureAwait(false);
            Context.Log?.Invoke("usage", $"{Provider.Id} refreshed");
            return snapshot;
        }
        catch (Exception error) when (error is not OperationCanceledException)
        {
            var message = error is ProviderException ? error.Message : "Usage refresh failed: " + error.Message;
            await Context.Cache.UpdateAsync(Provider.Id, entry => entry with { LastError = message, LastErrorAt = Now })
                .ConfigureAwait(false);
            Context.Log?.Invoke("usage", $"{Provider.Id} refresh failed: {error.GetType().Name}");
            if (error is ProviderException) throw;
            throw new ProviderException(message, inner: error);
        }
    }

    protected abstract Task<UsageSnapshot> FetchAsync(AuthTokens tokens);

    public virtual async Task SignOutAsync()
    {
        var tokens = await Context.Tokens.LoadAsync(Provider.Id).ConfigureAwait(false);
        await Context.Tokens.DeleteAsync(Provider.Id).ConfigureAwait(false);
        await Context.Cache.ClearAsync(Provider.Id).ConfigureAwait(false);
        if (tokens is not null)
        {
            try { await RevokeAsync(tokens).ConfigureAwait(false); }
            catch (Exception) { }
        }
    }

    protected virtual Task RevokeAsync(AuthTokens tokens) => Task.CompletedTask;

    public async Task ForgetAsync(AuthTokens tokens)
    {
        try { await RevokeAsync(tokens).ConfigureAwait(false); }
        catch (Exception) { }
    }

    protected Task SaveTokensAsync(AuthTokens tokens)
    {
        if (Parked.Value is not { } session) return Context.Tokens.SaveAsync(Provider.Id, tokens);
        session.Tokens = tokens;
        return Task.CompletedTask;
    }

    protected Task<HttpPayload> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken = default) =>
        ProviderHttp.SendAsync(Context.Http, request, cancellationToken);

    protected async Task<AuthTokens> RunLoopbackAsync(LoopbackCallbackServer server, string path, string state,
        Uri authorizeUrl, Func<Uri, Task> openBrowser, Func<string, Task<AuthTokens>> exchange, CancellationToken cancellationToken)
    {
        using var timeout = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken);
        timeout.CancelAfter(TimeSpan.FromMinutes(5));
        await openBrowser(authorizeUrl).ConfigureAwait(false);
        while (true)
        {
            LoopbackRequest request;
            try
            {
                request = await server.AcceptAsync(timeout.Token).ConfigureAwait(false);
            }
            catch (OperationCanceledException) when (!cancellationToken.IsCancellationRequested)
            {
                throw new ProviderException("Sign-in timed out. Start again from the app.");
            }
            using (request)
            {
                if (request.Path != path)
                {
                    await request.RespondAsync(404, "Not found.", false).ConfigureAwait(false);
                    continue;
                }
                if (!Pkce.SecureEquals(state, request["state"]))
                {
                    await request.RespondAsync(400, "The sign-in state did not match. Return to Codex Meter and try again.", false)
                        .ConfigureAwait(false);
                    continue;
                }
                if (request["error"] is { Length: > 0 } error)
                {
                    var message = request["error_description"] is { Length: > 0 } description ? description : error;
                    await request.RespondAsync(400, message, false).ConfigureAwait(false);
                    throw new ProviderException("Sign-in failed: " + message);
                }
                if (request["code"] is not { Length: > 0 } code)
                {
                    await request.RespondAsync(400, "The authorization response did not include a code.", false).ConfigureAwait(false);
                    throw new ProviderException("Sign-in failed because no authorization code was returned.");
                }
                try
                {
                    var tokens = await exchange(code).ConfigureAwait(false);
                    await request.RespondAsync(200, $"Your {Provider.AccountName} account is connected.", true).ConfigureAwait(false);
                    return tokens;
                }
                catch (Exception failure)
                {
                    await request.RespondAsync(500, failure is ProviderException ? failure.Message : "Sign-in failed.", false)
                        .ConfigureAwait(false);
                    throw;
                }
            }
        }
    }
}
