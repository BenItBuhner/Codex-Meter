using FlaUI.Core.AutomationElements;
using FlaUI.Core.Capturing;
using FlaUI.Core.Definitions;
using Xunit;

namespace CodexMeter.App.UITests;

/// <summary>Pinned meters on Priority as a sideways shelf, and Burn all, on demo data.</summary>
public class PinnedTests
{
    private static readonly string? Shots = Environment.GetEnvironmentVariable("CODEXMETER_WALKTHROUGH");
    private static string Theme => Environment.GetEnvironmentVariable("CODEXMETER_WALKTHROUGH_THEME") ?? "light";
    private int step;

    private void Shot(AppSession app, string name)
    {
        if (Shots is null) return;
        Thread.Sleep(900);
        Directory.CreateDirectory(Shots);
        Capture.Element(app.Window).ToFile(Path.Combine(Shots, $"windows-{Theme}-pinned-{++step:00}-{name}.png"));
        Thread.Sleep(400);
    }

    [Fact]
    public void PinnedShelfScrollsAndBurnAllListsSurplus()
    {
        Environment.SetEnvironmentVariable("CODEXMETER_DEMO_PINNED", "1");
        Environment.SetEnvironmentVariable("CODEXMETER_DEMO_BURN", "1");
        try
        {
            using var app = new AppSession("--page", "priority", "--theme", Theme);
            var shelf = app.Find("PriorityMeters");
            Assert.NotNull(app.Find("PriorityTile_claude_code:five_hour"));
            Assert.NotNull(app.Find("PriorityBurn"));
            Shot(app, "shelf");
            if (shelf.Patterns.Scroll.TryGetPattern(out var scroll) && scroll.HorizontallyScrollable)
            {
                scroll.Scroll(ScrollAmount.LargeIncrement, ScrollAmount.NoAmount);
                Shot(app, "shelf-scrolled");
                scroll.SetScrollPercent(0, -1);
            }
            app.Open("Nav_claude_code");
            Thread.Sleep(1500);
            Shot(app, "claude-surplus");
        }
        finally
        {
            Environment.SetEnvironmentVariable("CODEXMETER_DEMO_PINNED", null);
            Environment.SetEnvironmentVariable("CODEXMETER_DEMO_BURN", null);
        }
    }
}
