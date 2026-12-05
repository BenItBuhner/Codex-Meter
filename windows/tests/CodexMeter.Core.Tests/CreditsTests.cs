using CodexMeter.Core.Models;

namespace CodexMeter.Core.Tests;

/// <summary>About › Credits lists the same people on every platform.</summary>
public sealed class CreditsTests
{
    private static string RepoFile(params string[] parts)
    {
        var dir = new DirectoryInfo(AppContext.BaseDirectory);
        while (dir is not null && !File.Exists(Path.Combine(dir.FullName, "AGENTS.md"))) dir = dir.Parent;
        Assert.NotNull(dir);
        return File.ReadAllText(Path.Combine([dir!.FullName, .. parts]));
    }

    [Fact]
    public void Credits_match_android_and_apple_about_pages()
    {
        var android = RepoFile("android", "app", "src", "main", "java", "dev", "bennett", "codexmeter", "GlassScreens.java");
        var apple = RepoFile("ios", "CodexMeter", "Views", "AboutView.swift");
        Assert.Equal(4, Credits.All.Count);
        foreach (var credit in Credits.All)
        {
            Assert.Contains(credit.Name, android);
            Assert.Contains(credit.Role, android);
            Assert.Contains(credit.Url, android);
            Assert.Contains($"name: \"{credit.Name}\"", apple);
            Assert.Contains(credit.Role, apple);
            Assert.Contains(credit.Url, apple);
        }
    }
}
