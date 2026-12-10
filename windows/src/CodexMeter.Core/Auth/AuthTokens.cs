namespace CodexMeter.Core.Auth;

public sealed record AuthTokens(string AccessToken, string RefreshToken, string IdToken, DateTimeOffset ExpiresAt,
    string AccountId = "", string Email = "", string Scope = "")
{
    public static readonly DateTimeOffset NeverExpires = new(9999, 1, 1, 0, 0, 0, TimeSpan.Zero);

    public const string ApiKeyAccount = "api_key";

    public bool IsApiKey => AccountId == ApiKeyAccount;

    public bool IsUsable => AccessToken.Length > 0 && RefreshToken.Length > 0;

    public bool ShouldRefresh(DateTimeOffset now) => ExpiresAt <= now.AddMinutes(5);
}
