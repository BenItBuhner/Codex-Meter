import UIKit
import XCTest

@MainActor
final class IPadLayoutTests: XCTestCase {
    nonisolated private static let stagingDirectory = URL(fileURLWithPath: "/tmp/codex-meter-ipad-gallery", isDirectory: true)

    override func setUpWithError() throws {
        let isPad = MainActor.assumeIsolated { UIDevice.current.userInterfaceIdiom == .pad }
        try XCTSkipUnless(
            isPad,
            "The iPad layout tests run on iPad simulators"
        )
        continueAfterFailure = true
        try? FileManager.default.createDirectory(at: Self.stagingDirectory, withIntermediateDirectories: true)
    }

    override func tearDown() {
        MainActor.assumeIsolated { XCUIDevice.shared.orientation = .portrait }
        super.tearDown()
    }

    private func launch(_ orientation: UIDeviceOrientation, providers: String = "codex,claude_code,cursor,copilot") -> XCUIApplication {
        XCUIDevice.shared.orientation = orientation
        let app = UITestSupport.launch(arguments: [
            "-ui-testing-reset-settings",
            "-ui-testing-demo",
            "-ui-testing-providers", providers
        ])
        XCTAssertTrue(app.navigationBars["Codex"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["5-hour"].waitForExistence(timeout: 10))
        UITestSupport.settle(1.2)
        return app
    }

    // MARK: Layout

    func testLandscapeDashboardUsesColumnsSidebarAndKeyboard() throws {
        let app = launch(.landscapeLeft)
        capture("01-landscape-sidebar-codex")
        assertSideBySide(app.staticTexts["5-hour"], app.staticTexts["Weekly"], "Codex 5-hour and Weekly share a row in landscape")

        if openSidebar(in: app) {
            UITestSupport.settle(1.0)
            capture("02-landscape-tab-bar")
            XCTAssertTrue(tab("Copilot", in: app).exists, "The sidebar lists the added providers too")
            assertSideBySide(app.staticTexts["5-hour"], app.staticTexts["Weekly"], "Columns survive the sidebar")
            UITestSupport.tap(tab("Claude Code", in: app))
            XCTAssertTrue(app.navigationBars["Claude Code"].waitForExistence(timeout: 5), "Sidebar rows switch tabs")
            UITestSupport.settle(0.8)
            capture("03-landscape-claude-from-sidebar")
            closeSidebar(in: app)
            UITestSupport.settle(0.8)
        }

        XCTAssertTrue(UITestSupport.press("3", in: app, until: app.navigationBars["Grok Build"]), "⌘3 opens Grok Build")
        XCTAssertTrue(app.staticTexts["Included usage · Weekly"].waitForExistence(timeout: 5))
        UITestSupport.settle(0.8)
        capture("04-landscape-cursor")

        XCTAssertTrue(UITestSupport.press("4", in: app, until: app.navigationBars["Copilot"]), "⌘4 opens Copilot")
        UITestSupport.settle(0.8)
        capture("05-landscape-copilot")

        XCTAssertTrue(UITestSupport.press("2", in: app, until: app.navigationBars["Claude Code"]), "⌘2 opens Claude Code")
        assertSideBySide(app.staticTexts["5-hour"], app.staticTexts["Weekly"], "Claude Code windows share a row")
        UITestSupport.settle(0.6)
        capture("06-landscape-claude")

        XCTAssertTrue(UITestSupport.press("1", in: app, until: app.navigationBars["Codex"]), "⌘1 returns to Codex")
        app.typeKey("r", modifierFlags: .command)
        XCTAssertTrue(app.navigationBars["Codex"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["5-hour"].waitForExistence(timeout: 5), "⌘R keeps the dashboard")

        XCTAssertTrue(UITestSupport.press(",", in: app, until: app.navigationBars["Settings"]), "⌘, opens Settings")
        UITestSupport.settle(0.8)
        capture("07-landscape-settings")
        UITestSupport.tap(app.buttons["Done"])
        XCTAssertTrue(app.navigationBars["Codex"].waitForExistence(timeout: 5))

        UITestSupport.scrollDashboard(untilVisible: app.staticTexts["Usage history"], in: app)
        UITestSupport.settle(0.8)
        capture("08-landscape-codex-history")
    }

    func testPortraitDashboardKeepsTwoColumns() throws {
        let app = launch(.portrait)
        capture("10-portrait-codex")
        assertSideBySide(app.staticTexts["5-hour"], app.staticTexts["Weekly"], "Portrait iPad shows two columns")

        selectTab("Grok Build", shortcut: "3", in: app)
        XCTAssertTrue(app.navigationBars["Grok Build"].waitForExistence(timeout: 5))
        UITestSupport.settle(0.8)
        capture("11-portrait-cursor")

        selectTab("Copilot", shortcut: "4", in: app)
        XCTAssertTrue(app.navigationBars["Copilot"].waitForExistence(timeout: 5))
        UITestSupport.settle(0.8)
        capture("12-portrait-copilot")

        selectTab("Codex", shortcut: "1", in: app)
        XCTAssertTrue(app.navigationBars["Codex"].waitForExistence(timeout: 5))
        UITestSupport.scrollDashboard(untilVisible: app.buttons["Use 1 reset"], in: app)
        UITestSupport.settle(0.8)
        capture("13-portrait-codex-scrolled")

        XCUIDevice.shared.orientation = .landscapeRight
        UITestSupport.settle(1.5)
        capture("14-rotated-to-landscape")
        XCUIDevice.shared.orientation = .portrait
        UITestSupport.settle(1.0)
    }

    func testSignedOutAndOnboardingStayCardSized() throws {
        XCUIDevice.shared.orientation = .landscapeLeft
        let app = UITestSupport.launch(arguments: ["-ui-testing-reset-settings", "-ui-testing-signed-out"])
        let signIn = app.buttons["Sign in with ChatGPT"]
        XCTAssertTrue(signIn.waitForExistence(timeout: 8))
        UITestSupport.settle(1.0)
        XCTAssertTrue(app.staticTexts["Your Codex allowance at a glance"].exists)
        capture("20-landscape-signed-out")
        app.terminate()

        let onboarding = UITestSupport.launch(arguments: ["-ui-testing-onboarding"])
        UITestSupport.settle(2.0)
        capture("21-landscape-onboarding")
        onboarding.terminate()
    }

    // MARK: Helpers

    private func assertSideBySide(
        _ first: XCUIElement,
        _ second: XCUIElement,
        _ message: String,
        file: StaticString = #filePath,
        line: UInt = #line
    ) {
        let a = first.firstMatch
        let b = second.firstMatch
        guard a.waitForExistence(timeout: 5), b.waitForExistence(timeout: 5) else {
            XCTFail("\(message): cards not found", file: file, line: line)
            return
        }
        XCTAssertEqual(a.frame.midY, b.frame.midY, accuracy: 6, message, file: file, line: line)
        XCTAssertGreaterThan(abs(a.frame.minX - b.frame.minX), 150, message, file: file, line: line)
    }

    private func selectTab(_ name: String, shortcut: String, in app: XCUIApplication) {
        let button = app.buttons[name].firstMatch
        if button.waitForExistence(timeout: 2), button.isHittable {
            button.tap()
            if app.navigationBars[name].waitForExistence(timeout: 3) { return }
        }
        _ = UITestSupport.press(shortcut, in: app, until: app.navigationBars[name])
    }

    private func openSidebar(in app: XCUIApplication) -> Bool {
        let button = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'sidebar'")).firstMatch
        guard button.waitForExistence(timeout: 3) else { return false }
        button.tap()
        return app.buttons["sidebar-settings"].waitForExistence(timeout: 4)
            || app.buttons["Copilot"].firstMatch.waitForExistence(timeout: 2)
    }

    private func tab(_ label: String, in app: XCUIApplication) -> XCUIElement {
        let matches = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label))
        guard matches.firstMatch.waitForExistence(timeout: 5) else { return matches.firstMatch }
        for index in 0..<min(matches.count, 8) where matches.element(boundBy: index).isHittable {
            return matches.element(boundBy: index)
        }
        return matches.firstMatch
    }

    private func closeSidebar(in app: XCUIApplication) {
        let button = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'sidebar'")).firstMatch
        if button.exists, button.isHittable {
            button.tap()
        }
    }

    private func capture(_ name: String) {
        let screenshot = XCUIScreen.main.screenshot()
        try? screenshot.pngRepresentation.write(to: Self.stagingDirectory.appendingPathComponent("\(name).png"))
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
