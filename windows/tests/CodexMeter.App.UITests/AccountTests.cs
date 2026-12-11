using FlaUI.Core.AutomationElements;
using FlaUI.Core.Capturing;
using Xunit;

namespace CodexMeter.App.UITests;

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
        try { element.Click(moveMouse: true); }
        catch (FlaUI.Core.Exceptions.NoClickablePointException) { element.AsButton().Invoke(); }
    }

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
        catch (Exception) { }
    }

    private static void Expand(AutomationElement element)
    {
        if (element.Patterns.ExpandCollapse.TryGetPattern(out var pattern)) pattern.Expand();
        else element.Click();
        Thread.Sleep(700);
    }

    [Fact]
    public void AddSwitchAndSignOutOfASecondAccount()
    {
        using var app = new AppSession("--page", "claude_code", "--theme", Theme);
        app.WaitUntil(() => app.TextOf("PlanBadge") == "Max", "Claude Code didn't open on the Max account.");
        Shot(app, "dashboard-one-account");

        Press(app.Find("AccountButton"));
        Assert.Null(app.TryFind("AddAnotherAccount", TimeSpan.FromSeconds(1)));
        Shot(app, "account-menu-one");
        PressMenuItem(app.FindAnywhere("SwitchAccount_0"));
        app.Open("Nav_accounts");
        Expand(app.Find("Account_claude_code"));
        Press(app.Find("AddAccount_claude_code"));
        app.Open("Nav_claude_code");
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
        Press(app.Find("ShowAccount_claude_code_1"));
        app.WaitUntil(() => app.Find("ShowAccount_claude_code_1").AsRadioButton().IsChecked == true, "The work account's radio button didn't stay chosen.");
        app.WaitUntil(() => app.TextOf("SignOut_claude_code") == "Sign out of alex@work.example", "The work account never became the shown one.");
        Thread.Sleep(800);
        Shot(app, "providers-switched-to-work");

        Press(app.Find("SignOut_claude_code"));
        app.WaitUntil(() => app.TryFind("PrimaryButton", TimeSpan.FromMilliseconds(300)) is not null, "The sign-out dialog never opened.");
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
