package dev.bennett.codexmeter.wear;

import dev.bennett.codexmeter.Text;
import dev.bennett.codexmeter.UsageSnapshot;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class WearProvidersState {
    static final int MAX_ITEM_BYTES = 90_000;
    static final int MAX_USAGE_BYTES = 6_000;
    static final int MAX_ERROR_CHARS = 160;
    public static final int MAX_PROVIDERS = 24;

    public final List<Entry> providers;
    public final String phoneSelectedId;
    public final long updatedAtMillis;

    public WearProvidersState(List<Entry> providers, String phoneSelectedId,
            long updatedAtMillis) {
        List<Entry> copy = new ArrayList<>();
        if (providers != null) {
            for (Entry entry : providers) {
                if (entry != null && copy.size() < MAX_PROVIDERS && find(copy, entry.id) == null) {
                    copy.add(entry);
                }
            }
        }
        this.providers = Collections.unmodifiableList(copy);
        this.phoneSelectedId = normalizeId(phoneSelectedId);
        this.updatedAtMillis = Math.max(0L, updatedAtMillis);
    }

    public Entry find(String id) {
        return find(providers, normalizeId(id));
    }

    public static String mergedWith(String id) {
        if ("grok".equals(id)) return "cursor";
        if ("cursor".equals(id)) return "grok";
        if ("opencode_free".equals(id)) return "opencode_go";
        if ("opencode_go".equals(id)) return "opencode_free";
        return "";
    }

    public Entry resolve(String watchChoiceId) {
        Entry chosen = find(watchChoiceId);
        if (chosen != null) return chosen;
        chosen = find(mergedWith(normalizeId(watchChoiceId)));
        if (chosen != null) return chosen;
        chosen = find(phoneSelectedId);
        if (chosen != null) return chosen;
        for (Entry entry : providers) {
            if (entry.signedIn) return entry;
        }
        return providers.isEmpty() ? null : providers.get(0);
    }

    public JSONObject toJson() throws JSONException {
        int count = providers.size();
        JSONObject[] items = new JSONObject[count];
        int[] sizes = new int[count];
        int total = 128;
        for (int i = 0; i < count; i++) {
            items[i] = providers.get(i).toJson(0);
            sizes[i] = bytes(items[i]);
            total += sizes[i] + 1;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (providers.get(i).id.equals(phoneSelectedId)) order.add(0, i);
            else order.add(i);
        }
        for (int i : order) {
            Entry entry = providers.get(i);
            if (entry.snapshot == null || entry.snapshot.additionalLimits.isEmpty()) continue;
            int spare = MAX_ITEM_BYTES - total;
            int low = 0;
            int high = entry.snapshot.additionalLimits.size();
            JSONObject best = items[i];
            int bestSize = sizes[i];
            while (low < high) {
                int mid = (low + high + 1) / 2;
                JSONObject candidate = entry.toJson(mid);
                int size = bytes(candidate);
                if (candidate.has("usage") && size - sizes[i] <= spare) {
                    low = mid;
                    best = candidate;
                    bestSize = size;
                } else {
                    high = mid - 1;
                }
            }
            total += bestSize - sizes[i];
            items[i] = best;
            sizes[i] = bestSize;
        }
        JSONArray list = new JSONArray();
        for (JSONObject item : items) list.put(item);
        JSONObject json = new JSONObject();
        json.put("providers", list);
        json.put("phone_selected", phoneSelectedId);
        json.put("updated_at_millis", updatedAtMillis);
        return json;
    }

    private static int bytes(JSONObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8).length;
    }

    public static WearProvidersState fromJson(JSONObject json) {
        if (json == null) return null;
        List<Entry> entries = new ArrayList<>();
        JSONArray list = json.optJSONArray("providers");
        if (list != null) {
            for (int i = 0; i < list.length(); i++) {
                Entry entry = Entry.fromJson(list.optJSONObject(i));
                if (entry != null) entries.add(entry);
            }
        }
        return new WearProvidersState(entries, json.optString("phone_selected", ""),
                json.optLong("updated_at_millis", 0L));
    }

    public static String normalizeId(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    private static Entry find(List<Entry> entries, String id) {
        if (id == null || id.isEmpty()) return null;
        for (Entry entry : entries) {
            if (entry.id.equals(id)) return entry;
        }
        return null;
    }

    public static final class Entry {
        public final String id;
        public final String displayName;
        public final boolean signedIn;
        public final UsageSnapshot snapshot;
        public final String lastError;

        public Entry(String id, String displayName, boolean signedIn, UsageSnapshot snapshot,
                String lastError) {
            this.id = normalizeId(id);
            String name = displayName == null ? "" : displayName.trim();
            this.displayName = name.isEmpty() ? this.id : name;
            this.signedIn = signedIn;
            this.snapshot = signedIn ? snapshot : null;
            this.lastError = Text.ellipsize(lastError, MAX_ERROR_CHARS);
        }

        JSONObject toJson(int limits) throws JSONException {
            JSONObject json = new JSONObject();
            json.put("id", id);
            json.put("name", displayName);
            json.put("signed_in", signedIn);
            if (snapshot != null) {
                JSONObject usage = snapshot.withFirstLimits(limits).toJson();
                if (usage.toString().getBytes(StandardCharsets.UTF_8).length <= MAX_USAGE_BYTES) {
                    json.put("usage", usage);
                }
            }
            if (!lastError.isEmpty()) json.put("error", lastError);
            return json;
        }

        static Entry fromJson(JSONObject json) {
            if (json == null) return null;
            String id = normalizeId(json.optString("id", ""));
            if (id.isEmpty()) return null;
            return new Entry(id, json.optString("name", id),
                    json.optBoolean("signed_in", false),
                    UsageSnapshot.fromJson(json.optJSONObject("usage")),
                    json.optString("error", ""));
        }
    }
}
