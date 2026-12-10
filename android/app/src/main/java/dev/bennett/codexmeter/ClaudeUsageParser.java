package dev.bennett.codexmeter;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

public final class ClaudeUsageParser {
    public static final long FIVE_HOUR_SECONDS = 5L * 60L * 60L;
    public static final long SEVEN_DAY_SECONDS = 7L * 24L * 60L * 60L;
    public static final long MONTH_SECONDS = 30L * 24L * 60L * 60L;
    static final String LIMIT_ID_PREFIX = "claude_";
    private static final String[] LEGACY_FABLE_KEYS = {
            "seven_day_fable", "fable_seven_day", "fable_weekly"};

    private ClaudeUsageParser() {
    }

    public static UsageSnapshot parse(String body, String planLabel, long fetchedAtMillis)
            throws Exception {
        JSONObject root = new JSONObject(body == null ? "" : body);
        UsageWindow fiveHour = null;
        UsageWindow weekly = null;
        List<UsageLimit> extra = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean sessionListed = root.optJSONObject("five_hour") != null;

        JSONArray rows = root.optJSONArray("limits");
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                String kind = row.optString("kind", "").trim().toLowerCase(Locale.ROOT);
                String group = row.optString("group", "").trim().toLowerCase(Locale.ROOT);
                JSONObject scopeObject = row.optJSONObject("scope");
                if (scopeObject != null && scopeObject.toString().toLowerCase(Locale.ROOT)
                        .contains("\"all models\"")) continue;
                String scope = scopeName(scopeObject);
                if (scope.isEmpty() && "session".equals(kind)) sessionListed = true;
                UsageWindow window = meter(row, windowSeconds(kind, group));
                if (window == null) continue;
                if (scope.isEmpty() && "session".equals(kind) && fiveHour == null) {
                    fiveHour = window;
                } else if (scope.isEmpty() && "weekly_all".equals(kind) && weekly == null) {
                    weekly = window;
                } else {
                    String id = LIMIT_ID_PREFIX + (scope.isEmpty() ? kind
                            : group.isEmpty() ? "scoped_" + slug(scope)
                            : group + "_scoped_" + slug(scope));
                    if (!seen.add(id)) continue;
                    extra.add(new UsageLimit(id, scope.isEmpty() ? humanize(kind) : scope + " only",
                            "", true, reached(window), window, null));
                }
            }
        }

        if (fiveHour == null) fiveHour = window(root.optJSONObject("five_hour"), FIVE_HOUR_SECONDS);
        if (weekly == null) weekly = window(root.optJSONObject("seven_day"), SEVEN_DAY_SECONDS);
        if (fiveHour == null && sessionListed) fiveHour = new UsageWindow(0, FIVE_HOUR_SECONDS, 0L, 0L);
        String fableId = LIMIT_ID_PREFIX + "weekly_scoped_fable";
        if (!seen.contains(fableId)) {
            for (String key : LEGACY_FABLE_KEYS) {
                UsageWindow window = window(root.optJSONObject(key), SEVEN_DAY_SECONDS);
                if (window != null) {
                    extra.add(new UsageLimit(fableId, "Fable only", "", true, reached(window),
                            window, null));
                    break;
                }
            }
        }

        boolean limitReached = reached(fiveHour) || reached(weekly);
        for (UsageLimit limit : extra) {
            limitReached |= limit.limitReached;
        }

        UsageLimit extraUsage = extraUsage(root.optJSONObject("extra_usage"));
        if (extraUsage != null) {
            extra.add(extraUsage);
        }

        return new UsageSnapshot(planLabel == null ? "" : planLabel, !limitReached,
                limitReached, fiveHour, weekly, null, extra, null, -1, fetchedAtMillis);
    }

    static UsageWindow meter(JSONObject row, long windowSeconds) {
        if (row == null || row.isNull("percent")) return null;
        double percent = row.optDouble("percent", Double.NaN);
        if (Double.isNaN(percent) || Double.isInfinite(percent)) return null;
        return new UsageWindow((int) Math.round(percent), windowSeconds, 0L,
                parseResetSeconds(row.opt("resets_at")));
    }

    static long windowSeconds(String kind, String group) {
        if ("session".equals(group) || kind.startsWith("session")) return FIVE_HOUR_SECONDS;
        if (group.startsWith("month") || kind.startsWith("month")) return MONTH_SECONDS;
        return SEVEN_DAY_SECONDS;
    }

    static String scopeName(JSONObject scope) {
        if (scope == null) return "";
        for (String key : new String[] {"model", "surface"}) {
            Object value = scope.opt(key);
            String name = "";
            if (value instanceof JSONObject) {
                name = ((JSONObject) value).optString("display_name", "");
                if (name.trim().isEmpty() || "null".equals(name)) {
                    name = ((JSONObject) value).optString("id", "");
                }
            } else if (value instanceof String) {
                name = (String) value;
            }
            name = name.trim();
            if (!name.isEmpty() && !"null".equals(name)) {
                return name;
            }
        }
        return "";
    }

    static String slug(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    static String humanize(String kind) {
        String spaced = kind.replace('_', ' ').trim();
        if (spaced.isEmpty()) return "Additional usage";
        return spaced.substring(0, 1).toUpperCase(Locale.ROOT) + spaced.substring(1);
    }

    static UsageWindow window(JSONObject object, long windowSeconds) {
        if (object == null || object.isNull("utilization")) return null;
        double utilization = object.optDouble("utilization", Double.NaN);
        if (Double.isNaN(utilization) || Double.isInfinite(utilization)) return null;
        return new UsageWindow((int) Math.round(utilization), windowSeconds, 0L,
                parseResetSeconds(object.opt("resets_at")));
    }

    static UsageLimit extraUsage(JSONObject object) {
        if (object == null || !object.optBoolean("is_enabled", false)) return null;
        if (object.isNull("utilization")) return null;
        double utilization = object.optDouble("utilization", Double.NaN);
        if (Double.isNaN(utilization) || Double.isInfinite(utilization)) return null;
        UsageWindow window = new UsageWindow((int) Math.round(utilization), MONTH_SECONDS, 0L,
                parseResetSeconds(object.opt("resets_at")));
        return new UsageLimit(LIMIT_ID_PREFIX + "extra_usage", "Extra usage", "", true,
                window.usedPercent >= 100, window, null);
    }

    static long parseResetSeconds(Object value) {
        if (value == null || value == JSONObject.NULL) return 0L;
        if (value instanceof Number) return ProviderUsageParsers.epochSeconds(value);
        String text = String.valueOf(value).trim();
        if (text.isEmpty() || "null".equals(text)) return 0L;
        if (text.matches("\\d+(\\.\\d+)?")) return ProviderUsageParsers.epochSeconds(text);
        try {
            return Math.max(0L, OffsetDateTime.parse(text).toEpochSecond());
        } catch (DateTimeParseException ignored) {
        }
        try {
            return Math.max(0L, LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC));
        } catch (DateTimeParseException ignored) {
            return 0L;
        }
    }

    private static boolean reached(UsageWindow window) {
        return window != null && window.usedPercent >= 100;
    }

    private static final int MAX_PLAN_NAME = 40;
    private static final java.util.regex.Pattern PLAN_NAME = java.util.regex.Pattern.compile(
            "^[\\p{L}\\p{N}](?:[\\p{L}\\p{N} .+-]{0,38}[\\p{L}\\p{N}+])?$");

    public static String planLabel(String profileBody) {
        if (profileBody == null || profileBody.isEmpty()) return "";
        try {
            JSONObject root = new JSONObject(profileBody);
            JSONObject account = root.optJSONObject("account");
            JSONObject organization = root.optJSONObject("organization");
            String display = organization == null || organization.isNull("plan_display_name")
                    ? "" : organization.optString("plan_display_name", "").trim();
            if (display.length() <= MAX_PLAN_NAME && PLAN_NAME.matcher(display).matches()) {
                return display;
            }
            String tier = organization == null ? ""
                    : organization.optString("rate_limit_tier", "").toLowerCase(Locale.ROOT);
            String type = organization == null ? ""
                    : organization.optString("organization_type", "").toLowerCase(Locale.ROOT);
            if (type.contains("enterprise")) return "Enterprise";
            if (type.contains("team")) return "Team";
            if (tier.contains("max_20x") || tier.contains("ultra") || type.contains("ultra")) {
                return "Ultra";
            }
            if (tier.contains("max_5x")) return "Max";
            if (type.contains("max") || (account != null && account.optBoolean("has_claude_max"))) {
                return "Max";
            }
            if (type.contains("pro") || (account != null && account.optBoolean("has_claude_pro"))) {
                return "Pro";
            }
            if (type.contains("free")) return "Free";
        } catch (Exception ignored) {
        }
        return "";
    }

    public static String currentPlanName(String saved) {
        if (saved == null) return "";
        String trimmed = saved.trim();
        if (trimmed.equalsIgnoreCase("Max 20x")) return "Ultra";
        if (trimmed.equalsIgnoreCase("Max 5x")) return "Max";
        return trimmed;
    }

    public static String email(String profileBody) {
        if (profileBody == null || profileBody.isEmpty()) return "";
        try {
            JSONObject account = new JSONObject(profileBody).optJSONObject("account");
            if (account == null) return "";
            String email = account.optString("email", "");
            return email.isEmpty() ? account.optString("email_address", "") : email;
        } catch (Exception ignored) {
            return "";
        }
    }

    public static String organizationUuid(String profileBody) {
        if (profileBody == null || profileBody.isEmpty()) return "";
        try {
            JSONObject organization = new JSONObject(profileBody).optJSONObject("organization");
            return organization == null ? "" : organization.optString("uuid", "");
        } catch (Exception ignored) {
            return "";
        }
    }
}
