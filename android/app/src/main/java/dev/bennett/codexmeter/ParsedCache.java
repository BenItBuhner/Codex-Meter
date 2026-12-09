package dev.bennett.codexmeter;

import java.util.concurrent.ConcurrentHashMap;

final class ParsedCache {
    private ParsedCache() {}

    interface Parser<T> {
        T parse(String raw) throws Exception;
    }

    private static final ConcurrentHashMap<String, Object[]> CACHE = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    static <T> T get(String key, String raw, Parser<T> parser) throws Exception {
        Object[] hit = CACHE.get(key);
        if (hit != null && (hit[0] == raw || hit[0].equals(raw))) {
            return (T) hit[1];
        }
        T parsed = parser.parse(raw);
        CACHE.put(key, new Object[] {raw, parsed});
        return parsed;
    }
}
