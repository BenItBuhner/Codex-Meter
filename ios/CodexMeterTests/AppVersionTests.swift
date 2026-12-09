import Foundation
import XCTest
@testable import CodexMeter

final class AppVersionTests: XCTestCase {
    func testDisplayIsTheFullReleaseVersion() throws {
        let info = try XCTUnwrap(Bundle.main.infoDictionary)
        let short = try XCTUnwrap(info["CFBundleShortVersionString"] as? String)
        let full = try XCTUnwrap(info["CodexMeterReleaseVersion"] as? String)
        XCTAssertFalse(full.isEmpty)
        XCTAssertTrue(full.hasPrefix(short), "\(full) should start with \(short)")
        XCTAssertEqual(AppVersion.display, full)
    }
}
