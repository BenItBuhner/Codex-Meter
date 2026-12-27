import XCTest

@MainActor
final class AccountsWalkthroughTests: XCTestCase {
    private let gallery = DemoGalleryCapture()
    private var step = 0

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    private func capture(_ name: String) {
        step += 1
        UITestSupport.settle(0.8)
        gallery.save(String(format: "accounts-%02d-%@", step, name), test: self)
    }

    private func openClaudeAccounts(in app: XCUIApplication) {
        UITestSupport.tap(app.buttons["Settings"])
        if !app.navigationBars["Settings"].waitForExistence(timeout: 5) {
            UITestSupport.settle(0.8)
            UITestSupport.tap(app.buttons["Settings"])
        }
        XCTAssertTrue(app.navigationBars["Settings"].waitForExistence(timeout: 5))
        UITestSupport.settle(0.6)
        UITestSupport.scrollForm(untilExists: app.buttons["settings-providers"], in: app)
        UITestSupport.tap(app.buttons["settings-providers"])
        XCTAssertTrue(app.navigationBars["Providers"].waitForExistence(timeout: 5))
        UITestSupport.settle(0.8)
        let claude = app.descendants(matching: .any).matching(identifier: "provider-claude_code").firstMatch
        XCTAssertTrue(claude.waitForExistence(timeout: 8), "Claude row in Providers")
        claude.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.5)).tap()
        XCTAssertTrue(app.buttons["provider-add-account"].waitForExistence(timeout: 8)
            || app.buttons["provider-sign-in"].waitForExistence(timeout: 2), "Claude settings page")
    }

    private func backToDashboard(in app: XCUIApplication) {
        let bar = app.navigationBars["Claude"]
        if bar.buttons["BackButton"].exists {
            UITestSupport.tap(bar.buttons["BackButton"])
        } else {
            UITestSupport.tap(bar.buttons["Providers"])
        }
        XCTAssertTrue(app.navigationBars["Providers"].waitForExistence(timeout: 5))
        let providersBar = app.navigationBars["Providers"]
        if providersBar.buttons["BackButton"].exists {
            UITestSupport.tap(providersBar.buttons["BackButton"])
        } else {
            UITestSupport.tap(providersBar.buttons["Settings"])
        }
        XCTAssertTrue(app.navigationBars["Settings"].waitForExistence(timeout: 5))
        UITestSupport.tap(app.buttons["Done"])
        XCTAssertTrue(app.navigationBars["Claude"].waitForExistence(timeout: 5))
    }

    private func dismissMenu(in app: XCUIApplication) {
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.15)).tap()
        let item = app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'demo@local'")).firstMatch
        _ = item.waitForNonExistence(timeout: 5)
        UITestSupport.settle(0.8)
    }

    func testAddSwitchAndSignOutOfASecondAccount() throws {
        let app = UITestSupport.launch(arguments: ["-ui-testing-demo", "-ui-testing-reset-settings"])
        XCTAssertTrue(app.navigationBars["ChatGPT"].waitForExistence(timeout: 10))
        gallery.mark("tour-started")
        defer { gallery.mark("tour-finished") }
        UITestSupport.settle(1.5)

        UITestSupport.tap(app.buttons["Claude"])
        XCTAssertTrue(app.navigationBars["Claude"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Weekly"].waitForExistence(timeout: 5))
        capture("dashboard-one-account")

        let menu = app.buttons["account-menu"]
        UITestSupport.tap(menu)
        let personalItem = app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'demo@local'")).firstMatch
        XCTAssertTrue(personalItem.waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["Add account"].exists)
        capture("account-menu-one")
        dismissMenu(in: app)

        openClaudeAccounts(in: app)
        let add = app.buttons["provider-add-account"]
        XCTAssertTrue(add.waitForExistence(timeout: 5))
        capture("provider-accounts-one")
        UITestSupport.tap(add)
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Team'")).firstMatch.waitForExistence(timeout: 8))
        capture("work-account-added")

        backToDashboard(in: app)
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Team'")).firstMatch.waitForExistence(timeout: 8))
        capture("work-account-shown")

        UITestSupport.tap(menu)
        let workItem = app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'work@demo.local'")).firstMatch
        XCTAssertTrue(workItem.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'demo@local'")).firstMatch.exists)
        capture("account-menu-two")
        UITestSupport.tap(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'demo@local'")).firstMatch)
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Max'")).firstMatch.waitForExistence(timeout: 5))
        capture("personal-again")

        openClaudeAccounts(in: app)
        let work = app.buttons["account-row-1"]
        XCTAssertTrue(work.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["account-row-0"].exists)
        capture("manage-accounts")
        UITestSupport.tap(work)
        UITestSupport.settle(0.8)
        XCTAssertTrue(work.isSelected)
        capture("manage-switched-to-work")

        work.swipeLeft()
        let swipeSignOut = app.buttons["Sign out"].firstMatch
        XCTAssertTrue(swipeSignOut.waitForExistence(timeout: 5))
        capture("swipe-sign-out")
        UITestSupport.tap(swipeSignOut)
        let sheetSignOut = app.sheets.buttons["Sign out"].firstMatch
        let confirm = sheetSignOut.waitForExistence(timeout: 3) ? sheetSignOut : app.alerts.buttons["Sign out"].firstMatch
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        capture("sign-out-confirm")
        UITestSupport.tap(confirm)
        XCTAssertTrue(app.buttons["account-row-1"].waitForNonExistence(timeout: 5))
        capture("signed-out-work")

        backToDashboard(in: app)
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Max'")).firstMatch.waitForExistence(timeout: 5))
        UITestSupport.tap(menu)
        XCTAssertTrue(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'demo@local'")).firstMatch.waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'work@demo.local'")).firstMatch.exists)
        capture("account-menu-after")
        dismissMenu(in: app)
    }
}
