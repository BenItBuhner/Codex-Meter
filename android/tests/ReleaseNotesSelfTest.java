package dev.bennett.codexmeter;

import java.util.List;

/** Release notes: one short line per change, this platform's changes only. */
public final class ReleaseNotesSelfTest {
    private static final String NOTES = "\n### Added\n\n"
            + "- **Several accounts on iPhone and Mac.** An account button switches accounts. iPhone, Mac, Windows, Linux.\n"
            + "- **Duo layout works on phones too.** [Settings](https://example.com) has the\n  choice now. Liquid Glass, Android.\n"
            + "\n### Fixed\n\n"
            + "1. **A used-up limit says \"Limit reached\"**, not \"Running out early\". All platforms.\n"
            + "2. Update checks work again. Android.\n"
            + "* **Tray icon follows the focused app.** Windows.\n"
            + "<!-- internal -->\n";

    public static void main(String[] args) {
        List<ReleaseNotes.Group> android = ReleaseNotes.parse(NOTES, ReleaseNotes.PLATFORM);
        check(android.size() == 2 && ReleaseNotes.count(android) == 3, "three changes apply to Android: "
                + ReleaseNotes.text(android));
        check(android.get(0).heading.equals("Added") && android.get(0).items.size() == 1, "other platforms' changes are left out");
        ReleaseNotes.Item duo = android.get(0).items.get(0);
        check(duo.title.equals("Duo layout works on phones too"), duo.title);
        check(duo.detail.equals("Settings has the choice now."), "links, wrapped lines and the platform list are cleaned: " + duo.detail);
        ReleaseNotes.Item reached = android.get(1).items.get(0);
        check(reached.title.equals("A used-up limit says \"Limit reached\""), reached.title);
        check(reached.line().equals("A used-up limit says \"Limit reached\", not \"Running out early\"."), reached.line());
        check(android.get(1).items.get(1).title.equals("Update checks work again"), "a plain item is its own title");
        check(ReleaseNotes.countLabel(android).equals("3 changes"), "count label");
        check(ReleaseNotes.text(android).startsWith("Added\n• Duo layout works on phones too. Settings"), ReleaseNotes.text(android));
        List<ReleaseNotes.Group> windows = ReleaseNotes.parse(NOTES, "Windows");
        check(ReleaseNotes.count(windows) == 3, "Windows sees its own three");
        check(ReleaseNotes.parse("", "Android").isEmpty() && ReleaseNotes.countLabel(ReleaseNotes.parse(null, "Android")).isEmpty(),
                "no notes, no list");
        check(ReleaseNotes.count(ReleaseNotes.parse("Bug fixes and polish.", "Android")) == 1, "a bare paragraph still shows");
        List<ReleaseNotes.Group> old = ReleaseNotes.parse("### Fixed\n\n- Improved contrast (#23).\n\n"
                + "**Full Changelog**: https://github.com/example/x/compare/v1...v2", "Android");
        check(ReleaseNotes.text(old).equals("Fixed\n• Improved contrast"), "pull request numbers and compare links are dropped: "
                + ReleaseNotes.text(old));
        System.out.println("Release notes: this platform's changes, one clean line each.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
