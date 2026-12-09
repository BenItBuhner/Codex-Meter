import XCTest
@testable import CodexMeterCore

final class ReleaseNotesTests: XCTestCase {
    private let notes = "### Added\n\n- **Grok Build.** Cursor is now Grok Build. Android, Mac, Linux.\n"
        + "- **Watch sync.** Faster\n  pairing (#12). Wear OS.\n\n### Fixed\n\n- Pace label at the limit. All platforms.\n"
        + "- Plain change with a [link](https://example.com).\n\n**Full Changelog**: https://example.com/compare/a...b"

    func testKeepsOnlyThisPlatformsChangesAsPlainLines() {
        let lines = ReleaseNotes.lines(notes, platforms: ["Mac", "macOS"])
        XCTAssertEqual(lines, ["Grok Build. Cursor is now Grok Build", "Pace label at the limit", "Plain change with a link"])
        XCTAssertEqual(ReleaseNotes.countLabel(lines.count), "3 changes")
    }

    func testEmptyNotesHaveNoLabel() {
        XCTAssertTrue(ReleaseNotes.lines("", platforms: ["Mac"]).isEmpty)
        XCTAssertEqual(ReleaseNotes.countLabel(0), "")
        XCTAssertEqual(ReleaseNotes.countLabel(1), "1 change")
    }
}
