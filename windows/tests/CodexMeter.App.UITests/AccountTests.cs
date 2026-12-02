using FlaUI.Core.AutomationElements;
using FlaUI.Core.Capturing;
using Xunit;

namespace CodexMeter.App.UITests;

/// <summary>
/// Several accounts per provider, driven like a person would: the dashboard's account button, its
/// menu, Add account, switching back, then Providers' account list and Sign out of one account.
/// With CODEXMETER_WALKTHROUGH set to a folder, it slows down and saves a screenshot per step
/// (CI records the screen around it for the walk-through video).
/// </summary>
public class AccountTests
{
    private static readonly string? Shots = Environment.GetEnvironmentVariable("CODEXMETER_WALKTHROUGH");
    private int step;

    private void Shot(AppSession app, string name)
    {
        if (Shots is null) return;
        Thread.Sleep(900);
        Directory.CreateDirectory(Shots);
        Capture.Element(app.Window).ToFile(Path.Combine(Shots, $"windows-{Theme}-{++step:00}-{name}.png"));
        Thread.Sleep(500);
    }

    private static string Theme => Environment.GetEnvironmentVariable("CODEXMETER_WALKTHROUGH_THEME") ?? "light";

    private static void Press(AutomationElement element)
    {
        // A real click, so the walk-through shows the pointer; Invoke when the element has no clickable point.
        try { element.Click(moveMouse: true); }
        catch (FlaUI.Core.Exceptions.NoClickablePointException) { element.AsButton().Invoke(); }
    }

    /// <summary>
    /// A menu item: hovers first so the flyout has finished opening, clicks, and invokes it through
    /// UI Automation if the menu is still open (a click during the open animation can be dropped).
    /// </summary>
    private static void PressMenuItem(AutomationElement item)
    {
        try { item.Click(moveMouse: true); } catch (FlaUI.Core.Exceptions.NoClickablePointException) { }
        Thread.Sleep(800);
        try
        {
            if (item.IsOffscreen) return;
            if (item.Patterns.Invoke.TryGetPattern(out var invoke)) invoke.Invoke();
            else if (item.Patterns.Toggle.TryGetPattern(out var toggle)) toggle.Toggle();
            else if (item.Patterns.SelectionItem.TryGetPattern(out var select)) select.Select();
        }
        catch (Exception) { /* The menu closed: the click landed. */ }
    }

    private static void Expand(AutomationElement element)
    {
        if (element.Patterns.ExpandCollapse.TryGetPattern(out var pattern)) pattern.Expand();
        else element.Click();
    }

    [Fact]
    public void AddSwitchAndSignOutOfASecondAccount()
    {
        using var app = new AppSession("--page", "claude_code", "--theme", Theme);
        app.WaitUntil(() => app.TextOf("PlanBadge") == "Max", "Claude Code didn't open on the Max account.");
        Shot(app, "dashboard-one-account");

        Press(app.Find("AccountButton"));
        Shot(app, "account-menu-one");
        Press(app.FindAnywhere("AddAnotherAccount"));
        app.WaitUntil(() => app.TextOf("PlanBadge") == "Team", "The second (work) account never showed.");
        Assert.Contains("alex@work.example", app.TextOf("DashboardSubtitle"));
        Shot(app, "work-account-shown");

        Press(app.Find("AccountButton"));
        Assert.NotNull(app.FindAnywhere("SwitchAccount_1"));
        Shot(app, "account-menu-two");
        Thread.Sleep(600);
        PressMenuItem(app.FindAnywhere("SwitchAccount_0"));
        app.WaitUntil(() => app.TextOf("PlanBadge") == "Max", "Switching back to the personal account didn't work.");
        Assert.Contains("alex@example.com", app.TextOf("DashboardSubtitle"));
        Shot(app, "personal-again");

        app.Open("Nav_accounts");
        Expand(app.Find("Account_claude_code"));
        Assert.NotNull(app.Find("AccountRow_claude_code_1"));
        Shot(app, "providers-expanded");
        // The list rebuilds when the dashboard's refresh lands; a click on a row that is being
        // replaced is lost, so wait for the list to settle and click again if the choice didn't take.
        Thread.Sleep(1000);
        Press(app.Find("ShowAccount_claude_code_1"));
        app.WaitUntil(() =>
        {
            try
            {
                var radio = app.Find("ShowAccount_claude_code_1").AsRadioButton();
                if (radio.IsChecked == true) return true;
                Press(radio);
                return false;
            }
            catch (Exception)
            {
                try { Expand(app.Find("Account_claude_code")); } catch (Exception) { }
                return false;
            }
        }, "The work account's radio button didn't stay chosen.");
        Shot(app, "providers-switched-to-work");

        // Sign out of the shown (work) account: the personal one takes its place and Claude Code stays.
        Thread.Sleep(1000);
        Press(app.Find("SignOut_claude_code"));
        app.WaitUntil(() =>
        {
            if (app.Window.FindFirstDescendant(cf => cf.ByAutomationId("PrimaryButton")) is not null) return true;
            try { Press(app.Find("SignOut_claude_code")); } catch (Exception) { }
            Thread.Sleep(1500);
            return false;
        }, "The sign-out dialog never opened.");
        Shot(app, "sign-out-dialog");
        Press(app.Find("PrimaryButton"));
        app.WaitUntil(() => app.TryFind("AccountRow_claude_code_1", TimeSpan.FromMilliseconds(300)) is null, "The work account stayed listed.");
        Assert.NotNull(app.Find("Nav_claude_code"));
        Shot(app, "signed-out-work");

        app.Open("Nav_claude_code");
        app.WaitUntil(() => app.TextOf("PlanBadge") == "Max", "Claude Code didn't fall back to the personal account.");
        Press(app.Find("AccountButton"));
        Assert.Null(app.TryFind("SwitchAccount_1", TimeSpan.FromSeconds(1)));
        Shot(app, "account-menu-after");
    }
}
