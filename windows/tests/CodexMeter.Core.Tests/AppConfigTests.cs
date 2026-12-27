using CodexMeter.Core.Services;

namespace CodexMeter.Core.Tests;

public class AppConfigTests
{
    private static string Name(string kind) => $"CODEX_METER_TEST_{kind}_{Guid.NewGuid():N}";

    private static void With(string name, string? value, Action body)
    {
        Environment.SetEnvironmentVariable(name, value);
        try { body(); }
        finally { Environment.SetEnvironmentVariable(name, null); }
    }

    [Fact]
    public void ARequiredValueThatIsMissingFailsFast()
    {
        var name = Name("MISSING");
        var error = Assert.Throws<InvalidOperationException>(() => AppConfig.Required(name));
        Assert.Contains(name, error.Message);
    }

    [Fact]
    public void ARequiredValueThatIsBlankFailsFast()
    {
        var name = Name("BLANK");
        With(name, "   ", () => Assert.Throws<InvalidOperationException>(() => AppConfig.Required(name)));
    }

    [Fact]
    public void ARequiredValueIsTrimmed()
    {
        var name = Name("REQUIRED");
        With(name, "  value  ", () => Assert.Equal("value", AppConfig.Required(name)));
    }

    [Fact]
    public void FlagsAreOnOnlyForOne()
    {
        var name = Name("FLAG");
        Assert.False(AppConfig.Flag(name));
        With(name, "1", () => Assert.True(AppConfig.Flag(name)));
        With(name, "true", () => Assert.False(AppConfig.Flag(name)));
        With(name, "0", () => Assert.False(AppConfig.Flag(name)));
    }

    [Fact]
    public void TextIsEmptyWhenUnsetAndTrimmedOtherwise()
    {
        var name = Name("TEXT");
        Assert.Equal("", AppConfig.Text(name));
        With(name, "  value  ", () => Assert.Equal("value", AppConfig.Text(name)));
    }

    [Fact]
    public void HttpsUrlsAreValidated()
    {
        var name = Name("URL");
        Assert.Equal("", AppConfig.HttpsUrl(name));
        With(name, "https://example.com/feed", () => Assert.Equal("https://example.com/feed", AppConfig.HttpsUrl(name)));
        With(name, "http://example.com/feed", () => Assert.Throws<InvalidOperationException>(() => AppConfig.HttpsUrl(name)));
        With(name, "not a url", () => Assert.Throws<InvalidOperationException>(() => AppConfig.HttpsUrl(name)));
    }

    [Fact]
    public void AbsolutePathsAreValidated()
    {
        var name = Name("PATH");
        Assert.Equal("", AppConfig.AbsolutePath(name));
        var rooted = Path.GetTempPath();
        With(name, rooted, () => Assert.Equal(rooted.Trim(), AppConfig.AbsolutePath(name)));
        With(name, "relative/path", () => Assert.Throws<InvalidOperationException>(() => AppConfig.AbsolutePath(name)));
    }
}
