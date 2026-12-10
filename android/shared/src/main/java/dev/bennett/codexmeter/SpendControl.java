package dev.bennett.codexmeter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.json.JSONException;
import org.json.JSONObject;

public final class SpendControl {
    public static final String SOURCE_WORKSPACE = "workspace_spend_controls";

    public final boolean reached;
    public final String source;
    public final String limit;
    public final String used;
    public final String remaining;
    public final int usedPercent;
    public final int remainingPercent;
    public final long resetAfterSeconds;
    public final long resetAtEpochSeconds;

    public SpendControl(boolean reached, String source, String limit, String used,
            String remaining, int usedPercent, int remainingPercent, long resetAfterSeconds,
            long resetAtEpochSeconds) {
        this.reached = reached;
        this.source = Text.clean(source);
        this.limit = Text.clean(limit);
        this.used = Text.clean(used);
        this.remaining = Text.clean(remaining);
        this.usedPercent = clampPercent(usedPercent);
        this.remainingPercent = clampPercent(remainingPercent);
        this.resetAfterSeconds = Math.max(0L, resetAfterSeconds);
        this.resetAtEpochSeconds = Math.max(0L, resetAtEpochSeconds);
    }

    public boolean hasUsageData() {
        return numericLimit() != null || numericUsed() != null || numericRemaining() != null
                || usedPercent >= 0 || remainingPercent >= 0;
    }

    public int effectiveRemainingPercent() {
        if (remainingPercent >= 0) {
            return remainingPercent;
        }
        if (usedPercent >= 0) {
            return 100 - usedPercent;
        }
        BigDecimal total = numericLimit();
        BigDecimal left = numericRemaining();
        if (total == null || left == null || total.signum() <= 0) {
            return -1;
        }
        return clampPercent(left.max(BigDecimal.ZERO).multiply(BigDecimal.valueOf(100))
                .divide(total, 0, RoundingMode.HALF_UP).intValue());
    }

    public int effectiveUsedPercent() {
        if (usedPercent >= 0) {
            return usedPercent;
        }
        int left = effectiveRemainingPercent();
        return left < 0 ? -1 : 100 - left;
    }

    public BigDecimal numericLimit() {
        return parseAmount(limit);
    }

    public BigDecimal numericUsed() {
        return parseAmount(used);
    }

    public BigDecimal numericRemaining() {
        BigDecimal explicit = parseAmount(remaining);
        if (explicit != null) {
            return explicit;
        }
        BigDecimal total = numericLimit();
        BigDecimal spent = numericUsed();
        return total == null || spent == null ? null : total.subtract(spent);
    }

    public boolean showsResetCountdown() {
        return resetAtEpochSeconds > 0L || resetAfterSeconds > 0L;
    }

    public long resetAtMillis() {
        return resetAtEpochSeconds > 0L ? resetAtEpochSeconds * 1000L : 0L;
    }

    public long effectiveResetAtMillis(long observedAtMillis) {
        long explicit = resetAtMillis();
        if (explicit > 0L) {
            return explicit;
        }
        if (resetAfterSeconds <= 0L || observedAtMillis <= 0L
                || resetAfterSeconds > (Long.MAX_VALUE - observedAtMillis) / 1000L) {
            return 0L;
        }
        return observedAtMillis + resetAfterSeconds * 1000L;
    }

    public String sourceLabel() {
        return SOURCE_WORKSPACE.equals(source) || source.isEmpty()
                ? "Workspace spend limit" : "Spend limit";
    }

    public static int pluralQuantity(BigDecimal amount) {
        if (amount == null) {
            return 0;
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        if (normalized.scale() <= 0
                && normalized.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0
                && normalized.signum() >= 0) {
            return normalized.intValue();
        }
        return Integer.MAX_VALUE;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject individual = new JSONObject();
        if (!source.isEmpty()) {
            individual.put("source", source);
        }
        if (!limit.isEmpty()) {
            individual.put("limit", limit);
        }
        if (!used.isEmpty()) {
            individual.put("used", used);
        }
        if (!remaining.isEmpty()) {
            individual.put("remaining", remaining);
        }
        if (usedPercent >= 0) {
            individual.put("used_percent", usedPercent);
        }
        if (remainingPercent >= 0) {
            individual.put("remaining_percent", remainingPercent);
        }
        if (resetAfterSeconds > 0L) {
            individual.put("reset_after_seconds", resetAfterSeconds);
        }
        if (resetAtEpochSeconds > 0L) {
            individual.put("reset_at", resetAtEpochSeconds);
        }
        JSONObject object = new JSONObject();
        object.put("reached", reached);
        object.put("individual_limit", individual);
        return object;
    }

    public static SpendControl fromJson(JSONObject object) {
        if (object == null || object.isNull("individual_limit")) {
            return null;
        }
        JSONObject individual = object.optJSONObject("individual_limit");
        if (individual == null) {
            return null;
        }
        SpendControl control = new SpendControl(
                object.optBoolean("reached", false),
                stringValue(individual, "source"),
                stringValue(individual, "limit"),
                stringValue(individual, "used"),
                stringValue(individual, "remaining"),
                percentValue(individual, "used_percent"),
                percentValue(individual, "remaining_percent"),
                longValue(individual, "reset_after_seconds"),
                longValue(individual, "reset_at"));
        return control.hasUsageData() ? control : null;
    }

    private static String stringValue(JSONObject object, String key) {
        Object value = object.opt(key);
        if (value == null || JSONObject.NULL.equals(value)) {
            return "";
        }
        if (value instanceof Number) {
            try {
                return new BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
            } catch (NumberFormatException ignored) {
                return String.valueOf(value);
            }
        }
        return String.valueOf(value);
    }

    private static int percentValue(JSONObject object, String key) {
        Object value = object.opt(key);
        if (value instanceof Number) {
            double number = ((Number) value).doubleValue();
            return Double.isNaN(number) || Double.isInfinite(number)
                    ? -1 : clampPercent((int) Math.round(number));
        }
        if (value instanceof String) {
            BigDecimal parsed = parseAmount(((String) value).replace("%", ""));
            return parsed == null ? -1
                    : clampPercent(parsed.setScale(0, RoundingMode.HALF_UP).intValue());
        }
        return -1;
    }

    private static long longValue(JSONObject object, String key) {
        Object value = object.opt(key);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            BigDecimal parsed = parseAmount((String) value);
            return parsed == null ? 0L : parsed.setScale(0, RoundingMode.HALF_UP).longValue();
        }
        return 0L;
    }

    private static BigDecimal parseAmount(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim().replace(",", "").replace("_", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static int clampPercent(int value) {
        return value < 0 ? -1 : Math.min(100, value);
    }
}
