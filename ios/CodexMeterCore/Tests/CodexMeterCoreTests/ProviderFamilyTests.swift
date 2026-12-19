import CodexMeterCore
import XCTest

final class ProviderFamilyTests: XCTestCase {
    private let codex = UsageProvider.codex
    private let claude = UsageProvider.claudeCode
    private let build = UsageProvider.grokBuild
    private let grok = UsageProvider.grok
    private let go = UsageProvider.opencodeGo
    private let free = UsageProvider.opencodeFree

    func testFamilies() {
        XCTAssertEqual(ProviderFamily.family(build), [build, grok])
        XCTAssertEqual(ProviderFamily.family(grok), [build, grok])
        XCTAssertEqual(ProviderFamily.family(free), [go, free])
        XCTAssertEqual(ProviderFamily.family(codex), [codex])
        XCTAssertEqual(ProviderFamily.primary(grok), build)
        XCTAssertEqual(ProviderFamily.primary(free), go)
        XCTAssertEqual(ProviderFamily.primary(claude), claude)
        XCTAssertEqual(ProviderFamily.id(build), "grok")
        XCTAssertEqual(ProviderFamily.id(grok), "grok")
        XCTAssertEqual(ProviderFamily.id(free), "opencode")
        XCTAssertEqual(ProviderFamily.id(codex), "codex")
        XCTAssertTrue(ProviderFamily.same(build, grok))
        XCTAssertFalse(ProviderFamily.same(grok, go))
        XCTAssertFalse(ProviderFamily.same(nil, go))
        for provider in UsageProvider.allCases {
            XCTAssertTrue(ProviderFamily.family(provider).contains(provider))
            XCTAssertEqual(UsageProvider.resolve(provider.rawValue), provider)
        }
    }

    func testNames() {
        XCTAssertEqual(build.displayName, "Grok")
        XCTAssertEqual(grok.displayName, "Grok")
        XCTAssertEqual(go.displayName, "OpenCode")
        XCTAssertEqual(free.displayName, "OpenCode")
        XCTAssertEqual(ProviderFamily.name(build), "Grok")
        XCTAssertEqual(ProviderFamily.name(free), "OpenCode")
        XCTAssertEqual(build.backendName, "Grok Build")
        XCTAssertEqual(grok.backendName, "Grok")
        XCTAssertEqual(go.backendName, "OpenCode Go")
        XCTAssertEqual(free.backendName, "OpenCode Free")
        XCTAssertEqual(build.rawValue, "cursor")
        XCTAssertEqual(grok.rawValue, "grok")
        XCTAssertEqual(go.rawValue, "opencode_go")
        XCTAssertEqual(free.rawValue, "opencode_free")
        for provider in UsageProvider.allCases where !ProviderFamily.isMerged(provider) {
            XCTAssertEqual(provider.displayName, provider.backendName)
        }
    }

    func testCollapsing() {
        XCTAssertEqual(ProviderFamily.shown([codex, build, claude, grok, free, go]), [codex, build, claude, free])
        XCTAssertEqual(ProviderFamily.shown([grok, codex, build]) { _ in self.build }, [build, codex])
        XCTAssertEqual(ProviderFamily.shown([grok, codex]) { _ in self.claude }, [grok, codex])
        let once = ProviderFamily.shown([codex, build, grok, go, free])
        XCTAssertEqual(ProviderFamily.shown(once), once)
        XCTAssertTrue(ProviderFamily.shown(nil).isEmpty)
        XCTAssertEqual(ProviderFamily.expanded([grok, codex, go]), [grok, build, codex, go, free])
        XCTAssertEqual(ProviderFamily.shown(ProviderFamily.expanded([grok, codex, go])), [grok, codex, go])
        XCTAssertEqual(ProviderFamily.member(in: [codex, grok], of: build), grok)
        XCTAssertNil(ProviderFamily.member(in: [codex], of: build))
        XCTAssertEqual(ProviderFamily.member(in: [build, grok], of: grok), grok)
    }

    func testShownMember() {
        let order = UsageProvider.order(from: nil)
        let grokFirst = UsageProvider.order(from: ["grok", "cursor"])
        let nobody: [UsageProvider] = []
        XCTAssertEqual(ProviderFamily.shownMember(grok, saved: nil, signedIn: nobody, order: order), build)
        XCTAssertEqual(ProviderFamily.shownMember(build, saved: nil, signedIn: [grok], order: order), grok)
        XCTAssertEqual(ProviderFamily.shownMember(grok, saved: nil, signedIn: [build], order: grokFirst), build)
        XCTAssertEqual(ProviderFamily.shownMember(grok, saved: nil, signedIn: [build, grok], order: order), build)
        XCTAssertEqual(ProviderFamily.shownMember(build, saved: nil, signedIn: [build, grok], order: grokFirst), grok)
        XCTAssertEqual(ProviderFamily.shownMember(build, saved: "grok", signedIn: [build, grok], order: order), grok)
        XCTAssertEqual(ProviderFamily.shownMember(build, saved: "grok", signedIn: [build], order: order), build)
        XCTAssertEqual(ProviderFamily.shownMember(build, saved: "grok", signedIn: nobody, order: order), grok)
        XCTAssertEqual(ProviderFamily.shownMember(build, saved: "codex", signedIn: [grok], order: order), grok)
        XCTAssertEqual(ProviderFamily.shownMember(free, saved: "opencode_free", signedIn: [free], order: order), go)
        XCTAssertEqual(ProviderFamily.shownMember(codex, saved: "grok", signedIn: nobody, order: nil), codex)
    }

    func testEnabledMigration() {
        let order = UsageProvider.order(from: ["claude_code", "grok", "codex", "opencode_free", "cursor", "opencode_go"])
        let enabled = UsageProvider.inOrder(
            UsageProvider.enabled(from: ["codex", "cursor", "grok", "opencode_free", "claude_code"]), order: order)
        let member: (UsageProvider) -> UsageProvider? = {
            ProviderFamily.shownMember($0, saved: nil, signedIn: [self.build, self.grok, self.free], order: order)
        }
        let tabs = ProviderFamily.shown(enabled, member: member)
        XCTAssertEqual(tabs, [claude, grok, codex, go])
        XCTAssertEqual(ProviderFamily.shown(tabs, member: member), tabs)
        XCTAssertTrue(ProviderFamily.containsFamily([free], go))
        XCTAssertTrue(ProviderFamily.containsFamily([grok], build))
        XCTAssertFalse(ProviderFamily.containsFamily([codex], build))

        XCTAssertEqual(ProviderFamily.enabled([codex, build, grok], setting: grok, on: false), [codex])
        XCTAssertEqual(ProviderFamily.enabled([codex, grok], setting: build, on: true), [codex, build, grok])
        XCTAssertTrue(ProviderFamily.enabled([build, grok], setting: build, on: false).isEmpty)
        XCTAssertEqual(ProviderFamily.enabled([codex, claude], setting: claude, on: false), [codex])
    }

    func testOrderMigration() {
        let saved = UsageProvider.order(from: ["grok", "codex", "cursor"])
        let rows = ProviderFamily.shown(saved) { _ in self.build }
        XCTAssertEqual(Array(rows.prefix(2)), [build, codex])
        XCTAssertFalse(rows.contains(grok))
        XCTAssertTrue(rows.contains(go))
        XCTAssertFalse(rows.contains(free))
        var moved = rows
        moved.insert(moved.remove(at: 1), at: 0)
        let stored = ProviderFamily.expanded(moved)
        XCTAssertEqual(stored.count, UsageProvider.allCases.count)
        XCTAssertEqual(stored.firstIndex(of: grok), stored.firstIndex(of: build).map { $0 + 1 })
        XCTAssertEqual(ProviderFamily.shown(UsageProvider.order(from: stored.map(\.rawValue))) { _ in self.build }, moved)
    }

    func testSelection() {
        XCTAssertEqual(UsageProvider.visibleSelection(grok, enabled: [codex, build]), build)
        XCTAssertEqual(UsageProvider.visibleSelection(free, enabled: [codex, go]), go)
        XCTAssertEqual(UsageProvider.visibleSelection(grok, enabled: [codex, claude]), codex)
        XCTAssertEqual(UsageProvider.visibleSelection(claude, enabled: [codex, claude]), claude)
    }

    func testCatalog() {
        let nobody: [UsageProvider] = []
        let all = ProviderCatalog.pickerProviders(connected: nobody, query: "")
        XCTAssertTrue(all.contains(build))
        XCTAssertFalse(all.contains(grok))
        XCTAssertTrue(all.contains(go))
        XCTAssertFalse(all.contains(free))
        XCTAssertTrue(ProviderCatalog.splitByTesting(all).tested.contains(build))
        XCTAssertTrue(ProviderCatalog.pickerProviders(connected: [build], query: "").contains(build))
        XCTAssertFalse(ProviderCatalog.pickerProviders(connected: [build, grok], query: "").contains(build))
        XCTAssertFalse(ProviderCatalog.pickerProviders(connected: [go], query: "").contains(go))
        XCTAssertTrue(ProviderCatalog.pickerProviders(connected: [free], query: "").contains(go))
        XCTAssertEqual(ProviderCatalog.pickerProviders(connected: nobody, query: "xai"), [build])
        XCTAssertEqual(ProviderCatalog.pickerProviders(connected: nobody, query: "cursor"), [build])
        XCTAssertEqual(ProviderCatalog.pickerProviders(connected: nobody, query: "supergrok"), [build])
        XCTAssertEqual(ProviderCatalog.pickerProviders(connected: nobody, query: "daily free"), [go])
        XCTAssertEqual(ProviderCatalog.signInKinds(grok), [build, grok])
        XCTAssertTrue(ProviderCatalog.signInKinds(go).isEmpty)
        XCTAssertTrue(ProviderCatalog.signInKinds(codex).isEmpty)
        XCTAssertEqual(ProviderCatalog.connectable(free), [go])
        XCTAssertEqual(ProviderCatalog.signInMember(free), go)
        XCTAssertEqual(ProviderCatalog.kindLabel(build), "Grok Build · Formerly Cursor")
        XCTAssertEqual(ProviderCatalog.kindLabel(grok), "Grok · xAI sign-in")
        XCTAssertEqual(ProviderCatalog.signInLabel(build), "Sign in to Grok")
        XCTAssertEqual(ProviderCatalog.signInLabel(go), "Sign in with OpenCode")
        XCTAssertEqual(ProviderCatalog.signInLabel(codex), "Sign in with ChatGPT")
        XCTAssertEqual(ProviderCatalog.signInAccount(grok), "your Grok Build or xAI account")
        XCTAssertEqual(ProviderCatalog.signInAccount(claude), claude.signInAccount)
        XCTAssertEqual(
            ProviderCatalog.signInIntro(go),
            "See your OpenCode Go 5-hour, weekly and monthly limits. Sign in with your OpenCode account. "
                + "Your tokens stay encrypted on this device."
        )
        XCTAssertTrue(ProviderCatalog.signInIntro(build).hasPrefix("See your Grok usage and when it refreshes"))
        XCTAssertTrue(ProviderCatalog.signInIntro(build).contains("Sign in with your Grok Build or xAI account."))
        XCTAssertTrue(ProviderCatalog.signInIntro(.antigravity)
            .hasPrefix("See your Antigravity Gemini and Claude model limits"))
        XCTAssertTrue(ProviderCatalog.signInIntro(.copilot)
            .contains("Sign in with the GitHub account you use in Copilot."))
        XCTAssertEqual(ProviderCatalog.entry(for: build).signIn, .browser)
        XCTAssertEqual(ProviderCatalog.entry(for: grok).signIn, .deviceCode)
    }

    func testLogo() {
        XCTAssertEqual(ProviderFamily.logo(nil), ProviderFamily.logoGrokBuild)
        XCTAssertEqual(ProviderFamily.logo("nonsense"), ProviderFamily.logoGrokBuild)
        XCTAssertEqual(ProviderFamily.logoProvider(grok, grokLogo: nil), build)
        XCTAssertEqual(ProviderFamily.logoProvider(build, grokLogo: nil), build)
        XCTAssertEqual(ProviderFamily.logoProvider(build, grokLogo: ProviderFamily.logoGrok), grok)
        XCTAssertEqual(ProviderFamily.logoProvider(grok, grokLogo: ProviderFamily.logoGrok), grok)
        XCTAssertEqual(ProviderFamily.logoProvider(free, grokLogo: ProviderFamily.logoGrok), go)
        XCTAssertEqual(ProviderFamily.logoProvider(codex, grokLogo: ProviderFamily.logoGrok), codex)
    }

    func testFreeLimitSectionStartsAtTheBottomAndCanMove() {
        XCTAssertTrue(go.hasFreeLimit)
        XCTAssertFalse(free.hasFreeLimit)
        let available = DashboardSections.providerSections(
            snapshot: nil, emptyDefaults: go.usualDashboardSections, includeFreeLimit: true)
        XCTAssertEqual(available.last, DashboardSections.freeLimit)
        let moved = DashboardSections.resolveOrder(
            saved: [DashboardSections.freeLimit, DashboardSections.fiveHour], available: available)
        XCTAssertEqual(moved.first, DashboardSections.freeLimit)
        let hidden = DashboardSections.settingHidden("", key: DashboardSections.freeLimit, hidden: true)
        XCTAssertTrue(DashboardSections.isHidden(hidden, key: DashboardSections.freeLimit))
        XCTAssertEqual(OpenCodeFree.explanation,
                       "For free models, counted per network. OpenCode doesn't share how much is left.")
    }
}
