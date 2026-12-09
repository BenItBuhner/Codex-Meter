package dev.bennett.codexmeter;

public final class Text {
    private Text() {
    }

    public static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    public static String orDefault(String value, String fallback) {
        String cleaned = clean(value);
        return cleaned.isEmpty() ? fallback : cleaned;
    }

    public static String clip(String value, int max) {
        String cleaned = clean(value);
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, cutPoint(cleaned, max));
    }

    public static String ellipsize(String value, int max) {
        String cleaned = clean(value);
        if (cleaned.length() <= max) return cleaned;
        return cleaned.substring(0, cutPoint(cleaned, max - 1)).trim() + "…";
    }

    private static int cutPoint(String value, int max) {
        int end = Math.max(0, max);
        return end > 0 && Character.isHighSurrogate(value.charAt(end - 1)) ? end - 1 : end;
    }
}
