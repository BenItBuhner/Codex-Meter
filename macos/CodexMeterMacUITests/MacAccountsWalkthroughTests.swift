import XCTest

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

    private func menuItem(_ prefix: String, in app: XCUIApplication) -> XCUIElement {
        app.menuItems.containing(NSPredicate(format: "title BEGINSWITH %@ OR label BEGINSWITH %@", prefix, prefix)).firstMatch
    }

    private func staticText(_ needle: String, in app: XCUIApplication) -> XCUIElement {
        app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@ OR value CONTAINS %@", needle, needle)).firstMatch
    }

    private func button(_ needle: String, in app: XCUIApplication) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label CONTAINS %@ OR value CONTAINS %@", needle, needle)).firstMatch
    }

    private func openClaudeAccounts(in app: XCUIApplication) {
        app.typeKey(.escape, modifierFlags: [])
        MacUITestSupport.settle(0.4)
        MacUITestSupport.openSettings(in: app)
        let providers = app.descendants(matching: .any).matching(identifier: "settings-providers").firstMatch
        let addAccount = app.descendants(matching: .any).matching(identifier: "provider-add-account").firstMatch
        if !providers.waitForExistence(timeout: 4) && !addAccount.exists {
            app.activate()
            MacUITestSupport.openSettings(in: app)
        }
        // The Settings window restores the page it was on when it was closed, so it may open on Claude.
        if !addAccount.exists {
            _ = providers.waitForExistence(timeout: 8)
            if !addAccount.exists {
                XCTAssertTrue(providers.exists, "Providers row in Settings")
                MacUITestSupport.click(providers)
                let claude = app.descendants(matching: .any).matching(identifier: "provider-claude_code").firstMatch
                XCTAssertTrue(claude.waitForExistence(timeout: 8), "Claude row in Providers")
                MacUITestSupport.click(claude)
            }
        }
        XCTAssertTrue(addAccount.waitForExistence(timeout: 8), "Add account in Claude settings")
    }

    private func closeSettings(in app: XCUIApplication) {
        app.typeKey("w", modifierFlags: .command)
        MacUITestSupport.settle(1.0)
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
        XCTAssertTrue(menuItem("demo@local", in: app).waitForExistence(timeout: 5))
        XCTAssertFalse(app.menuItems["Add account"].exists)
        capture("account-menu-one", app, appearance: appearance)
        app.typeKey(.escape, modifierFlags: [])
        _ = menuItem("demo@local", in: app).waitForNonExistence(timeout: 5)
        MacUITestSupport.settle(0.8)

        openClaudeAccounts(in: app)
        capture("provider-accounts-one", app, appearance: appearance)
        MacUITestSupport.click(app.descendants(matching: .any).matching(identifier: "provider-add-account").firstMatch)
        MacUITestSupport.settle(2.0)
        XCTAssertTrue(button("Team", in: app).waitForExistence(timeout: 8))
        capture("work-account-added", app, appearance: appearance)
        closeSettings(in: app)
        XCTAssertTrue(staticText("Team", in: app).waitForExistence(timeout: 8))
        capture("work-account-shown", app, appearance: appearance)

        MacUITestSupport.click(menu)
        XCTAssertTrue(menuItem("work@demo.local", in: app).waitForExistence(timeout: 5))
        let personal = menuItem("demo@local", in: app)
        XCTAssertTrue(personal.waitForExistence(timeout: 5))
        capture("account-menu-two", app, appearance: appearance)
        MacUITestSupport.click(personal)
        MacUITestSupport.settle(2.0)
        XCTAssertTrue(staticText("Max", in: app).waitForExistence(timeout: 5))
        capture("personal-again", app, appearance: appearance)

        openClaudeAccounts(in: app)
        let work = app.descendants(matching: .any).matching(identifier: "account-row-1").firstMatch
        XCTAssertTrue(work.waitForExistence(timeout: 8))
        XCTAssertTrue(app.descendants(matching: .any).matching(identifier: "account-row-0").firstMatch.exists)
        capture("manage-accounts", app, appearance: appearance)
        MacUITestSupport.click(work)
        MacUITestSupport.settle(1.0)
        capture("manage-switched-to-work", app, appearance: appearance)

        work.rightClick()
        let signOut = app.menuItems["Sign out"].firstMatch
        XCTAssertTrue(signOut.waitForExistence(timeout: 5))
        capture("right-click-sign-out", app, appearance: appearance)
        MacUITestSupport.click(signOut)
        let sheetSignOut = app.sheets.buttons["Sign out"].firstMatch
        let dialogSignOut = app.dialogs.buttons["Sign out"].firstMatch
        let confirm = sheetSignOut.waitForExistence(timeout: 3) ? sheetSignOut
            : dialogSignOut.waitForExistence(timeout: 2) ? dialogSignOut
            : app.windows.buttons["Sign out"].firstMatch
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        capture("sign-out-confirm", app, appearance: appearance)
        MacUITestSupport.click(confirm)
        XCTAssertTrue(work.waitForNonExistence(timeout: 8))
        capture("signed-out-work", app, appearance: appearance)

        closeSettings(in: app)
        MacUITestSupport.click(menu)
        XCTAssertTrue(menuItem("demo@local", in: app).waitForExistence(timeout: 5))
        XCTAssertFalse(menuItem("work@demo.local", in: app).exists)
        capture("account-menu-after", app, appearance: appearance)
        app.typeKey(.escape, modifierFlags: [])
        MacUITestSupport.settle(0.8)
        app.terminate()
    }
}
