using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;

namespace CodexMeter.Core.Services;

public sealed class ProviderHub
{
    private readonly Dictionary<string, ProviderService> services;

    private ProviderHub(Dictionary<string, ProviderService> services, bool demo, ProviderContext context)
    {
        this.services = services;
        IsDemo = demo;
        Context = context;
    }

    public ProviderContext Context { get; }

    public AccountSlots? Accounts => Context.Accounts;

    public bool IsDemo { get; }

    public static ProviderHub Live(ProviderContext context)
    {
        var map = new Dictionary<string, ProviderService>
        {
            [UsageProvider.Codex.Id] = new CodexService(context),
            [UsageProvider.ClaudeCode.Id] = new ClaudeCodeService(context),
            [UsageProvider.GrokBuild.Id] = new GrokBuildService(context),
        };
        foreach (var provider in UsageProvider.All)
        {
            if (AddedProviderService.Create(provider, context) is { } service) map[provider.Id] = service;
        }
        return new ProviderHub(map, false, context);
    }

    public static async Task<ProviderHub> DemoAsync(ProviderContext context, IEnumerable<string>? signedOut = null)
    {
        var skip = (signedOut ?? []).ToHashSet();
        var map = UsageProvider.All.Where(p => p.IsAvailable)
            .ToDictionary(p => p.Id, p => (ProviderService)new DemoProviderService(p, context));
        foreach (var provider in UsageProvider.All.Where(p => p.IsAvailable && !skip.Contains(p.Id)))
            await context.Tokens.SaveAsync(provider.Id, DemoData.Account(provider, context.Now())).ConfigureAwait(false);
        return new ProviderHub(map, true, context);
    }

    public ProviderService this[UsageProvider provider] => services[provider.Id];

    public bool Supports(UsageProvider provider) => services.ContainsKey(provider.Id);

    public IReadOnlyList<UsageProvider> Providers => UsageProvider.All.Where(Supports).ToList();

    public IEnumerable<ProviderService> All => Providers.Select(p => services[p.Id]);

    public async Task<HashSet<UsageProvider>> SignedInAsync()
    {
        var result = new HashSet<UsageProvider>();
        foreach (var service in All)
        {
            if (await service.AccountAsync().ConfigureAwait(false) is { IsUsable: true }) result.Add(service.Provider);
        }
        return result;
    }

    public async Task<ResetConsumeResult> ConsumeResetAsync(UsageProvider provider, string? creditId) => this[provider] switch
    {
        ClaudeCodeService claude => (await claude.UseSavedResetAsync(creditId).ConfigureAwait(false)).ToConsumeResult(),
        DemoProviderService demo when provider != UsageProvider.Codex => await demo.ConsumeResetAsync(creditId).ConfigureAwait(false),
        _ => await ConsumeResetAsync(creditId).ConfigureAwait(false),
    };

    public Task<ResetConsumeResult> ConsumeResetAsync(string? creditId) => this[UsageProvider.Codex] switch
    {
        CodexService live => live.ConsumeResetAsync(creditId),
        DemoProviderService demo => demo.ConsumeResetAsync(creditId),
        _ => Task.FromResult(new ResetConsumeResult(ResetConsumeOutcome.Unknown, 0)),
    };
}
