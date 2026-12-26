namespace CodexMeter.Core.Providers;

public enum SignInStyle
{
    Loopback,
    BrowserPoll,
    DeviceCode,
    CodePaste,
    ApiKey,
    NoAccount,
}

public sealed record UsageProvider(string Id, string DisplayName, string AccountName, string VendorName,
    SignInStyle SignIn, string Meters, string SignInSummary)
{
    public string KeyUrl { get; init; } = "";

    public bool AcceptsApiKey { get; init; }

    public bool Inferred { get; init; }

    public bool IsAvailable { get; init; } = true;

    public string BackendName { get; init; } = DisplayName;

    public static readonly UsageProvider Codex = new("codex", "ChatGPT", "ChatGPT", "OpenAI", SignInStyle.Loopback,
        "5-hour and weekly limits, reset credits", "ChatGPT sign-in");
    public static readonly UsageProvider ClaudeCode = new("claude_code", "Claude", "Claude", "Anthropic",
        SignInStyle.Loopback, "5-hour and weekly limits", "Claude sign-in");
    public static readonly UsageProvider GrokBuild = new("cursor", "Grok", "Grok Build", "Grok Build", SignInStyle.BrowserPoll,
        "Weekly limit and extra spend", "Grok Build sign-in (formerly Cursor)")
    { BackendName = "Grok Build" };

    public static readonly UsageProvider Copilot = new("copilot", "Copilot", "GitHub", "GitHub", SignInStyle.DeviceCode,
        "Monthly premium requests and chat", "GitHub sign-in");
    public static readonly UsageProvider Kimi = new("kimi", "Kimi Code", "Kimi", "Moonshot AI", SignInStyle.DeviceCode,
        "5-hour and weekly limits", "Kimi sign-in")
    { KeyUrl = "https://www.kimi.com/code/console", AcceptsApiKey = true };
    public static readonly UsageProvider Factory = new("factory", "Factory", "Factory", "Factory", SignInStyle.DeviceCode,
        "5-hour, weekly and monthly limits", "Factory sign-in");
    public static readonly UsageProvider Grok = new("grok", "Grok", "xAI", "xAI", SignInStyle.DeviceCode,
        "SuperGrok credits for the billing period", "xAI sign-in");
    public static readonly UsageProvider Antigravity = new("antigravity", "Antigravity", "Google", "Google", SignInStyle.Loopback,
        "Gemini and Claude model limits, 5-hour and weekly", "Google sign-in")
    { IsAvailable = Services.AntigravityOAuth.Configured };
    public static readonly UsageProvider Devin = new("devin", "Devin", "Devin", "Cognition", SignInStyle.CodePaste,
        "Daily and weekly quota", "Devin session");
    public static readonly UsageProvider Windsurf = new("windsurf", "Windsurf", "Windsurf", "Cognition", SignInStyle.CodePaste,
        "Daily and weekly quota", "Windsurf token");
    public static readonly UsageProvider Augment = new("augment", "Augment", "Augment", "Augment Code", SignInStyle.CodePaste,
        "Monthly credits", "Augment sign-in");
    public static readonly UsageProvider Cline = new("cline", "Cline", "Cline", "Cline", SignInStyle.DeviceCode,
        "5-hour, weekly and monthly limits", "Cline sign-in");
    public static readonly UsageProvider OpencodeGo = new("opencode_go", "OpenCode", "OpenCode", "OpenCode", SignInStyle.DeviceCode,
        "5-hour, weekly and monthly limits", "OpenCode sign-in")
    { KeyUrl = "https://opencode.ai/auth", AcceptsApiKey = true, BackendName = "OpenCode Go" };
    public static readonly UsageProvider OpencodeFree = new("opencode_free", "OpenCode", "OpenCode", "OpenCode",
        SignInStyle.NoAccount, "Daily free limit reset", "No sign-in")
    { BackendName = "OpenCode Free" };
    public static readonly UsageProvider MiniMax = new("minimax", "MiniMax", "MiniMax", "MiniMax", SignInStyle.DeviceCode,
        "Coding plan prompts per window", "MiniMax sign-in")
    {
        KeyUrl = "https://platform.minimax.io/user-center/basic-information/interface-key",
        AcceptsApiKey = true,
    };
    public static readonly UsageProvider Zai = new("zai", "Z.ai", "Z.ai", "Z.ai", SignInStyle.ApiKey,
        "5-hour and weekly limits", "API key")
    { KeyUrl = "https://z.ai/manage-apikey/apikey-list", AcceptsApiKey = true };
    public static readonly UsageProvider Kiro = new("kiro", "Kiro", "AWS Builder ID", "AWS", SignInStyle.DeviceCode,
        "Monthly credits", "AWS Builder ID");
    public static readonly UsageProvider Amp = new("amp", "Amp", "Amp", "Amp", SignInStyle.ApiKey,
        "Free daily usage, plan usage and credits", "Access token")
    { KeyUrl = "https://ampcode.com/settings", AcceptsApiKey = true };
    public static readonly UsageProvider OpenRouter = new("openrouter", "OpenRouter", "OpenRouter", "OpenRouter", SignInStyle.Loopback,
        "Key limit and credit balance", "OpenRouter sign-in")
    { KeyUrl = "https://openrouter.ai/settings/keys", AcceptsApiKey = true };
    public static readonly UsageProvider Kilo = new("kilo", "Kilo Code", "Kilo", "Kilo", SignInStyle.DeviceCode,
        "Credit balance", "Kilo sign-in")
    { KeyUrl = "https://app.kilo.ai/profile", AcceptsApiKey = true };
    public static readonly UsageProvider Codebuff = new("codebuff", "Codebuff", "Codebuff", "Codebuff", SignInStyle.DeviceCode,
        "Subscription credits", "Codebuff sign-in");
    public static readonly UsageProvider Synthetic = new("synthetic", "Synthetic", "Synthetic", "Synthetic", SignInStyle.ApiKey,
        "Weekly credits and hourly search", "API key")
    { KeyUrl = "https://synthetic.new/billing", AcceptsApiKey = true };
    public static readonly UsageProvider Chutes = new("chutes", "Chutes", "Chutes", "Chutes", SignInStyle.ApiKey,
        "4-hour and monthly subscription caps", "API key")
    { KeyUrl = "https://chutes.ai/app/settings/api-keys", AcceptsApiKey = true };
    public static readonly UsageProvider V0 = new("v0", "v0", "v0", "Vercel", SignInStyle.ApiKey,
        "Monthly credits and rate limits", "API key")
    { KeyUrl = "https://v0.app/settings/keys", AcceptsApiKey = true };
    public static readonly UsageProvider Warp = new("warp", "Warp", "Warp", "Warp", SignInStyle.ApiKey,
        "Monthly credits and add-on credits", "API key")
    { KeyUrl = "https://oz.warp.dev/settings", AcceptsApiKey = true };

    public static readonly UsageProvider Default = Codex;

    public static IReadOnlyList<UsageProvider> All { get; } =
    [
        Codex, ClaudeCode, GrokBuild, Copilot, Kimi, Factory, Grok, Antigravity, Devin, Windsurf, Augment, Cline,
        OpencodeGo, OpencodeFree, MiniMax, Zai, Kiro, Amp, OpenRouter, Kilo, Codebuff, Synthetic, Chutes, V0, Warp,
    ];

    public static IReadOnlyList<UsageProvider> BuiltIns { get; } = [Codex, ClaudeCode, GrokBuild];

    public bool IsBuiltIn => this == Codex || this == ClaudeCode || this == GrokBuild;

    public string SignInLabel => SignIn switch
    {
        SignInStyle.ApiKey => "Add API key",
        SignInStyle.NoAccount => "Turn on " + BackendName,
        _ => "Sign in with " + AccountName,
    };

    public string FamilySignInLabel => SignInKinds(this).Count > 1 ? "Sign in to " + DisplayName : SignInMember(this).SignInLabel;

    public bool HasMeters => Id != "opencode_free";

    public bool HasFreeLimit => Id == "opencode_go";

    public string PickerSummary => ProviderFamily.Primary(this) == GrokBuild
        ? "Weekly limit or SuperGrok credits · Grok Build or xAI sign-in"
        : ProviderFamily.Primary(this) == OpencodeGo
            ? "5-hour, weekly and monthly limits, daily free reset · OpenCode sign-in"
            : $"{Meters} · {SignInSummary}";

    public string FamilyMeters => ProviderFamily.IsMerged(this) ? PickerSummary.Split(" · ")[0] : Meters;

    public string KindSummary => this == GrokBuild ? "Formerly Cursor" : SignInSummary;

    public string KindLabel => $"{BackendName} · {KindSummary}";

    public string SignInAccount => BackendName.StartsWith(AccountName, StringComparison.Ordinal)
        ? $"your {AccountName} account"
        : $"the {AccountName} account you use in {BackendName}";

    public string FamilySignInAccount
    {
        get
        {
            var kinds = SignInKinds(this);
            return kinds.Count < 2 ? SignInMember(this).SignInAccount : $"your {string.Join(" or ", kinds.Select(k => k.AccountName))} account";
        }
    }

    public string SignInIntro
    {
        get
        {
            var member = SignInKinds(this).Count > 1 ? ProviderFamily.Primary(this) : SignInMember(this);
            var limits = member == GrokBuild ? DisplayName + " usage and when it refreshes, plus any extra spend on top of your plan"
                : member == ClaudeCode ? DisplayName + " 5-hour and weekly limits, plus any model-only allocation your plan has"
                : member.BackendName + " " + MidSentence(member.Meters);
            return $"See your {limits}. Sign in with {FamilySignInAccount}. Your tokens stay encrypted on this device.";
        }
    }

    private static string MidSentence(string phrase) =>
        phrase.Length < 2 || phrase.StartsWith("Gemini", StringComparison.Ordinal) || phrase.StartsWith("SuperGrok", StringComparison.Ordinal)
            ? phrase
            : char.ToLowerInvariant(phrase[0]) + phrase[1..];

    public static List<UsageProvider> Connectable(UsageProvider provider, IEnumerable<UsageProvider>? connected)
    {
        var skip = (connected ?? []).ToHashSet();
        return ProviderFamily.Family(provider).Where(m => m.SignIn != SignInStyle.NoAccount && !skip.Contains(m)).ToList();
    }

    public static List<UsageProvider> SignInKinds(UsageProvider provider) =>
        ProviderFamily.ChoosesAccountKind(provider) ? Connectable(provider, null).Where(p => p.IsAvailable).ToList() : [];

    public static UsageProvider SignInMember(UsageProvider provider)
    {
        var members = Connectable(provider, null);
        return members.Count == 0 || members.Contains(provider) ? provider : members[0];
    }

    public override string ToString() => DisplayName;

    public bool Equals(UsageProvider? other) => other is not null && other.Id == Id;

    public override int GetHashCode() => Id.GetHashCode(StringComparison.Ordinal);

    public static UsageProvider Resolve(string? id) => Find(id) ?? Default;

    public static UsageProvider? Find(string? id)
    {
        var normalized = id?.Trim().ToLowerInvariant();
        return All.FirstOrDefault(p => p.Id == normalized);
    }

    public static readonly IReadOnlySet<string> TestedIds = new HashSet<string>(StringComparer.Ordinal)
    {
        "codex", "claude_code", "cursor", "grok", "antigravity", "opencode_free",
    };

    public const string UntestedHeader = "Untested";

    public const string UntestedFooter = "These haven't been checked against a real account yet, so their numbers may be off.";

    public bool IsTested => TestedIds.Contains(Id);

    public static List<UsageProvider> PickerProviders(IEnumerable<UsageProvider> connected, string? query)
    {
        var skip = connected.ToHashSet();
        var needle = (query ?? "").Trim().ToLowerInvariant();
        return ProviderFamily.Shown(All, ProviderFamily.Primary)
            .Where(p => Connectable(p, skip).Any(m => m.IsAvailable) && (needle.Length == 0 || p.Matches(needle)))
            .ToList();
    }

    private bool Matches(string needle) =>
        string.Join(' ', ProviderFamily.Family(this)
                .SelectMany(m => new[] { m.DisplayName, m.BackendName, m.AccountName, m.VendorName, m.Meters, m.SignInSummary })
                .Prepend(PickerSummary))
            .ToLowerInvariant().Contains(needle);

    public static List<UsageProvider> OrderFromIds(IEnumerable<string>? ids)
    {
        var order = new List<UsageProvider>();
        foreach (var id in ids ?? [])
        {
            if (Find(id) is { } provider && !order.Contains(provider)) order.Add(provider);
        }
        order.AddRange(All.Where(p => !order.Contains(p)));
        return order;
    }

    public static List<UsageProvider> EnabledFromIds(IEnumerable<string>? ids, ICollection<UsageProvider> signedIn)
    {
        var set = (ids ?? []).Select(i => i.Trim().ToLowerInvariant()).ToHashSet();
        var enabled = All.Where(p => set.Contains(p.Id)).ToList();
        if (enabled.Count > 0) return enabled;
        var connected = All.Where(signedIn.Contains).ToList();
        return connected.Count > 0 ? connected : [Default];
    }

    public static List<UsageProvider> WithEnabled(IReadOnlyCollection<UsageProvider> enabled, UsageProvider provider, bool on)
    {
        var result = All.Where(p => p == provider ? on : enabled.Contains(p)).ToList();
        return result.Count == 0 ? enabled.ToList() : result;
    }

    public static UsageProvider VisibleSelection(UsageProvider selected, IReadOnlyList<UsageProvider> enabled) =>
        enabled.Count == 0 || enabled.Contains(selected) ? selected : ProviderFamily.MemberIn(enabled, selected) ?? enabled[0];
}
