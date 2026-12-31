package dev.bennett.codexmeter;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The Codex Meter account as this device sees it: who is signed in, the devices that sync usage,
 * which device fetches each provider account, and the agents connected over MCP. Provider tokens
 * never enter this model; it holds only what the sync server returns.
 */
final class CloudSync {
    private static final String PREFS = "cloud_sync";
    private static final String KEY_STATE = "state";

    static final class Device {
        final String id;
        final String name;
        final String platform;
        final boolean thisDevice;
        final boolean online;
        final long lastSeen;
        final List<String> fetches;

        Device(String id, String name, String platform, boolean thisDevice, boolean online, long lastSeen, List<String> fetches) {
            this.id = id;
            this.name = name;
            this.platform = platform;
            this.thisDevice = thisDevice;
            this.online = online;
            this.lastSeen = lastSeen;
            this.fetches = fetches;
        }

        boolean desktop() {
            return "windows".equals(platform) || "macos".equals(platform) || "linux".equals(platform);
        }
    }

    static final class Agent {
        final String id;
        final String name;
        final long connected;
        final long lastUsed;
        boolean refresh;
        boolean resets;

        Agent(String id, String name, long connected, long lastUsed, boolean refresh, boolean resets) {
            this.id = id;
            this.name = name;
            this.connected = connected;
            this.lastUsed = lastUsed;
            this.refresh = refresh;
            this.resets = resets;
        }
    }

    static final class State {
        boolean signedIn;
        boolean syncOn;
        String name = "";
        String method = "";
        final List<Device> devices = new ArrayList<>();
        final List<Agent> agents = new ArrayList<>();

        Device thisDevice() {
            for (Device d : devices) {
                if (d.thisDevice) return d;
            }
            return null;
        }

        Agent agent(String id) {
            for (Agent a : agents) {
                if (a.id.equals(id)) return a;
            }
            return null;
        }
    }

    private CloudSync() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static State load(Context c) {
        return parse(prefs(c).getString(KEY_STATE, null));
    }

    /** Screen-local, read-only view. Writers still get independent mutable copies from load(). */
    static final class Preview {
        private String previous;
        private State state = new State();

        State read(Context c) {
            String raw = prefs(c).getString(KEY_STATE, null);
            if (!java.util.Objects.equals(previous, raw)) {
                state = parse(raw);
                previous = raw;
            }
            return state;
        }
    }

    private static State parse(String raw) {
        State s = new State();
        if (raw == null) return s;
        try {
            JSONObject o = new JSONObject(raw);
            s.signedIn = o.optBoolean("signedIn");
            s.syncOn = o.optBoolean("syncOn", false);
            s.name = o.optString("name");
            s.method = o.optString("method");
            JSONArray devices = o.optJSONArray("devices");
            for (int i = 0; devices != null && i < devices.length(); i++) {
                JSONObject d = devices.getJSONObject(i);
                List<String> fetches = new ArrayList<>();
                JSONArray f = d.optJSONArray("fetches");
                for (int j = 0; f != null && j < f.length(); j++) fetches.add(f.getString(j));
                s.devices.add(new Device(d.getString("id"), d.getString("name"), d.getString("platform"),
                        d.optBoolean("thisDevice"), d.optBoolean("online"), d.optLong("lastSeen"),
                        Collections.unmodifiableList(fetches)));
            }
            JSONArray agents = o.optJSONArray("agents");
            for (int i = 0; agents != null && i < agents.length(); i++) {
                JSONObject a = agents.getJSONObject(i);
                s.agents.add(new Agent(a.getString("id"), a.getString("name"), a.optLong("connected"),
                        a.optLong("lastUsed"), a.optBoolean("refresh", true), a.optBoolean("resets")));
            }
        } catch (JSONException broken) {
            // A damaged cache reads as signed out; the next sync rewrites it.
            return new State();
        }
        return s;
    }

    static void save(Context c, State s) {
        try {
            JSONObject o = new JSONObject();
            o.put("signedIn", s.signedIn).put("syncOn", s.syncOn).put("name", s.name).put("method", s.method);
            JSONArray devices = new JSONArray();
            for (Device d : s.devices) {
                devices.put(new JSONObject().put("id", d.id).put("name", d.name).put("platform", d.platform)
                        .put("thisDevice", d.thisDevice).put("online", d.online).put("lastSeen", d.lastSeen)
                        .put("fetches", new JSONArray(d.fetches)));
            }
            o.put("devices", devices);
            JSONArray agents = new JSONArray();
            for (Agent a : s.agents) {
                agents.put(new JSONObject().put("id", a.id).put("name", a.name).put("connected", a.connected)
                        .put("lastUsed", a.lastUsed).put("refresh", a.refresh).put("resets", a.resets));
            }
            o.put("agents", agents);
            prefs(c).edit().putString(KEY_STATE, o.toString()).apply();
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static void signOut(Context c) {
        prefs(c).edit().clear().apply();
    }

    /** "Fetches Claude and ChatGPT" from provider display names. */
    static String fetchesLine(List<String> names) {
        if (names.isEmpty()) return "";
        if (names.size() == 1) return "Fetches " + names.get(0);
        return "Fetches " + String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    static String ago(long then, long now) {
        long min = Math.max(0, (now - then) / 60_000L);
        if (min < 1) return "Just now";
        if (min < 60) return min + " min ago";
        long hours = min / 60;
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = hours / 24;
        return days + (days == 1 ? " day ago" : " days ago");
    }
}
