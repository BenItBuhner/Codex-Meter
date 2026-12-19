import CodexMeterCore
import Foundation
import XCTest
@testable import CodexMeter

@MainActor
final class ProviderFamilyModelTests: XCTestCase {
    private let enabledKey = "codex-meter.enabled-providers-v1"
    private let orderKey = "codex-meter.provider-order-v1"

    private func makeDefaults(enabled: [String], order: [String]? = nil, selected: String? = nil) throws -> UserDefaults {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "codex-meter-family-tests-\(UUID().uuidString)"))
        defaults.set(enabled, forKey: enabledKey)
        defaults.set(order ?? enabled, forKey: orderKey)
        if let selected { defaults.set(selected, forKey: AppModel.providerDefaultsKey) }
        return defaults
    }

    func testBothMembersCollapseToOneTabWhereTheFirstOneWas() throws {
        let saved = ["grok", "codex", "opencode_free", "cursor", "opencode_go"]
        let defaults = try makeDefaults(enabled: saved)
        let model = AppModel(defaults: defaults, preview: true)

        XCTAssertEqual(model.enabledProviders, [.grokBuild, .codex, .opencodeGo])
        XCTAssertEqual(Array(model.providerOrder.prefix(3)), [.grokBuild, .codex, .opencodeGo])
        XCTAssertEqual(model.providerOrder.count, UsageProvider.allCases.count - 2)
        XCTAssertEqual(defaults.stringArray(forKey: enabledKey), saved, "nothing stored is rewritten")
        XCTAssertEqual(defaults.stringArray(forKey: orderKey), saved)
    }

    func testAFamilyIsOnWhenEitherMemberWas() throws {
        let model = AppModel(defaults: try makeDefaults(enabled: ["codex", "opencode_free", "grok"]), preview: true)
        XCTAssertEqual(model.enabledProviders, [.codex, .opencodeGo, .grokBuild])
        XCTAssertTrue(model.isEnabled(.opencodeGo))
        XCTAssertTrue(model.isEnabled(.grokBuild))
        XCTAssertFalse(model.isEnabled(.claudeCode))
    }

    func testASavedTabOfEitherMemberStillOpensTheFamily() throws {
        let grok = AppModel(defaults: try makeDefaults(enabled: ["codex", "cursor"], selected: "grok"), preview: true)
        XCTAssertEqual(grok.selectedProvider, .grokBuild)
        let free = AppModel(defaults: try makeDefaults(enabled: ["codex", "opencode_go"], selected: "opencode_free"),
                            preview: true)
        XCTAssertEqual(free.selectedProvider, .opencodeGo)
        let gone = AppModel(defaults: try makeDefaults(enabled: ["codex", "claude_code"], selected: "grok"), preview: true)
        XCTAssertEqual(gone.selectedProvider, .codex)
    }

    func testTheShownMemberIsTheConnectedOneAndASavedChoiceWins() throws {
        let defaults = try makeDefaults(enabled: ["codex", "grok", "cursor"])
        let model = AppModel(defaults: defaults, preview: true)
        let grok = try XCTUnwrap(model.addedProviders[.grok])
        XCTAssertEqual(model.shownMember(of: .grok), .grokBuild)

        grok.enterDemo()
        XCTAssertEqual(model.shownMember(of: .grokBuild), .grok)
        XCTAssertEqual(model.enabledProviders, [.codex, .grok])

        model.grokBuild.enterDemo()
        XCTAssertEqual(model.shownMember(of: .grokBuild), .grok, "both connected: the earlier one in the saved order")

        model.setShownMember(.grokBuild)
        XCTAssertEqual(model.shownMember(of: .grok), .grokBuild)
        XCTAssertEqual(defaults.string(forKey: AppModel.familyShownKeyPrefix + ProviderFamily.grok), "cursor")
        XCTAssertEqual(AppModel.loadFamilyPreferences(defaults).shown, [ProviderFamily.grok: "cursor"])
        XCTAssertEqual(model.shownMember(of: .opencodeFree), .opencodeGo)
    }

    func testTurningAFamilyOffAndOnMovesBothMembers() throws {
        let defaults = try makeDefaults(enabled: ["codex", "cursor", "grok"])
        let model = AppModel(defaults: defaults, preview: true)

        model.setProvider(.grok, enabled: false)
        XCTAssertEqual(model.enabledProviders, [.codex])
        XCTAssertEqual(defaults.stringArray(forKey: enabledKey), ["codex"])

        model.setProvider(.grokBuild, enabled: true)
        XCTAssertEqual(model.enabledProviders, [.codex, .grokBuild])
        XCTAssertTrue(model.isEnabled(.grok))
    }

    func testTheLastTabCannotBeTurnedOff() throws {
        let model = AppModel(defaults: try makeDefaults(enabled: ["cursor", "grok"]), preview: true)
        XCTAssertTrue(model.isOnlyEnabled(.grok))
        model.setProvider(.grok, enabled: false)
        XCTAssertEqual(model.enabledProviders, [.grokBuild])
    }

    func testReorderingKeepsEveryBackendWithItsFamily() throws {
        let defaults = try makeDefaults(enabled: ["codex", "cursor", "grok", "claude_code"])
        let model = AppModel(defaults: defaults, preview: true)
        XCTAssertEqual(model.enabledProviders, [.codex, .grokBuild, .claudeCode])

        model.moveProviders(model.enabledProviders, fromOffsets: IndexSet(integer: 1), toOffset: 0)
        XCTAssertEqual(model.enabledProviders, [.grokBuild, .codex, .claudeCode])
        let stored = try XCTUnwrap(defaults.stringArray(forKey: orderKey))
        XCTAssertEqual(Array(stored.prefix(4)), ["cursor", "grok", "codex", "claude_code"])
        XCTAssertEqual(Set(stored), Set(UsageProvider.allCases.map(\.rawValue)))
        XCTAssertEqual(stored.count, UsageProvider.allCases.count)
    }

    func testAllIsOnlyShownWithTwoAccountsAndTheLogoChoiceIsKept() throws {
        let defaults = try makeDefaults(enabled: ["codex", "claude_code"])
        defaults.set(AppModel.familyViewAllValue, forKey: AppModel.familyViewKeyPrefix + "claude_code")
        let model = AppModel(defaults: defaults, preview: true)
        XCTAssertFalse(model.showsAllAccounts(.claudeCode), "one account has nothing to pool")

        XCTAssertEqual(model.grokLogo, ProviderFamily.logoGrokBuild)
        XCTAssertEqual(UsageProvider.markImageName(.grok, grokLogo: model.grokLogo),
                       UsageProvider.markImageName(.grokBuild, grokLogo: model.grokLogo))
        model.setGrokLogo(ProviderFamily.logoGrok)
        XCTAssertEqual(defaults.string(forKey: AppModel.grokLogoKey), ProviderFamily.logoGrok)
        XCTAssertEqual(AppModel(defaults: defaults, preview: true).grokLogo, ProviderFamily.logoGrok)
        XCTAssertNotEqual(UsageProvider.markImageName(.grokBuild, grokLogo: ProviderFamily.logoGrok),
                          UsageProvider.markImageName(.grokBuild, grokLogo: ProviderFamily.logoGrokBuild))

        let payload = model.widgetAccountsPayload()
        XCTAssertEqual(payload.grokLogo, ProviderFamily.logoGrok)
        XCTAssertEqual(payload.shownMember(of: .grok), .grokBuild)
        XCTAssertFalse(payload.offersChoice(.grokBuild))
    }
}
