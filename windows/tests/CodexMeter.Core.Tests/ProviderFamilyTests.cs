using CodexMeter.Core.Formatting;
using CodexMeter.Core.Models;
using CodexMeter.Core.Providers;
using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

public class ProviderFamilyTests
{
    private static readonly UsageProvider Codex = UsageProvider.Codex, Claude = UsageProvider.ClaudeCode, Build = UsageProvider.GrokBuild,
        Grok = UsageProvider.Grok, Go = UsageProvider.OpencodeGo, Free = UsageProvider.OpencodeFree;

    [Fact]
    public void GrokAndOpenCodeAreFamiliesAndEveryBackendKeepsItsId()
    {
        Assert.Equal([Build, Grok], ProviderFamily.Family(Build));
        Assert.Equal([Build, Grok], ProviderFamily.Family(Grok));
        Assert.Equal([Go, Free], ProviderFamily.Family(Free));
        Assert.Equal([Codex], ProviderFamily.Family(Codex));
        Assert.Equal(Build, ProviderFamily.Primary(Grok));
        Assert.Equal(Go, ProviderFamily.Primary(Free));
        Assert.Equal(Claude, ProviderFamily.Primary(Claude));
        Assert.Equal(["grok", "grok", "opencode", "codex"], new[] { Build, Grok, Free, Codex }.Select(ProviderFamily.Id));
        Assert.True(ProviderFamily.Same(Build, Grok));
        Assert.False(ProviderFamily.Same(Grok, Go));
        Assert.False(ProviderFamily.Same(null, Go));
        foreach (var provider in UsageProvider.All)
        {
            Assert.Contains(provider, ProviderFamily.Family(provider));
            Assert.Equal(provider, UsageProvider.Find(provider.Id));
        }
    }

    [Fact]
    public void FamiliesShareADisplayNameAndBackendsKeepTheirOwn()
    {
        Assert.Equal(["Grok", "Grok", "OpenCode", "OpenCode"], new[] { Build, Grok, Go, Free }.Select(p => p.DisplayName));
        Assert.Equal(["Grok Build", "Grok", "OpenCode Go", "OpenCode Free"], new[] { Build, Grok, Go, Free }.Select(p => p.BackendName));
        Assert.Equal(["cursor", "grok", "opencode_go", "opencode_free"], new[] { Build, Grok, Go, Free }.Select(p => p.Id));
        foreach (var provider in UsageProvider.All.Where(p => !ProviderFamily.IsMerged(p)))
            Assert.Equal(provider.DisplayName, provider.BackendName);
    }

    [Fact]
    public void ListsShowEachFamilyOnceAtItsFirstMember()
    {
        Assert.Equal([Codex, Build, Claude, Free], ProviderFamily.Shown([Codex, Build, Claude, Grok, Free, Go]));
        Assert.Equal([Build, Codex], ProviderFamily.Shown([Grok, Codex, Build], _ => Build));
        Assert.Equal([Grok, Codex], ProviderFamily.Shown([Grok, Codex], _ => Claude));
        var once = ProviderFamily.Shown([Codex, Build, Grok, Go, Free]);
        Assert.Equal(once, ProviderFamily.Shown(once));
        Assert.Empty(ProviderFamily.Shown(null));
        Assert.Equal([Grok, Build, Codex, Go, Free], ProviderFamily.Expanded([Grok, Codex, Go]));
        Assert.Equal([Grok, Codex, Go], ProviderFamily.Shown(ProviderFamily.Expanded([Grok, Codex, Go])));
        Assert.Equal(Grok, ProviderFamily.MemberIn([Codex, Grok], Build));
        Assert.Null(ProviderFamily.MemberIn([Codex], Build));
        Assert.Equal(Grok, ProviderFamily.MemberIn([Build, Grok], Grok));
    }

    [Fact]
    public void ShownMemberDefaultsToTheSignedInOneAndASavedChoiceWins()
    {
        var order = UsageProvider.OrderFromIds(null);
        var grokFirst = UsageProvider.OrderFromIds(["grok", "cursor"]);
        Assert.Equal(Build, ProviderFamily.ShownMember(Grok, null, [], order));
        Assert.Equal(Grok, ProviderFamily.ShownMember(Build, null, [Grok], order));
        Assert.Equal(Build, ProviderFamily.ShownMember(Grok, null, [Build], grokFirst));
        Assert.Equal(Build, ProviderFamily.ShownMember(Grok, null, [Build, Grok], order));
        Assert.Equal(Grok, ProviderFamily.ShownMember(Build, null, [Build, Grok], grokFirst));
        Assert.Equal(Grok, ProviderFamily.ShownMember(Build, "grok", [Build, Grok], order));
        Assert.Equal(Build, ProviderFamily.ShownMember(Build, "grok", [Build], order));
        Assert.Equal(Grok, ProviderFamily.ShownMember(Build, "grok", [], order));
        Assert.Equal(Grok, ProviderFamily.ShownMember(Build, "codex", [Grok], order));
        Assert.Equal(Go, ProviderFamily.ShownMember(Free, "opencode_free", [Free], order));
        Assert.Equal(Codex, ProviderFamily.ShownMember(Codex, "grok", null, null));
    }

    [Fact]
    public void EnabledListsSavedWithBothIdsCollapseAndStayCollapsed()
    {
        var settings = new AppSettings
        {
            EnabledProviders = ["codex", "cursor", "grok", "opencode_free", "claude_code"],
            ProviderOrder = ["claude_code", "grok", "codex", "opencode_free", "cursor", "opencode_go"],
        };
        UsageProvider[] signedIn = [Build, Grok, Free];
        var order = UsageProvider.OrderFromIds(settings.ProviderOrder);
        var enabled = UsageProvider.EnabledFromIds(settings.EnabledProviders, signedIn);
        var stored = order.Where(enabled.Contains).ToList();
        var tabs = ProviderFamily.Shown(stored, m => ProviderFamily.ShownMember(m, settings, signedIn));
        Assert.Equal([Claude, Grok, Codex, Go], tabs);
        Assert.Equal(tabs, ProviderFamily.Shown(tabs, m => ProviderFamily.ShownMember(m, settings, signedIn)));
        Assert.True(ProviderFamily.ContainsFamily([Free], Go));
        Assert.True(ProviderFamily.ContainsFamily([Grok], Build));
        Assert.False(ProviderFamily.ContainsFamily([Codex], Build));

        Assert.Equal([Codex], ProviderFamily.WithEnabled([Codex, Build, Grok], Grok, false));
        Assert.Equal([Codex, Build, Grok], ProviderFamily.WithEnabled([Codex, Grok], Build, true));
        Assert.Empty(ProviderFamily.WithEnabled([Build, Grok], Build, false));
        Assert.Equal([Codex], ProviderFamily.WithEnabled([Codex, Claude], Claude, false));
    }

    [Fact]
    public void ReorderingKeepsEveryBackendStoredSideBySide()
    {
        var saved = UsageProvider.OrderFromIds(["grok", "codex", "cursor"]);
        var rows = ProviderFamily.Shown(saved, _ => Build);
        Assert.Equal([Build, Codex], rows.Take(2));
        Assert.DoesNotContain(Grok, rows);
        Assert.Contains(Go, rows);
        Assert.DoesNotContain(Free, rows);
        var moved = rows.ToList();
        moved.Insert(0, Codex);
        moved.RemoveAt(2);
        var stored = ProviderFamily.Expanded(moved);
        Assert.Equal(UsageProvider.All.Count, stored.Count);
        Assert.Equal(stored.IndexOf(Build) + 1, stored.IndexOf(Grok));
        Assert.Equal(moved, ProviderFamily.Shown(UsageProvider.OrderFromIds(stored.Select(p => p.Id)), _ => Build));
    }

    [Fact]
    public void ASavedPageOfEitherMemberOpensTheFamily()
    {
        Assert.Equal(Build, UsageProvider.VisibleSelection(Grok, [Codex, Build]));
        Assert.Equal(Go, UsageProvider.VisibleSelection(Free, [Codex, Go]));
        Assert.Equal(Codex, UsageProvider.VisibleSelection(Grok, [Codex, Claude]));
        Assert.Equal(Claude, UsageProvider.VisibleSelection(Claude, [Codex, Claude]));
        foreach (var id in new[] { "cursor", "grok", "opencode_go", "opencode_free" })
            Assert.NotNull(ProviderFamily.FromFamilyId(id));
        Assert.Equal(Go, ProviderFamily.FromFamilyId("opencode"));
        Assert.Null(ProviderFamily.FromFamilyId("nope"));
    }

    [Fact]
    public void PickingTheOtherGrokKindIsRememberedAndMovesTheSelectedPage()
    {
        var settings = new AppSettings { SelectedProvider = "cursor" };
        var next = ProviderFamily.WithShown(settings, Grok);
        Assert.Equal("grok", next.FamilyShown["grok"]);
        Assert.Equal("grok", next.SelectedProvider);
        Assert.Equal(Grok, ProviderFamily.ShownMember(Build, next, [Build, Grok]));
        Assert.Equal(Build, ProviderFamily.ShownMember(Grok, next, [Build]));
        Assert.Same(settings, ProviderFamily.WithShown(settings, Codex));
        Assert.Equal("codex", ProviderFamily.WithShown(settings with { SelectedProvider = "codex" }, Grok).SelectedProvider);
    }

    [Fact]
    public void TheAllViewIsStoredPerFamily()
    {
        var settings = ProviderFamily.WithViewAll(new AppSettings(), Grok, true);
        Assert.True(ProviderFamily.IsViewAll(settings, Build));
        Assert.False(ProviderFamily.IsViewAll(settings, Codex));
        Assert.Same(settings, ProviderFamily.WithViewAll(settings, Build, true));
        Assert.False(ProviderFamily.IsViewAll(ProviderFamily.WithViewAll(settings, Build, false), Grok));
    }

    [Fact]
    public void AddAccountListsEachFamilyOnceAndGrokAsksWhichSignIn()
    {
        var all = UsageProvider.PickerProviders([], "");
        Assert.Contains(Build, all);
        Assert.DoesNotContain(Grok, all);
        Assert.Contains(Go, all);
        Assert.DoesNotContain(Free, all);
        Assert.True(Build.IsTested);
        Assert.Contains(Build, UsageProvider.PickerProviders([Build], ""));
        Assert.DoesNotContain(Build, UsageProvider.PickerProviders([Build, Grok], ""));
        Assert.DoesNotContain(Go, UsageProvider.PickerProviders([Go], ""));
        Assert.Contains(Go, UsageProvider.PickerProviders([Free], ""));
        foreach (var query in new[] { "xai", "cursor", "supergrok" }) Assert.Equal([Build], UsageProvider.PickerProviders([], query));
        Assert.Equal([Go], UsageProvider.PickerProviders([], "daily free"));
        Assert.Equal([Build, Grok], UsageProvider.SignInKinds(Grok));
        Assert.Empty(UsageProvider.SignInKinds(Go));
        Assert.Empty(UsageProvider.SignInKinds(Codex));
        Assert.Equal([Go], UsageProvider.Connectable(Free, null));
        Assert.Equal(Go, UsageProvider.SignInMember(Free));
        Assert.Equal("Grok Build · Formerly Cursor", Build.KindLabel);
        Assert.Equal("Grok · xAI sign-in", Grok.KindLabel);
        Assert.Equal("Sign in to Grok", Build.FamilySignInLabel);
        Assert.Equal("Sign in with OpenCode", Go.FamilySignInLabel);
        Assert.Equal("Sign in with OpenCode", Free.FamilySignInLabel);
        Assert.Equal("Sign in with ChatGPT", Codex.FamilySignInLabel);
        Assert.Equal("your Grok Build or xAI account", Grok.FamilySignInAccount);
        Assert.Equal(Claude.SignInAccount, Claude.FamilySignInAccount);
    }

    [Fact]
    public void SignedOutPromptsNameTheBackendAndItsAccount()
    {
        Assert.Equal("See your OpenCode Go 5-hour, weekly and monthly limits. Sign in with your OpenCode account. "
            + "Your tokens stay encrypted on this device.", Go.SignInIntro);
        Assert.StartsWith("See your Grok usage and when it refreshes", Build.SignInIntro);
        Assert.Contains("Sign in with your Grok Build or xAI account.", Build.SignInIntro);
        Assert.StartsWith("See your Antigravity Gemini and Claude model limits", UsageProvider.Antigravity.SignInIntro);
        Assert.Contains("Sign in with the GitHub account you use in Copilot.", UsageProvider.Copilot.SignInIntro);
        Assert.StartsWith("See your Claude 5-hour and weekly limits, plus any model-only allocation your plan has.", Claude.SignInIntro);
    }

    [Fact]
    public void AppsMappedToEitherBackendKeepTheirRowsAndResolveToTheSignedInSibling()
    {
        var settings = AppMappings.Set(AppMappings.Set(new AppSettings(), "Example Cursor", Build), "Example OpenCode", Free);
        var rules = AppMappings.Resolve(settings);
        Assert.Equal(Grok, rules.Single(r => r.App == "Grok").Provider);
        Assert.Equal(Build, rules.Single(r => r.App == "Grok Build").Provider);
        Assert.Equal(Build, rules.Single(r => r.App == "Cursor").Provider);
        Assert.Equal(Build, rules.Single(r => r.App == "Example Cursor").Provider);
        Assert.Equal(Free, rules.Single(r => r.App == "Example OpenCode").Provider);
        Assert.All(rules.Where(r => ProviderFamily.Same(r.Provider, Build)), r => Assert.Equal("Grok", r.Provider.DisplayName));

        var matcher = new AppMatcher(rules);
        Assert.Equal(Grok, LiveUsage.ChooseProvider("codex", matcher.ProviderForApp("Cursor"), [Codex, Grok]));
        Assert.Equal(Build, LiveUsage.ChooseProvider("codex", matcher.ProviderForApp("Grok"), [Codex, Build]));
        Assert.Equal(Go, LiveUsage.ChooseProvider("codex", matcher.ProviderForApp("Example OpenCode"), [Codex, Go]));
        Assert.Equal(Codex, LiveUsage.ChooseProvider("codex", matcher.ProviderForApp("Cursor"), [Codex, Claude]));
        Assert.Contains(AppMappings.Shown(rules, [Grok]), r => r.App == "Cursor");
        Assert.DoesNotContain(AppMappings.Shown(rules, [Codex]), r => r.App == "Cursor");
    }

    [Theory]
    [InlineData("cursor")]
    [InlineData("grok")]
    public void ASavedTrayProviderOfEitherMemberShowsTheFamily(string saved)
    {
        Assert.Equal(Build, LiveUsage.ChooseProvider(saved, null, [Codex, Build]));
        Assert.Equal(Grok, LiveUsage.ChooseProvider(saved, null, [Codex, Grok]));
        Assert.Equal(Go, LiveUsage.ChooseProvider("opencode_free", null, [Codex, Go]));
        Assert.Equal(Codex, LiveUsage.ChooseProvider(saved, null, [Codex, Claude]));
    }

    [Fact]
    public void GrokDrawsTheGrokBuildLogoUntilTheOtherIsChosen()
    {
        Assert.Equal(ProviderFamily.LogoGrokBuild, ProviderFamily.Logo(null));
        Assert.Equal(ProviderFamily.LogoGrokBuild, ProviderFamily.Logo("nonsense"));
        Assert.Equal(ProviderFamily.LogoGrokBuild, new AppSettings().GrokLogo);
        Assert.Equal(Build, ProviderFamily.LogoProvider(Grok, null));
        Assert.Equal(Build, ProviderFamily.LogoProvider(Build, null));
        Assert.Equal(Grok, ProviderFamily.LogoProvider(Build, ProviderFamily.LogoGrok));
        Assert.Equal(Grok, ProviderFamily.LogoProvider(Grok, ProviderFamily.LogoGrok));
        Assert.Equal(Go, ProviderFamily.LogoProvider(Free, ProviderFamily.LogoGrok));
        Assert.Equal(Codex, ProviderFamily.LogoProvider(Codex, ProviderFamily.LogoGrok));
        Assert.Equal("cursor", ProviderFamily.LogoId("grok", null));
        Assert.Equal("grok", ProviderFamily.LogoId("cursor", ProviderFamily.LogoGrok));
        Assert.Equal("opencode_go", ProviderFamily.LogoId("opencode_free", null));
        Assert.Equal("unknown", ProviderFamily.LogoId("unknown", null));
    }

    [Fact]
    public void TheFreeLimitCardIsAnOpenCodeSectionThatStartsAtTheBottom()
    {
        var usage = new UsageSnapshot("Pro", true, false, new UsageWindow(10, 18_000), new UsageWindow(20, 604_800), null, null, null, null, null,
            Fixtures.FetchedAt);
        var sections = DashboardSections.Visible(usage, false, null, null, providerId: Go.Id);
        Assert.Equal(DashboardSections.FreeLimit, sections[^1]);
        Assert.Contains(DashboardSections.FreeLimit, DashboardSections.Visible(null, false, null, null, providerId: Go.Id));
        Assert.DoesNotContain(DashboardSections.FreeLimit, DashboardSections.Visible(usage, false, null, [DashboardSections.FreeLimit], providerId: Go.Id));
        Assert.DoesNotContain(DashboardSections.FreeLimit, DashboardSections.Visible(usage, false, null, null, providerId: Codex.Id));
        Assert.Equal(DashboardSections.FreeLimit,
            DashboardSections.Visible(usage, false, sections.Prepend(DashboardSections.FreeLimit), null, providerId: Go.Id)[0]);
        Assert.Equal("Daily free limit", DashboardSections.Label(DashboardSections.FreeLimit, usage));
        Assert.Equal("For free models, counted per network. OpenCode doesn't share how much is left.", OpenCodeFree.Explanation);
        Assert.True(Go.HasFreeLimit);
        Assert.False(Free.HasFreeLimit);
    }

    [Fact]
    public void ImportedSettingsWithAnyOldIdKeepResolving()
    {
        var old = new AppSettings
        {
            EnabledProviders = ["cursor", "grok", "opencode_go", "opencode_free"],
            ProviderOrder = ["opencode_free", "grok", "cursor", "opencode_go"],
            SelectedProvider = "opencode_free",
            LiveProvider = "grok",
            LiveAppsAdded = [new AppMapping("Zed", "opencode_free")],
            SectionOrder = new() { ["cursor"] = ["weekly"], ["opencode_go"] = ["weekly", "five_hour"] },
            PriorityMeters = ["cursor:weekly", "grok:monthly"],
        };
        var imported = SettingsTransfer.Import(SettingsTransfer.Export(old, "windows", Fixtures.FetchedAt), new AppSettings());
        Assert.Equal(old.EnabledProviders, imported.EnabledProviders);
        Assert.Equal(old.ProviderOrder, imported.ProviderOrder);
        Assert.Equal(["weekly"], imported.SectionOrderFor("cursor"));
        Assert.Equal(old.PriorityMeters, imported.PriorityMeters);
        Assert.Equal(ProviderFamily.LogoGrokBuild, imported.GrokLogo);
        UsageProvider[] signedIn = [Build, Go];
        var tabs = ProviderFamily.Shown(UsageProvider.OrderFromIds(imported.ProviderOrder)
            .Where(UsageProvider.EnabledFromIds(imported.EnabledProviders, signedIn).Contains), m => ProviderFamily.ShownMember(m, imported, signedIn));
        Assert.Equal([Go, Build], tabs);
        Assert.Equal(Go, UsageProvider.VisibleSelection(ProviderFamily.FromFamilyId(imported.SelectedProvider)!, tabs));
        Assert.Equal(Build, LiveUsage.ChooseProvider(imported.LiveProvider, null, tabs));
        Assert.Equal(Go, LiveUsage.ChooseProvider("", new AppMatcher(AppMappings.Resolve(imported)).ProviderForApp("Zed"), tabs));
    }

    [Fact]
    public void TheTrayAccountChoiceIsStoredPerFamilyAndClearsBackToSameAsApp()
    {
        var settings = new AppSettings().WithLiveAccount(Grok, PooledUsage.MemberId("grok", "email:a@b.c")).WithLiveAccount(Codex, PooledUsage.AllChoice);
        Assert.Equal("grok|email:a@b.c", settings.LiveAccountFor(Build));
        Assert.Equal(PooledUsage.AllChoice, settings.LiveAccountFor(Codex));
        Assert.Equal(PooledUsage.SameAsApp, settings.LiveAccountFor(Claude));
        Assert.Empty(settings.WithLiveAccount(Build, PooledUsage.SameAsApp).WithLiveAccount(Codex, null).LiveAccounts);
        var imported = SettingsTransfer.Import(SettingsTransfer.Export(settings, "linux", Fixtures.FetchedAt), new AppSettings());
        Assert.Equal("grok|email:a@b.c", imported.LiveAccountFor(Grok));
    }
}
