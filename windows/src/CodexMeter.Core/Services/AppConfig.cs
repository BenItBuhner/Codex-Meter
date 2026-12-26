namespace CodexMeter.Core.Services;

/// <summary>
/// The one place the desktop apps read environment variables. Values are typed and validated
/// here, so a malformed value fails with a message naming the variable instead of being used
/// as it is.
/// </summary>
public static class AppConfig
{
    /// <summary>A switch that is on only when the variable is exactly "1".</summary>
    public static bool Flag(string name) => Read(name) == "1";

    /// <summary>The trimmed value, or empty when the variable is unset.</summary>
    public static string Text(string name) => Read(name)?.Trim() ?? "";

    /// <summary>A required value: throws when the variable is unset or blank.</summary>
    public static string Required(string name)
    {
        var value = Text(name);
        if (value.Length == 0) throw new InvalidOperationException($"{name} is not set.");
        return value;
    }

    /// <summary>An absolute https URL, or empty when the variable is unset.</summary>
    public static string HttpsUrl(string name)
    {
        var value = Text(name);
        if (value.Length == 0) return "";
        if (!Uri.TryCreate(value, UriKind.Absolute, out var uri) || uri.Scheme != Uri.UriSchemeHttps)
            throw new InvalidOperationException($"{name} must be an https URL.");
        return value;
    }

    /// <summary>An absolute path, or empty when the variable is unset.</summary>
    public static string AbsolutePath(string name)
    {
        var value = Text(name);
        if (value.Length == 0) return "";
        if (!Path.IsPathRooted(value)) throw new InvalidOperationException($"{name} must be an absolute path.");
        return value;
    }

    private static string? Read(string name) => Environment.GetEnvironmentVariable(name);
}
