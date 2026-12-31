import XCTest

@MainActor
final class PriorityParityUITests: XCTestCase {
    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    private func openPriority() -> XCUIApplication {
        let app = UITestSupport.launch(arguments: ["-ui-testing-demo", "-ui-testing-reset-settings"])
        XCTAssertTrue(app.buttons["Priority"].firstMatch.waitForExistence(timeout: 10))
        UITestSupport.tap(app.buttons["Priority"].firstMatch)
        XCTAssertTrue(app.navigationBars["Priority"].waitForExistence(timeout: 5))
        return app
    }

    private func section(_ id: String, in app: XCUIApplication) -> XCUIElement {
        app.descendants(matching: .any)[id].firstMatch
    }

    func testDemoPriorityShowsAndroidSectionsInOrder() throws {
        let app = openPriority()
        let alerts = section("priority-alerts", in: app)
        let news = section("priority-news", in: app)
        XCTAssertTrue(alerts.waitForExistence(timeout: 8), "the demo outage and slowdown")
        XCTAssertTrue(news.waitForExistence(timeout: 5), "the demo recent activity")
        XCTAssertTrue(app.staticTexts["Outages and slowdowns"].exists)
        XCTAssertTrue(app.staticTexts["Recent activity"].exists)
        XCTAssertLessThan(alerts.frame.minY, news.frame.minY, "Outages come first, as on Android")
        XCTAssertFalse(app.staticTexts["priority-headline"].exists, "Liquid Glass has no headline")
        UITestSupport.scrollDashboard(untilVisible: section("priority-new-models", in: app), in: app)
        XCTAssertTrue(app.staticTexts["New models"].exists)
    }

    func testDismissAllClearsRecentActivity() throws {
        let app = openPriority()
        let news = section("priority-news", in: app)
        XCTAssertTrue(news.waitForExistence(timeout: 8))
        XCTAssertTrue(app.staticTexts["Monthly refilled early"].exists)
        UITestSupport.tap(app.buttons["priority-news-dismiss-all"])
        XCTAssertTrue(news.waitForNonExistence(timeout: 5), "dismissed rows leave, and the empty section with them")
        XCTAssertTrue(section("priority-alerts", in: app).exists, "other sections stay")
    }

    private func flipEditToggle(_ identifier: String, in app: XCUIApplication) {
        let toggle = app.switches[identifier].firstMatch
        XCTAssertTrue(toggle.waitForExistence(timeout: 5))
        let expected = (toggle.value as? String) == "1" ? "0" : "1"
        let flipped = app.switches
            .matching(NSPredicate(format: "identifier == %@ AND value == %@", identifier, expected))
            .firstMatch
        for _ in 0..<3 {
            let inner = toggle.switches.firstMatch
            if inner.exists, inner.isHittable, inner.frame.width < toggle.frame.width {
                inner.tap()
            } else {
                toggle.coordinate(withNormalizedOffset: CGVector(dx: 0.78, dy: 0.5)).tap()
            }
            if flipped.waitForExistence(timeout: 2) { return }
        }
        XCTFail("\(identifier) did not turn \(expected)")
    }

    func testEditHidesAndRestoresASection() throws {
        let app = openPriority()
        XCTAssertTrue(section("priority-alerts", in: app).waitForExistence(timeout: 8))
        UITestSupport.tap(app.buttons["priority-edit"])
        XCTAssertTrue(app.navigationBars["Edit Priority"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Choose what Priority shows, and drag the handles to change the order."].exists)
        XCTAssertTrue(app.staticTexts["A section shows only while it has something in it."].exists)
        let toggle = app.switches["priority-edit-alerts"].firstMatch
        XCTAssertTrue(toggle.waitForExistence(timeout: 5))
        XCTAssertEqual(toggle.value as? String, "1")
        flipEditToggle("priority-edit-alerts", in: app)
        XCTAssertEqual(app.switches["priority-edit-alerts"].firstMatch.value as? String, "0")
        UITestSupport.tap(app.buttons["priority-edit-done"])
        XCTAssertTrue(section("priority-alerts", in: app).waitForNonExistence(timeout: 5))
        XCTAssertTrue(section("priority-news", in: app).exists)

        UITestSupport.tap(app.buttons["priority-edit"])
        XCTAssertTrue(app.navigationBars["Edit Priority"].waitForExistence(timeout: 5))
        // Burn all made the section list one row longer: the reset button can start below the fold
        let reset = app.buttons["Reset to default order"].firstMatch
        for _ in 0..<8 where !(reset.exists && reset.isHittable) {
            app.swipeUp()
        }
        XCTAssertTrue(reset.exists && reset.isHittable, "Reset to default order never scrolled into view")
        UITestSupport.tap(reset)
        UITestSupport.tap(app.buttons["priority-edit-done"])
        XCTAssertTrue(section("priority-alerts", in: app).waitForExistence(timeout: 5), "Reset shows it again")
    }

    func testWhatsNewClosesWithASwipeDown() throws {
        let app = UITestSupport.launch(arguments: ["-ui-testing-whats-new"])
        let title = app.staticTexts["whats-new-title"]
        let button = app.buttons["whats-new-continue"]
        XCTAssertTrue(title.wait(for: \.isHittable, toEqual: true, timeout: 8))
        XCTAssertTrue(button.wait(for: \.isHittable, toEqual: true, timeout: 8))

        // Drag across most of the sheet so dismissal depends on distance even
        // when the simulator delivers the gesture with little release velocity.
        let start = title.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0))
        let end = button.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.9))
        start.press(forDuration: 0.05, thenDragTo: end)
        XCTAssertTrue(title.waitForNonExistence(timeout: 5))
        XCTAssertFalse(button.exists)
    }

    func testAboutCreditsMatchAndroid() throws {
        let app = UITestSupport.launch(arguments: ["-ui-testing-demo", "-ui-testing-reset-settings"])
        XCTAssertTrue(app.navigationBars.firstMatch.waitForExistence(timeout: 10))
        UITestSupport.tap(app.buttons["Settings"].firstMatch)
        XCTAssertTrue(app.navigationBars["Settings"].waitForExistence(timeout: 5))
        UITestSupport.scrollForm(untilExists: app.staticTexts["About Codex Meter"], in: app)
        if !UITestSupport.tap(app.buttons["About Codex Meter"]) {
            UITestSupport.tap(app.staticTexts["About Codex Meter"])
        }
        XCTAssertTrue(app.navigationBars["About"].waitForExistence(timeout: 5))
        for id in ["benit", "josh", "robert", "filip"] {
            let row = app.descendants(matching: .any)["about-credit-" + id].firstMatch
            UITestSupport.scrollForm(untilExists: row, in: app)
            XCTAssertTrue(row.exists, id)
        }
        XCTAssertTrue(app.staticTexts["Live usage notifications and the Now Bar"].exists)
        XCTAssertFalse(app.links["OpenAI"].exists)
    }
}
