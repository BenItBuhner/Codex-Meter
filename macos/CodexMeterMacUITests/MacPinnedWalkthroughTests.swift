import XCTest

/// Records Pinned (shelf) and Burn all on the Mac's Priority page.
@MainActor
final class MacPinnedWalkthroughTests: XCTestCase {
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
        gallery.save(String(format: "mac-%@-pinned-%02d-%@", appearance, step, name), app: app, test: self,
                     fullScreen: true)
    }

    private func walk(appearance: String) throws {
        let app = MacUITestSupport.launch(MacUITestSupport.demo + ["-ui-testing-pinned", "-ui-testing-burn"],
                                          appearance: appearance)
        MacUITestSupport.settle(2.0)
        MacUITestSupport.click(MacUITestSupport.sidebarRow("priority", in: app))
        let shelf = app.descendants(matching: .any).matching(identifier: "priority-meters").firstMatch
        XCTAssertTrue(shelf.waitForExistence(timeout: 8))
        MacUITestSupport.settle(1.5)
        capture("shelf", app, appearance: appearance)
        shelf.scroll(byDeltaX: -240, deltaY: 0)
        capture("shelf-scrolled", app, appearance: appearance)
        MacUITestSupport.click(app.descendants(matching: .any).matching(identifier: "priority-pinned-header").firstMatch)
        MacUITestSupport.settle(1.0)
        capture("pinned-picker", app, appearance: appearance)
        MacUITestSupport.click(app.windows.buttons["Done"].firstMatch)
        MacUITestSupport.click(MacUITestSupport.sidebarRow("claude_code", in: app))
        MacUITestSupport.settle(1.5)
        capture("claude-surplus", app, appearance: appearance)
        app.terminate()
    }
}
