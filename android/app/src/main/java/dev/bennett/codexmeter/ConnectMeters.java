package dev.bennett.codexmeter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONObject;

/** Only allowlisted meter data crosses this boundary. Never serialize a provider response. */
final class ConnectMeters {
    private static final Base64.Encoder ENCODE = Base64.getUrlEncoder().withoutPadding();
    private static final SecureRandom RANDOM = new SecureRandom();

    interface Transport {
        JSONObject call(String method, String path, JSONObject data) throws Exception;
    }

    static final class Reading {
        final String provider;
        final long at;
        final JSONObject summary;
        final boolean healthy;

        Reading(String provider, long at, JSONObject summary, boolean healthy) {
            this.provider = provider;
            this.at = at;
            this.summary = summary;
            this.healthy = healthy;
        }
    }

    private final SecretKeySpec refs;
    private final SecretKeySpec bodies;
    final Map<String, Reading> local = new LinkedHashMap<>();

    ConnectMeters(byte[] key) throws Exception {
        refs = new SecretKeySpec(derive(key, "account references"), "HmacSHA256");
        bodies = new SecretKeySpec(derive(key, "meter history"), "AES");
    }

    private static byte[] derive(byte[] key, String purpose) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(purpose.getBytes(StandardCharsets.UTF_8));
    }

    static byte[] unlock(char[] phrase, byte[] salt) throws Exception {
        if (phrase.length < 20 || salt.length != 16) throw new IOException();
        PBEKeySpec spec = new PBEKeySpec(phrase, salt, 600000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    String reference(String provider, String key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(refs);
        return ENCODE.encodeToString(mac.doFinal((provider + ":" + key).getBytes(StandardCharsets.UTF_8)));
    }

    void add(UsageProvider provider, String account, UsageSnapshot s, boolean healthy) throws Exception {
        if (s == null || account == null || account.isEmpty() || s.fetchedAtMillis <= 0) return;
        JSONArray windows = new JSONArray();
        window(windows, "5 hours", s.fiveHour);
        window(windows, "Weekly", s.weekly);
        window(windows, "Monthly", s.monthly);
        int index = 0;
        for (UsageLimit limit : s.additionalLimits) {
            if (windows.length() >= 8) break;
            String name = "Limit " + (++index);
            window(windows, name, limit.primary);
            window(windows, name + " secondary", limit.secondary);
        }
        if (windows.length() == 0) return;
        String name = provider == UsageProvider.CODEX ? "chatgpt"
                : provider == UsageProvider.CLAUDE_CODE ? "claude"
                : provider == UsageProvider.GROK_BUILD ? "grok_build" : provider.id;
        local.put(reference(provider.id, account), new Reading(name, s.fetchedAtMillis,
                new JSONObject().put("windows", windows), healthy));
    }

    private static void window(JSONArray windows, String label, UsageWindow w) throws Exception {
        if (w == null || windows.length() >= 8) return;
        JSONObject value = new JSONObject().put("name", label).put("usedPercent", w.usedPercent);
        if (w.resetAtEpochSeconds > 0 && w.resetAtEpochSeconds < 253402300800L) {
            value.put("resetsAt", w.resetAtEpochSeconds * 1000L);
        }
        windows.put(value);
    }

    private Cipher cipher(int mode, String ref, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, bodies, new GCMParameterSpec(128, iv));
        cipher.updateAAD(ref.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    String seal(String ref, Reading r, String salt) throws Exception {
        byte[] iv = new byte[12];
        RANDOM.nextBytes(iv);
        JSONObject value = new JSONObject().put("at", r.at).put("provider", r.provider).put("summary", r.summary);
        byte[] data = cipher(Cipher.ENCRYPT_MODE, ref, iv).doFinal(value.toString().getBytes(StandardCharsets.UTF_8));
        return "cm1." + salt + "." + ENCODE.encodeToString(iv) + "." + ENCODE.encodeToString(data);
    }

    JSONObject open(String ref, String body) throws Exception {
        String[] parts = body.split("[.]");
        if (parts.length != 4 || !"cm1".equals(parts[0])) throw new IOException();
        Cipher cipher = cipher(Cipher.DECRYPT_MODE, ref, Base64.getUrlDecoder().decode(parts[2]));
        return new JSONObject(new String(cipher.doFinal(Base64.getUrlDecoder().decode(parts[3])), StandardCharsets.UTF_8));
    }

    static JSONObject firstSnapshot(JSONObject state) throws Exception {
        JSONArray accounts = state.getJSONArray("accounts");
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject a = accounts.getJSONObject(i);
            JSONObject s = a.optJSONObject("snapshot");
            if (s != null && s.optString("bodySealed").startsWith("cm1.")) return a;
        }
        return null;
    }

    JSONArray history(Transport transport, String ref, long now) throws Exception {
        if (!ref.matches("[A-Za-z0-9_-]{43}")) throw new IOException();
        long start = now - 6 * 3600000L;
        JSONArray points = transport.call("GET", "/v1/accounts/" + ref + "/history?from=" + start, null)
                .getJSONArray("points");
        JSONArray out = new JSONArray();
        for (int i = points.length() - 1; i >= 0; i--) {
            JSONObject point = open(ref, points.getJSONObject(i).getString("bodySealed"));
            long at = point.getLong("at");
            if (at >= start && at <= now + 60000L) out.put(point);
        }
        return out;
    }

    JSONArray exchange(Transport transport, String salt) throws Exception {
        if (local.size() > 64) throw new IOException();
        JSONArray held = new JSONArray();
        for (Map.Entry<String, Reading> entry : local.entrySet()) {
            Reading r = entry.getValue();
            held.put(new JSONObject().put("ref", entry.getKey()).put("provider", r.provider).put("healthy", r.healthy));
        }
        JSONObject state = transport.call("POST", "/v1/state", new JSONObject().put("held", held));
        JSONObject first = firstSnapshot(state);
        if (first != null) {
            String body = first.getJSONObject("snapshot").getString("bodySealed");
            if (!body.startsWith("cm1." + salt + ".")) throw new IOException();
            open(first.getString("ref"), body);
        }
        JSONArray accounts = state.getJSONArray("accounts");
        JSONArray readings = new JSONArray();
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject a = accounts.getJSONObject(i);
            String ref = a.getString("ref");
            Reading r = local.get(ref);
            JSONObject snap = a.optJSONObject("snapshot");
            long last = snap == null ? 0 : snap.getLong("takenAt");
            if (r != null && r.healthy && a.optBoolean("youAreFetcher") && a.optBoolean("youHold")
                    && r.at > last && r.at <= state.getLong("now") + 60000L) {
                JSONObject upload = new JSONObject().put("takenAt", r.at).put("summary", r.summary)
                        .put("bodySealed", seal(ref, r, salt));
                JSONObject result = transport.call("PUT", "/v1/accounts/" + ref + "/snapshot", upload);
                if (!result.optBoolean("ok")) throw new IOException();
                readings.put(new JSONObject().put("ref", ref).put("provider", r.provider).put("at", r.at).put("summary", r.summary));
            } else if (snap != null && snap.optString("bodySealed").startsWith("cm1.")) {
                readings.put(open(ref, snap.getString("bodySealed")).put("ref", ref));
            }
        }
        return readings;
    }
}
