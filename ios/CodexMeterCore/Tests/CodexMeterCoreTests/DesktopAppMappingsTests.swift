import XCTest
@testable import CodexMeterCore

/// The Mac menu bar's "While using AI apps" list, through its stored (UserDefaults) form.
final class DesktopAppMappingsTests: XCTestCase {
    /// What the app in front points the menu bar at, after a save and reload of `list`.
    private func shows(_ list: DesktopAppList, _ names: String?...) -> UsageProvider? {
        DesktopAppList(json: list.json).matcher.provider(names: names)
    }

    func testAddedAppCountsForItsProviderAndASwitchedOffOneDoesNot() {
        var list = DesktopAppList()
        XCTAssertEqual(shows(list, "Grok Bot"), .grok)
        XCTAssertNil(shows(list, "Zed"))

        list.set("Grok Bot", to: .grokBuild)
        list.set("Zed", to: .claudeCode)
        XCTAssertEqual(shows(list, "Grok Bot"), .grokBuild)
        XCTAssertEqual(shows(list, "GrokBot.app"), .grokBuild)
        XCTAssertEqual(shows(list, "Grok Bot Helper"), .grokBuild)
        XCTAssertEqual(shows(list, "Zed"), .claudeCode)
        XCTAssertEqual(shows(list, "Grok"), .grok)

        list.setOn("Grok Bot", false)
        XCTAssertNil(shows(list, "Grok Bot"))
        // A switched-off app isn't brought back by its other names.
        XCTAssertNil(shows(list, "Grok Bot", "Grok"))
        list.setOn("Grok Bot", true)
        XCTAssertEqual(shows(list, "Grok Bot"), .grokBuild)

        let rules = DesktopAppList(json: list.json).rules
        let grokBot = rules.first { $0.app == "Grok Bot" }
        XCTAssertEqual(grokBot?.provider, .grokBuild)
        XCTAssertEqual(grokBot?.originalProvider, .grok)
        XCTAssertEqual(rules.last?.app, "Zed")
        XCTAssertEqual(rules.last?.isBuiltIn, false)
    }

    func testSettingsListsOnlySignedInProvidersAndTheUsersOwnApps() {
        var list = DesktopAppList()
        list.set("Zed", to: .kimi)
        list.set("Grok Bot", to: .grokBuild)
        XCTAssertEqual(list.shownRules(signedIn: [.claudeCode]).map(\.app), ["Claude", "Grok Bot", "Zed"])
        XCTAssertEqual(list.shownRules(signedIn: []).map(\.app), ["Grok Bot", "Zed"])
        XCTAssertEqual(list.shownRules(signedIn: Set(UsageProvider.allCases)).count, list.rules.count)
    }

    func testBuiltInAppsCanBeRemovedRenamedAndRestored() {
        var list = DesktopAppList()
        list.remove("Claude")
        XCTAssertNil(shows(list, "Claude"))
        XCTAssertFalse(list.rules.contains { $0.app == "Claude" })

        list.set("Grok Build Nightly", to: .grokBuild, replacing: "Grok Build")
        XCTAssertEqual(shows(list, "Grok Build Nightly"), .grokBuild)
        XCTAssertNil(shows(list, "Grok Build"))

        list.restoreDefaults()
        XCTAssertFalse(list.isCustomized)
        XCTAssertEqual(list.rules.map(\.app), DesktopAppList.defaults.map(\.app))
        XCTAssertEqual(shows(list, "Claude"), .claudeCode)
    }

    func testPointingABuiltInAppBackClearsTheEditAndDamagedValuesFallBack() {
        var list = DesktopAppList()
        list.set("Grok Bot", to: .grokBuild)
        list.set("grok bot", to: .grok)
        XCTAssertFalse(list.isCustomized)
        XCTAssertEqual(DesktopAppList(json: "not json"), DesktopAppList())
        XCTAssertNil(shows(list, "Claudette"))
        XCTAssertNil(shows(list, ""))
    }
}
