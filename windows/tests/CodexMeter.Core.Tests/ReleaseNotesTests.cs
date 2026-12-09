using CodexMeter.Core.Updates;

namespace CodexMeter.Core.Tests;

public class ReleaseNotesTests
{
    private const string Notes = "### Added\n\n- **Grok Build.** Cursor is now Grok Build. Android, Windows, Linux.\n"
        + "- **Watch sync.** Faster\n  pairing (#12). Wear OS.\n\n### Fixed\n\n- Pace label at the limit. All platforms.\n"
        + "- Plain change with a [link](https://example.com).\n\n**Full Changelog**: https://example.com/compare/a...b";

    [Fact]
    public void KeepsOnlyThisPlatformsChangesAsPlainLines()
    {
        var lines = ReleaseNotes.Lines(Notes, "Windows");
        Assert.Equal(new[] { "Grok Build. Cursor is now Grok Build", "Pace label at the limit", "Plain change with a link" }, lines);
        Assert.Equal("3 changes", ReleaseNotes.CountLabel(lines.Count));
        Assert.StartsWith("• Grok Build", ReleaseNotes.Text(lines));
    }

    [Fact]
    public void EmptyNotesHaveNoLabel()
    {
        Assert.Empty(ReleaseNotes.Lines(null, "Linux"));
        Assert.Equal("", ReleaseNotes.CountLabel(0));
        Assert.Equal("1 change", ReleaseNotes.CountLabel(ReleaseNotes.Lines("Bug fixes.", "Linux").Count));
    }
}
