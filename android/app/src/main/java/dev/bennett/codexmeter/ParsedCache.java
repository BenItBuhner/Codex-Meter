package dev.bennett.codexmeter;

import java.util.concurrent.ConcurrentHashMap;

final class ParsedCache {
    private ParsedCache() {}

    interface Parser<T> {
        T parse(String raw) throws Exception;
    }

    private static final ConcurrentHashMap<String, Object[]> CACHE = new ConcurrentHashMap<>();

    static <T> T get(String key, String raw, Parser<T> parser) throws Exception {
        return get(key, raw, 0L, parser);
    }

    /** Keep one entry per key even when the timestamp changes but the response does not. */
    @SuppressWarnings("unchecked")
    static <T> T get(String key, String raw, long timestamp, Parser<T> parser) throws Exception {
        Object[] hit = CACHE.get(key);
        if (hit != null && (long) hit[2] == timestamp && (hit[0] == raw || hit[0].equals(raw))) {
            return (T) hit[1];
        }
        T parsed = parser.parse(raw);
        CACHE.put(key, new Object[] {raw, parsed, timestamp});
        return parsed;
    }
}
