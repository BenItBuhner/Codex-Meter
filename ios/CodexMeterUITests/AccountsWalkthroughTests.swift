import XCTest

/// Several accounts per provider, the way a person would use it, in the offline demo: Claude
/// Code's account menu, Add account, switching back, then Manage accounts to switch and sign one
/// out. Writes numbered stills to /tmp/codex-meter-gallery with the same start and end markers as
/// the demo gallery, so ci/record-accounts-walkthrough.sh can record it.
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

    func testAddSwitchAndSignOutOfASecondAccount() throws {
        let app = UITestSupport.launch(arguments: ["-ui-testing-demo", "-ui-testing-reset-settings"])
        XCTAssertTrue(app.navigationBars["Codex"].waitForExistence(timeout: 10))
        gallery.mark("tour-started")
        defer { gallery.mark("tour-finished") }
        UITestSupport.settle(1.5)

        UITestSupport.tap(app.buttons["Claude Code"])
        XCTAssertTrue(app.navigationBars["Claude Code"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Weekly"].waitForExistence(timeout: 5))
        capture("dashboard-one-account")

        let menu = app.buttons["account-menu"]
        UITestSupport.tap(menu)
        XCTAssertTrue(app.buttons["Add account"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Manage accounts"].exists)
        capture("account-menu-one")
        UITestSupport.tap(app.buttons["Add account"])
        XCTAssertTrue(app.staticTexts["Team (Demo)"].waitForExistence(timeout: 8)
            || app.staticTexts.containing(NSPredicate(format: "label CONTAINS 'Team'")).firstMatch.waitForExistence(timeout: 3))
        capture("work-account-shown")

        UITestSupport.tap(menu)
        let personal = app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'demo@local'")).firstMatch
        XCTAssertTrue(personal.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'work@demo.local'")).firstMatch.exists)
        capture("account-menu-two")
        UITestSupport.tap(personal)
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label CONTAINS 'Max'")).firstMatch.waitForExistence(timeout: 5))
        capture("personal-again")

        UITestSupport.tap(menu)
        UITestSupport.tap(app.buttons["Manage accounts"])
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
        let confirm = app.sheets.buttons["Sign out"].firstMatch.exists
            ? app.sheets.buttons["Sign out"].firstMatch
            : app.buttons.matching(identifier: "Sign out").element(boundBy: 0)
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        capture("sign-out-confirm")
        UITestSupport.tap(confirm)
        XCTAssertTrue(app.buttons["account-row-1"].waitForNonExistence(timeout: 5))
        capture("signed-out-work")

        UITestSupport.tap(app.buttons["Done"])
        XCTAssertTrue(app.navigationBars["Claude Code"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label CONTAINS 'Max'")).firstMatch.waitForExistence(timeout: 5))
        UITestSupport.tap(menu)
        XCTAssertTrue(app.buttons["Add account"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'work@demo.local'")).firstMatch.exists)
        capture("account-menu-after")
        app.tap()
        UITestSupport.settle(1.0)
    }
}
