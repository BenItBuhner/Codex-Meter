@testable import CodexMeterCore
import XCTest

final class AppEnvironmentTests: XCTestCase {
    private func name(_ kind: String) -> String {
        "CODEX_METER_TEST_\(kind)_\(UUID().uuidString.replacingOccurrences(of: "-", with: ""))"
    }

    @discardableResult
    private func with<T>(_ name: String, _ value: String?, _ body: () throws -> T) rethrows -> T {
        if let value { setenv(name, value, 1) } else { unsetenv(name) }
        defer { unsetenv(name) }
        return try body()
    }

    func testRequiredValueThatIsMissingFailsFast() {
        let key = name("MISSING")
        XCTAssertThrowsError(try AppEnvironment.required(key)) { error in
            XCTAssertEqual(error as? AppEnvironmentError, .missing(key))
            XCTAssertTrue("\(error)".contains(key))
        }
    }

    func testRequiredValueThatIsBlankFailsFast() {
        let key = name("BLANK")
        XCTAssertThrowsError(try with(key, "   ") { try AppEnvironment.required(key) }) { error in
            XCTAssertEqual(error as? AppEnvironmentError, .missing(key))
        }
    }

    func testRequiredValueIsTrimmed() {
        let key = name("REQUIRED")
        XCTAssertEqual(try? with(key, "  value  ") { try AppEnvironment.required(key) }, "value")
    }

    func testFlagsAreOnOnlyForOne() {
        let key = name("FLAG")
        XCTAssertFalse(AppEnvironment.flag(key))
        with(key, "1") { XCTAssertTrue(AppEnvironment.flag(key)) }
        with(key, "true") { XCTAssertFalse(AppEnvironment.flag(key)) }
        with(key, "0") { XCTAssertFalse(AppEnvironment.flag(key)) }
    }

    func testTextIsEmptyWhenUnsetAndTrimmedOtherwise() {
        let key = name("TEXT")
        XCTAssertEqual(AppEnvironment.text(key), "")
        with(key, "  value  ") { XCTAssertEqual(AppEnvironment.text(key), "value") }
    }

    func testHttpsURLsAreValidated() {
        let key = name("URL")
        XCTAssertNil(try? AppEnvironment.httpsURL(key))
        XCTAssertEqual(
            try? with(key, "https://example.com/feed") { try AppEnvironment.httpsURL(key) },
            URL(string: "https://example.com/feed")
        )
        XCTAssertThrowsError(try with(key, "http://example.com/feed") { try AppEnvironment.httpsURL(key) })
        XCTAssertThrowsError(try with(key, "not a url") { try AppEnvironment.httpsURL(key) })
    }

    func testAbsolutePathsAreValidated() {
        let key = name("PATH")
        XCTAssertEqual(try? AppEnvironment.absolutePath(key), "")
        XCTAssertEqual(
            try? with(key, "/tmp/codex-meter") { try AppEnvironment.absolutePath(key) },
            "/tmp/codex-meter"
        )
        XCTAssertThrowsError(try with(key, "relative/path") { try AppEnvironment.absolutePath(key) })
    }

    func testSandboxIsReadFromTheContainerVariable() {
        let key = "APP_SANDBOX_CONTAINER_ID"
        let saved = ProcessInfo.processInfo.environment[key]
        with(key, nil) { XCTAssertFalse(AppEnvironment.isSandboxed) }
        with(key, "com.example.container") { XCTAssertTrue(AppEnvironment.isSandboxed) }
        if let saved { setenv(key, saved, 1) }
    }
}
