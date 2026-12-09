using System.Text.RegularExpressions;

namespace CodexMeter.Core.Updates;

public static partial class ReleaseNotes
{
    [GeneratedRegex(@"^(?:[-*+]|\d+[.)])\s+(.*)$")]
    private static partial Regex Item();

    [GeneratedRegex(@"^#{1,6}\s+")]
    private static partial Regex Heading();

    [GeneratedRegex(@"\[([^\]]+)\]\([^)\s]+\)")]
    private static partial Regex Link();

    [GeneratedRegex(@"<!--.*?-->", RegexOptions.Singleline)]
    private static partial Regex Comment();

    [GeneratedRegex(@"\s*\(#\d+\)")]
    private static partial Regex PullRequest();

    [GeneratedRegex(@"^\**full changelog", RegexOptions.IgnoreCase)]
    private static partial Regex ChangelogLink();

    [GeneratedRegex(@"(?:^|(?<=[.!?""”)*])\s+)((?:(?:All platforms|Android|Wear OS|iOS|iPhone|iPad|Apple Watch|Mac|macOS|Windows|Linux|Liquid Glass|One UI(?: 9(?:\.5)?)?|Material 3 Expressive|Classic)(?:,\s*|\s+and\s+|,\s+and\s+)?)+)\.?$")]
    private static partial Regex Platforms();

    [GeneratedRegex(@"\s+")]
    private static partial Regex Spaces();

    public static IReadOnlyList<string> Lines(string? markdown, string platform)
    {
        var lines = new List<string>();
        string? open = null;
        foreach (var raw in Comment().Replace((markdown ?? "").Replace("\r", ""), "").Split('\n'))
        {
            var line = raw.Trim();
            var item = Item().Match(line);
            if (open is not null && line.Length > 0 && raw.StartsWith(' ') && !item.Success)
            {
                open += " " + line;
                continue;
            }
            Add(lines, open, platform);
            open = null;
            if (Heading().IsMatch(line)) continue;
            if (item.Success) open = item.Groups[1].Value;
            else Add(lines, line, platform);
        }
        Add(lines, open, platform);
        return lines;
    }

    public static string CountLabel(int count) => count == 0 ? "" : count == 1 ? "1 change" : $"{count} changes";

    public static string Text(IEnumerable<string> lines) => string.Join("\n", lines.Select(line => "• " + line));

    private static void Add(List<string> lines, string? markdown, string platform)
    {
        var text = PullRequest().Replace(markdown ?? "", "").Trim();
        if (text.Length == 0 || ChangelogLink().IsMatch(text)) return;
        var platforms = Platforms().Match(text);
        if (platforms.Success)
        {
            var named = platforms.Groups[1].Value;
            if (!named.Contains("All platforms", StringComparison.OrdinalIgnoreCase)
                && !named.Contains(platform, StringComparison.OrdinalIgnoreCase)) return;
            text = text[..platforms.Index].Trim();
        }
        text = Link().Replace(text, "$1").Replace("**", "").Replace("__", "").Replace("`", "");
        text = Spaces().Replace(text, " ").Trim().TrimEnd('.', ':', ',').Trim();
        if (text.Length > 0) lines.Add(text);
    }
}
