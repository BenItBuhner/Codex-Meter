import XCTest

@MainActor
enum UITestSupport {
    static func launch(arguments: [String]) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = arguments
        app.launch()
        return app
    }

    static func settle(_ seconds: TimeInterval = 0.8) {
        _ = XCTWaiter.wait(for: [XCTestExpectation(description: "settle")], timeout: seconds)
    }

    @discardableResult
    static func tap(_ element: XCUIElement, timeout: TimeInterval = 5) -> Bool {
        let target = element.firstMatch
        guard target.waitForExistence(timeout: timeout) else { return false }
        if target.isHittable {
            target.tap()
        } else {
            target.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        }
        return true
    }

    static func scrollDashboard(
        untilVisible element: XCUIElement,
        in app: XCUIApplication,
        maxAttempts: Int = 10
    ) {
        let target = element.firstMatch
        let anchors: [CGFloat] = [0.85, 0.45]
        for attempt in 0..<maxAttempts {
            if isFullyVisible(target, in: app) { return }
            let dy = anchors[attempt % anchors.count]
            let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: dy))
            let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: dy - 0.35))
            start.press(forDuration: 0.05, thenDragTo: end)
        }
    }

    static func dragDashboard(in app: XCUIApplication, from anchor: CGFloat) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: anchor))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: anchor - 0.6))
        start.press(forDuration: 0.05, thenDragTo: end)
    }

    static func scrollDashboardToBottom(in app: XCUIApplication, passes: Int = 8) {
        for pass in 0..<passes {
            app.swipeUp()
            dragDashboard(in: app, from: pass.isMultiple(of: 2) ? 0.92 : 0.76)
        }
    }

    static func isFullyVisible(_ element: XCUIElement, in app: XCUIApplication) -> Bool {
        guard element.exists else { return false }
        let frame = element.frame
        guard !frame.isEmpty else { return false }
        let window = app.frame
        let visibleArea = CGRect(
            x: window.minX,
            y: window.minY + 120,
            width: window.width,
            height: window.height - 120 - 110
        )
        return visibleArea.contains(frame)
    }

    static func scrollForm(
        untilExists element: XCUIElement,
        in app: XCUIApplication,
        maxAttempts: Int = 8
    ) {
        let target = element.firstMatch
        for _ in 0..<maxAttempts {
            if isInsideForm(target, in: app) { return }
            app.swipeUp()
        }
    }

    private static func isInsideForm(_ element: XCUIElement, in app: XCUIApplication) -> Bool {
        guard element.exists else { return false }
        let frame = element.frame
        guard !frame.isEmpty else { return false }
        let containers = app.collectionViews.allElementsBoundByIndex
            .map(\.frame)
            .filter { $0.intersects(frame) }
        let bounds = containers.min { $0.width * $0.height < $1.width * $1.height } ?? app.frame
        return bounds.contains(frame)
    }

    @discardableResult
    static func flipToggle(
        labeled label: String,
        in app: XCUIApplication,
        timeout: TimeInterval = 5
    ) -> Bool {
        let toggle = app.switches[label].firstMatch
        guard toggle.waitForExistence(timeout: timeout) else { return false }
        let expected = (toggle.value as? String) == "1" ? "0" : "1"
        let flipped = app.switches
            .matching(NSPredicate(format: "label == %@ AND value == %@", label, expected))
            .firstMatch
        for _ in 0..<2 {
            toggle
                .coordinate(withNormalizedOffset: CGVector(dx: 1, dy: 0.5))
                .withOffset(CGVector(dx: -40, dy: 0))
                .tap()
            if flipped.waitForExistence(timeout: timeout / 2) { return true }
        }
        return false
    }

    @discardableResult
    static func press(
        _ key: String,
        modifiers: XCUIElement.KeyModifierFlags = .command,
        in app: XCUIApplication,
        until result: XCUIElement,
        timeout: TimeInterval = 5
    ) -> Bool {
        app.typeKey(key, modifierFlags: modifiers)
        if result.waitForExistence(timeout: timeout) { return true }
        let bar = app.navigationBars.firstMatch
        if bar.exists, bar.isHittable { bar.tap() }
        app.typeKey(key, modifierFlags: modifiers)
        return result.waitForExistence(timeout: timeout)
    }
}

struct DemoGalleryCapture {
    static let stagingDirectory = URL(fileURLWithPath: "/tmp/codex-meter-gallery", isDirectory: true)

    init() {
        try? FileManager.default.createDirectory(at: Self.stagingDirectory, withIntermediateDirectories: true)
    }

    @MainActor
    func save(_ name: String, test: XCTestCase) {
        let screenshot = XCUIScreen.main.screenshot()
        try? screenshot.pngRepresentation.write(to: Self.stagingDirectory.appendingPathComponent("\(name).png"))
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        test.add(attachment)
    }

    func mark(_ name: String) {
        _ = FileManager.default.createFile(
            atPath: Self.stagingDirectory.appendingPathComponent(".\(name)").path,
            contents: nil
        )
    }
}
