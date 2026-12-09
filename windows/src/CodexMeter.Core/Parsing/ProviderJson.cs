using System.Globalization;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace CodexMeter.Core.Parsing;

public static class ProviderJson
{
    private static readonly JsonNodeOptions NodeOptions = new() { PropertyNameCaseInsensitive = false };
    private static readonly JsonDocumentOptions DocumentOptions = new() { AllowTrailingCommas = true, MaxDepth = 256 };

    public static JsonObject Object(string? text)
    {
        if (string.IsNullOrWhiteSpace(text)) return new JsonObject();
        try
        {
            return JsonNode.Parse(text.Trim(), NodeOptions, DocumentOptions) as JsonObject ?? new JsonObject();
        }
        catch (Exception error) when (error is JsonException or ArgumentException or InvalidOperationException)
        {
            return new JsonObject();
        }
    }

    public static JsonNode? Get(JsonObject? o, string key)
    {
        if (o is null) return null;
        try { return o.TryGetPropertyValue(key, out var value) ? value : null; }
        catch (ArgumentException) { return null; }
    }

    public static bool Has(JsonObject? o, string key) => Get(o, key) is not null;

    public static JsonObject? Obj(JsonObject? o, string key) => Get(o, key) as JsonObject;

    public static JsonArray? Arr(JsonObject? o, string key) => Get(o, key) as JsonArray;

    public static bool IsNull(JsonNode? node) => node is null || (node is JsonValue v && v.GetValueKind() == JsonValueKind.Null);

    public static string Text(JsonNode? node)
    {
        if (node is null) return "null";
        if (node is JsonValue value)
        {
            return value.GetValueKind() switch
            {
                JsonValueKind.String => value.GetValue<string>(),
                JsonValueKind.True => "true",
                JsonValueKind.False => "false",
                JsonValueKind.Null => "null",
                _ => value.ToJsonString(),
            };
        }
        return node.ToJsonString();
    }

    public static string String(JsonObject? o, string key, string fallback = "")
    {
        var node = Get(o, key);
        return IsNull(node) ? fallback : Text(node);
    }

    public static bool Bool(JsonObject? o, string key, bool fallback)
    {
        if (Get(o, key) is not JsonValue value) return fallback;
        switch (value.GetValueKind())
        {
            case JsonValueKind.True: return true;
            case JsonValueKind.False: return false;
            case JsonValueKind.String:
                var text = value.GetValue<string>();
                if (text.Equals("true", StringComparison.OrdinalIgnoreCase)) return true;
                if (text.Equals("false", StringComparison.OrdinalIgnoreCase)) return false;
                return fallback;
            default: return fallback;
        }
    }

    public static long Int(JsonObject? o, string key, long fallback)
    {
        var number = Number(Get(o, key));
        if (double.IsNaN(number) || double.IsInfinity(number)) return fallback;
        if (number >= long.MaxValue) return long.MaxValue;
        if (number <= long.MinValue) return long.MinValue;
        return (long)number;
    }

    public static double Number(JsonNode? node)
    {
        if (node is not JsonValue value) return double.NaN;
        switch (value.GetValueKind())
        {
            case JsonValueKind.Number:
                return value.TryGetValue<double>(out var d) ? d : double.Parse(value.ToJsonString(), CultureInfo.InvariantCulture);
            case JsonValueKind.String:
                return double.TryParse(value.GetValue<string>().Trim(), NumberStyles.Float, CultureInfo.InvariantCulture, out var parsed)
                    ? parsed : double.NaN;
            default:
                return double.NaN;
        }
    }

    public static DateTimeOffset? JwtExpiry(string? token)
    {
        var payload = Json.JwtPayload(token);
        var exp = Number(Get(payload, "exp"));
        return double.IsNaN(exp) || exp <= 0 ? null : DateTimeOffset.FromUnixTimeSeconds((long)exp);
    }

    public static string JwtEmail(string? token)
    {
        var payload = Json.JwtPayload(token);
        var email = String(payload, "email");
        return email.Contains('@') ? email : "";
    }
}
