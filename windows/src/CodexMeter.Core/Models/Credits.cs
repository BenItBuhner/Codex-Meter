namespace CodexMeter.Core.Models;

/// <summary>One person on About › Credits.</summary>
public sealed record Credit(string Id, string Name, string Role, string Url);

/// <summary>The same people, roles and links as About › Credits on Android, iPhone and Mac.</summary>
public static class Credits
{
    public static readonly IReadOnlyList<Credit> All =
    [
        new("benit", "BenIt Buhner", "App creator and AI geek", "https://github.com/BenItBuhner"),
        new("josh", "That Josh Guy", "App and Icon designer", "https://tjg.gg"),
        new("robert", "Robertg761", "Live usage notifications and the Now Bar", "https://github.com/Robertg761"),
        new("filip", "Filip Bukovina", "iPhone and iPad app", "https://github.com/FBukovina"),
    ];
}
