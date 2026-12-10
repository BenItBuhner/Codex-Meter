using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using CodexMeter.Core.Parsing;

namespace CodexMeter.Core.Auth;

public sealed record DeviceCode
{
    public DeviceCode(string deviceCodeValue, string userCode, string verificationUri, string verificationUriComplete,
        long intervalSeconds, long expiresInSeconds)
    {
        Code = deviceCodeValue ?? "";
        UserCode = userCode ?? "";
        VerificationUri = verificationUri ?? "";
        VerificationUriComplete = verificationUriComplete ?? "";
        IntervalSeconds = Math.Max(1, Math.Min(30, intervalSeconds <= 0 ? 5 : intervalSeconds));
        ExpiresInSeconds = expiresInSeconds <= 0 ? 900 : expiresInSeconds;
    }

    public string Code { get; init; }
    public string UserCode { get; init; }
    public string VerificationUri { get; init; }
    public string VerificationUriComplete { get; init; }
    public long IntervalSeconds { get; init; }
    public long ExpiresInSeconds { get; init; }

    public string OpenUrl => VerificationUriComplete.Length == 0 ? VerificationUri : VerificationUriComplete;

    public bool IsValid => Code.Length > 0 && VerificationUri.Length > 0;
}

public enum DevicePollState { Pending, SlowDown, Denied, Expired, Done, Failed }

public sealed record DeviceTokens(string AccessToken, string RefreshToken = "", string IdToken = "", long ExpiresInSeconds = 0,
    string Email = "")
{
    public AuthTokens Stored(DateTimeOffset now, string accountId = "") => new(
        AccessToken,
        RefreshToken.Length == 0 ? AccessToken : RefreshToken,
        IdToken,
        ExpiresInSeconds > 0 ? now.AddSeconds(ExpiresInSeconds) : AuthTokens.NeverExpires,
        accountId,
        Email);
}

public sealed record DevicePoll(DevicePollState State, DeviceTokens? Tokens = null, string Message = "");

public static class DeviceAuth
{
    public static DeviceCode ParseDeviceCode(string? body)
    {
        var o = ProviderJson.Object(body);
        return new DeviceCode(
            Str(o, "device_code", "deviceCode", "code", "device_auth_id"),
            Str(o, "user_code", "userCode", "code"),
            Str(o, "verification_uri", "verificationUri", "verification_url", "verificationUrl"),
            Str(o, "verification_uri_complete", "verificationUriComplete", "verification_url_complete", "verificationUrlComplete"),
            ProviderJson.Int(o, "interval", 5),
            ProviderJson.Int(o, "expires_in", ProviderJson.Int(o, "expiresIn", 900)));
    }

    public static DevicePoll ParsePoll(int status, string? body, DateTimeOffset? now = null)
    {
        var o = ProviderJson.Object(body);
        var error = Str(o, "error", "code").ToLowerInvariant();
        if (ProviderJson.Obj(o, "error") is { } nested) error = Str(nested, "code", "type", "message").ToLowerInvariant();
        var tokens = ParseTokens(body, now);
        if (status is >= 200 and < 300 && tokens.AccessToken.Length > 0) return new DevicePoll(DevicePollState.Done, tokens);
        if (error.Contains("authorization_pending") || error.Contains("pending") || status == 202 || status == 428)
            return new DevicePoll(DevicePollState.Pending);
        if (error.Contains("slow_down")) return new DevicePoll(DevicePollState.SlowDown);
        if (error.Contains("access_denied") || error.Contains("denied") || status == 403)
            return new DevicePoll(DevicePollState.Denied, Message: "The sign-in was declined.");
        if (error.Contains("expired") || status == 410)
            return new DevicePoll(DevicePollState.Expired, Message: "The code expired. Start again.");
        var description = Str(o, "error_description", "message");
        return new DevicePoll(DevicePollState.Failed, Message: description.Length == 0 ? $"Sign-in failed (HTTP {status})." : description);
    }

    public static DeviceTokens ParseTokens(string? body, DateTimeOffset? now = null)
    {
        var at = now ?? DateTimeOffset.UtcNow;
        var o = ProviderJson.Object(body);
        if (ProviderJson.Obj(o, "data") is { } data && !o.ContainsKey("access_token") && !o.ContainsKey("accessToken")) o = data;
        var email = Str(o, "email");
        if (email.Length == 0 && ProviderJson.Obj(o, "user") is { } user) email = Str(user, "email");
        if (email.Length == 0 && ProviderJson.Obj(o, "userInfo") is { } info) email = Str(info, "email");
        var expiresIn = ProviderJson.Int(o, "expires_in", ProviderJson.Int(o, "expiresIn", 0));
        if (expiresIn <= 0)
        {
            var expiresAt = ProviderUsageParsers.EpochSeconds(ProviderUsageParsers.First(o, "expiresAt", "expires_at"));
            if (expiresAt > 0) expiresIn = Math.Max(1, expiresAt - at.ToUnixTimeSeconds());
        }
        return new DeviceTokens(
            Str(o, "access_token", "accessToken", "token", "key", "api_key"),
            Str(o, "refresh_token", "refreshToken"),
            Str(o, "id_token", "idToken"),
            Math.Max(0, expiresIn),
            email.Contains('@') ? email : "");
    }

    public static string RandomToken(int bytes) => Pkce.RandomToken(bytes);

    public static string ExtractPasted(string? pasted, params string[] keys)
    {
        var text = (pasted ?? "").Trim();
        if (text.Length == 0) return "";
        if (text.StartsWith('{'))
        {
            var value = Str(ProviderJson.Object(text), keys);
            return value.Length == 0 ? text : value;
        }
        var marker = Math.Max(text.IndexOf('?'), text.IndexOf('#'));
        if (text.StartsWith("http", StringComparison.Ordinal) && marker > 0)
        {
            foreach (var pair in text[(marker + 1)..].Split('&', '#'))
            {
                var equals = pair.IndexOf('=');
                if (equals <= 0) continue;
                if (keys.Contains(pair[..equals]))
                {
                    var raw = pair[(equals + 1)..];
                    try { return Uri.UnescapeDataString(raw.Replace('+', ' ')); }
                    catch (UriFormatException) { return raw; }
                }
            }
        }
        return Regex.Replace(text, @"\s+", "");
    }

    public static string Absolute(string origin, string? url)
    {
        if (string.IsNullOrEmpty(url)) return "";
        if (url.StartsWith("https://", StringComparison.Ordinal) || url.StartsWith("http://", StringComparison.Ordinal)) return url;
        return origin + (url.StartsWith('/') ? "" : "/") + url;
    }

    private static readonly Regex DevinBearer = new(@"(?i)bearer\s+([A-Za-z0-9._~+/=-]{16,})", RegexOptions.Compiled);
    private static readonly Regex DevinOrgHeader = new(@"(?i)x-cog-org-id['""]?\s*[:=]\s*['""]?([A-Za-z0-9_-]+)", RegexOptions.Compiled);
    private static readonly Regex DevinOrgId = new(@"\b(org[-_][A-Za-z0-9]{6,})\b", RegexOptions.Compiled);

    public static (string Token, string Org) ParseDevinRequest(string? pasted)
    {
        var text = pasted ?? "";
        var bearer = DevinBearer.Match(text);
        var token = bearer.Success ? bearer.Groups[1].Value : "";
        var header = DevinOrgHeader.Match(text);
        var org = header.Success ? header.Groups[1].Value : "";
        if (org.Length == 0 && DevinOrgId.Match(text) is { Success: true } id) org = id.Groups[1].Value;
        if (token.Length == 0)
        {
            token = text.Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries)
                .Select(part => part.Trim('\'', '"'))
                .FirstOrDefault(part => part.StartsWith("auth1_", StringComparison.Ordinal)) ?? "";
        }
        return (token, org);
    }

    internal static string Str(JsonObject? o, params string[] keys)
    {
        if (o is null) return "";
        foreach (var key in keys)
        {
            if (o.TryGetPropertyValue(key, out var node) && node is JsonValue value
                && value.GetValueKind() == System.Text.Json.JsonValueKind.String)
            {
                var text = value.GetValue<string>();
                if (text.Length > 0 && text != "null") return text;
            }
        }
        return "";
    }
}
