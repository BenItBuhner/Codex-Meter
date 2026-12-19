import XCTest

/// Records Pinned (Apple Music-style shelf) and Burn all on Priority, driven like a person would.
@MainActor
final class PinnedWalkthroughTests: XCTestCase {
    private let gallery = DemoGalleryCapture()
    private var step = 0

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    private func capture(_ name: String) {
        step += 1
        UITestSupport.settle(0.8)
        gallery.save(String(format: "pinned-%02d-%@", step, name), test: self)
    }

    private func openPriority(_ app: XCUIApplication) {
        UITestSupport.tap(app.buttons["Priority"].firstMatch)
        XCTAssertTrue(app.navigationBars["Priority"].waitForExistence(timeout: 8))
        UITestSupport.settle(1.5)
    }

    func testPinnedShelfAndBurnAll() throws {
        let app = UITestSupport.launch(arguments: ["-ui-testing-demo", "-ui-testing-reset-settings",
                                                   "-ui-testing-pinned", "-ui-testing-burn"])
        XCTAssertTrue(app.navigationBars["ChatGPT"].waitForExistence(timeout: 10))
        gallery.mark("tour-started")
        defer { gallery.mark("tour-finished") }
        openPriority(app)

        let shelf = app.descendants(matching: .any).matching(identifier: "priority-meters").firstMatch
        XCTAssertTrue(shelf.waitForExistence(timeout: 8))
        XCTAssertTrue(app.descendants(matching: .any)["priority-burn"].waitForExistence(timeout: 5))
        capture("shelf")
        shelf.swipeLeft()
        capture("shelf-swiped-1")
        shelf.swipeLeft()
        capture("shelf-swiped-2")
        shelf.swipeRight()
        shelf.swipeRight()
        app.swipeUp()
        capture("burn-all")
        app.swipeDown()

        UITestSupport.tap(app.buttons["priority-pinned-header"])
        XCTAssertTrue(app.switches["priority-pinned-carousel"].waitForExistence(timeout: 5))
        capture("pinned-picker")
        UITestSupport.tap(app.buttons["Done"].firstMatch)

        UITestSupport.tap(app.buttons["Claude"].firstMatch)
        XCTAssertTrue(app.navigationBars["Claude"].waitForExistence(timeout: 5))
        UITestSupport.settle(1.0)
        capture("claude-surplus")
    }

    func testPinnedAsCards() throws {
        let app = UITestSupport.launch(arguments: ["-ui-testing-demo", "-ui-testing-reset-settings",
                                                   "-ui-testing-pinned", "-ui-testing-pinned-list", "-ui-testing-burn"])
        XCTAssertTrue(app.navigationBars["ChatGPT"].waitForExistence(timeout: 10))
        openPriority(app)
        capture("pinned-as-cards")
    }
}
