import XCTest

/// Several accounts per provider on the Mac, the way a person would use it, in the offline demo:
/// Claude Code's account menu in the toolbar, Add account, switching back, then Manage accounts to
/// switch and sign one out (right-click, as a Mac list does). Run by ci/record-mac-accounts.sh with
/// the screen recorded; it also passes as an ordinary UI test.
@MainActor
final class MacAccountsWalkthroughTests: XCTestCase {
    private var gallery: MacGalleryCapture!
    private var step = 0

    override func setUpWithError() throws {
        continueAfterFailure = false
        gallery = MacGalleryCapture()
    }

    func testLight() throws { try walk(appearance: "light") }

    func testDark() throws { try walk(appearance: "dark") }

    private func capture(_ name: String, _ app: XCUIApplication, appearance: String) {
        step += 1
        MacUITestSupport.settle(0.8)
        gallery.save(String(format: "mac-%@-%02d-%@", appearance, step, name), app: app, test: self, fullScreen: true)
    }

    /// Any element (badge, text, button) whose label or value mentions `text`.
    private func shows(_ text: String, in app: XCUIApplication) -> XCUIElement {
        app.descendants(matching: .any)
            .matching(NSPredicate(format: "label CONTAINS %@ OR value CONTAINS %@ OR title CONTAINS %@", text, text, text))
            .firstMatch
    }

    private func walk(appearance: String) throws {
        let app = MacUITestSupport.launch(MacUITestSupport.demo, appearance: appearance)
        MacUITestSupport.settle(2.0)
        MacUITestSupport.click(MacUITestSupport.sidebarRow("claude_code", in: app))
        XCTAssertTrue(app.staticTexts["Weekly"].firstMatch.waitForExistence(timeout: 8))
        capture("dashboard-one-account", app, appearance: appearance)

        let menu = app.descendants(matching: .any).matching(identifier: "account-menu").firstMatch
        XCTAssertTrue(menu.waitForExistence(timeout: 8))
        MacUITestSupport.click(menu)
        let add = app.menuItems["Add account"].firstMatch
        XCTAssertTrue(add.waitForExistence(timeout: 5))
        capture("account-menu-one", app, appearance: appearance)
        MacUITestSupport.click(add)
        XCTAssertTrue(shows("Team", in: app).waitForExistence(timeout: 8))
        capture("work-account-shown", app, appearance: appearance)

        MacUITestSupport.click(menu)
        let personal = app.menuItems.containing(NSPredicate(format: "title BEGINSWITH 'demo@local' OR label BEGINSWITH 'demo@local'")).firstMatch
        XCTAssertTrue(personal.waitForExistence(timeout: 5))
        capture("account-menu-two", app, appearance: appearance)
        MacUITestSupport.click(personal)
        XCTAssertTrue(shows("Max", in: app).waitForExistence(timeout: 8))
        capture("personal-again", app, appearance: appearance)

        MacUITestSupport.click(menu)
        MacUITestSupport.click(app.menuItems["Manage accounts"].firstMatch)
        let work = app.descendants(matching: .any).matching(identifier: "account-row-1").firstMatch
        XCTAssertTrue(work.waitForExistence(timeout: 8))
        capture("manage-accounts", app, appearance: appearance)
        MacUITestSupport.click(work)
        MacUITestSupport.settle(1.0)
        capture("manage-switched-to-work", app, appearance: appearance)

        work.rightClick()
        let signOut = app.menuItems["Sign out"].firstMatch
        XCTAssertTrue(signOut.waitForExistence(timeout: 5))
        capture("right-click-sign-out", app, appearance: appearance)
        MacUITestSupport.click(signOut)
        let confirm = app.buttons["Sign out"].firstMatch
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        capture("sign-out-confirm", app, appearance: appearance)
        MacUITestSupport.click(confirm)
        XCTAssertTrue(work.waitForNonExistence(timeout: 8))
        capture("signed-out-work", app, appearance: appearance)

        MacUITestSupport.click(app.buttons["Done"].firstMatch)
        MacUITestSupport.settle(1.0)
        MacUITestSupport.click(menu)
        XCTAssertTrue(app.menuItems["Add account"].firstMatch.waitForExistence(timeout: 5))
        capture("account-menu-after", app, appearance: appearance)
        app.typeKey(.escape, modifierFlags: [])
        MacUITestSupport.settle(0.8)
        app.terminate()
    }
}
