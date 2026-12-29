package dev.bennett.codexmeter;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/** Device enrollment, agent management and opt-in sync. No remote commands. */
final class ConnectClient {
    static final String ORIGIN = BuildConfig.CONNECT_ORIGIN;
    private static final String ALIAS = "codex_meter_connect_v1";
    private static final java.util.concurrent.ScheduledExecutorService IO = Executors.newSingleThreadScheduledExecutor();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final java.util.concurrent.atomic.AtomicBoolean REFRESHING =
            new java.util.concurrent.atomic.AtomicBoolean();

    private ConnectClient() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("connect_session", Context.MODE_PRIVATE);
    }

    static boolean hasPending(Context c) {
        return prefs(c).contains("pending");
    }

    static boolean linked(Context c) {
        return prefs(c).contains("device");
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String nonce() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return encode(bytes);
    }

    static String challenge(String verifier) throws Exception {
        return encode(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
    }

    static boolean accepts(Uri uri, String state, long age) {
        if (uri == null || !"dev.bennett.codexmeter".equals(uri.getScheme())
                || !"connect".equals(uri.getEncodedAuthority()) || !"/complete".equals(uri.getEncodedPath())
                || uri.getFragment() != null || age < 0 || age > 600000L || !state.matches("[A-Za-z0-9_-]{43}")) return false;
        String code = uri.getQueryParameter("code");
        return uri.getQueryParameters("state").size() == 1 && state.equals(uri.getQueryParameter("state"))
                && uri.getQueryParameters("code").size() == 1 && code != null && code.matches("[A-Za-z0-9_-]{43}");
    }

    static void begin(Activity a) {
        IO.execute(() -> {
            try {
                if (linked(a) || ORIGIN.isEmpty()) throw new IOException();
                String verifier = nonce();
                String state = nonce();
                JSONObject pending = new JSONObject().put("proof", verifier).put("state", state)
                        .put("created", System.currentTimeMillis()).put("origin", ORIGIN);
                if (!prefs(a).edit().putString("pending", SecureTokenStore.seal(ALIAS, pending.toString())).commit()) {
                    throw new IOException();
                }
                Uri url = Uri.parse(ORIGIN + "/connect/android").buildUpon().appendQueryParameter("state", state)
                        .appendQueryParameter("challenge", challenge(verifier)).build();
                a.runOnUiThread(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    try {
                        a.startActivity(new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE));
                    } catch (android.content.ActivityNotFoundException unavailable) {
                        message(a, "Open a browser to sign in.");
                    }
                });
            } catch (Exception unavailable) {
                message(a, "Could not start sign-in. Try again.");
            }
        });
    }

    private static JSONObject read(Context c, String key) throws Exception {
        String sealed = prefs(c).getString(key, null);
        if (sealed == null || ORIGIN.isEmpty()) throw new IOException();
        JSONObject data = new JSONObject(SecureTokenStore.open(ALIAS, sealed));
        if (!ORIGIN.equals(data.getString("origin"))) throw new IOException();
        return data;
    }

    static void finish(Activity a, Uri uri) {
        IO.execute(() -> {
            try {
                JSONObject pending = read(a, "pending");
                if (linked(a) || !accepts(uri, pending.getString("state"),
                        System.currentTimeMillis() - pending.getLong("created"))) return;
                if (!prefs(a).edit().remove("pending").commit()) throw new IOException();
                JSONObject data = request("POST", "/v1/android/exchange", null, new JSONObject()
                        .put("code", uri.getQueryParameter("code")).put("verifier", pending.getString("proof")));
                data.getString("token");
                data.getString("deviceId");
                data.put("origin", ORIGIN);
                if (!prefs(a).edit().putString("device", SecureTokenStore.seal(ALIAS, data.toString())).commit()) {
                    throw new IOException();
                }
                CloudSync.State state = new CloudSync.State();
                state.signedIn = true;
                state.syncOn = false;
                state.name = "This phone";
                state.method = "Codex Meter";
                CloudSync.save(a, state);
                a.runOnUiThread(() -> {
                    if (!a.isDestroyed() && !a.isFinishing()) a.startActivity(CloudAccountActivity.intent(a));
                });
            } catch (Exception unavailable) {
                message(a, "Could not connect. Start sign-in again.");
            } finally {
                a.runOnUiThread(a::finish);
            }
        });
    }

    private static void message(Activity a, String text) {
        a.runOnUiThread(() -> Toast.makeText(a.getApplicationContext(), text, Toast.LENGTH_LONG).show());
    }

    static void refresh(Activity a, Runnable done) {
        if (linked(a) && REFRESHING.compareAndSet(false, true)) update(a, null, false, done);
    }

    static void update(Activity a, String removeAgent, boolean signOut, Runnable done) {
        IO.execute(() -> {
            try {
                JSONObject session = read(a, "device");
                String token = session.getString("token");
                if (signOut) {
                    request("DELETE", "/v1/devices/" + session.getString("deviceId"), token, null);
                    clear(a);
                } else {
                    if (removeAgent != null) {
                        if (!removeAgent.matches("[A-Za-z0-9_-]{1,32}")) throw new IOException();
                        request("DELETE", "/v1/agents/" + removeAgent, token, null);
                        CloudSync.State s = CloudSync.load(a);
                        s.agents.removeIf(agent -> agent.id.equals(removeAgent));
                        CloudSync.save(a, s);
                    } else {
                        JSONArray agents = request("GET", "/v1/agents", token, null).getJSONArray("agents");
                        CloudSync.State s = CloudSync.load(a);
                        s.agents.clear();
                        for (int i = 0; i < agents.length(); i++) s.agents.add(agent(agents.getJSONObject(i)));
                        CloudSync.save(a, s);
                    }
                }
                a.runOnUiThread(() -> { if (!a.isDestroyed() && !a.isFinishing()) done.run(); });
            } catch (SignedOut revoked) {
                clear(a);
                message(a, "This phone has been signed out.");
                a.runOnUiThread(() -> { if (!a.isDestroyed() && !a.isFinishing()) a.recreate(); });
            } catch (Exception unavailable) {
                message(a, "Could not reach Connect. Check your connection and try again.");
            } finally {
                if (removeAgent == null && !signOut) REFRESHING.set(false);
            }
        });
    }

    private static void clear(Context c) {
        prefs(c).edit().clear().apply();
        CloudSync.signOut(c);
    }

    static boolean sharing(Context c) {
        return linked(c) && prefs(c).getBoolean("sharing", false);
    }

    static boolean paired(Context c) {
        return prefs(c).contains("meters");
    }

    static String syncStatus(Context c) {
        if (!sharing(c)) return paired(c) ? "Paused. Previously shared readings remain available" : "Off";
        if (prefs(c).getBoolean("syncError", false)) return "Sync failed. Showing the last saved readings";
        long at = prefs(c).getLong("synced", 0);
        return at == 0 ? "Waiting for sync" : "Synced " + CloudSync.ago(at, System.currentTimeMillis());
    }

    static JSONArray readings(Context c) {
        try {
            return new JSONArray(linked(c) ? prefs(c).getString("readings", "[]")
                    : c.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE).getString("examples", "[]"));
        } catch (org.json.JSONException damaged) {
            return new JSONArray();
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean QUEUED =
            new java.util.concurrent.atomic.AtomicBoolean();

    static void usageChanged(Context c) {
        if (!sharing(c) || !QUEUED.compareAndSet(false, true)) return;
        Context app = c.getApplicationContext();
        long delay = Math.max(3000L, Math.min(3600000L,
                prefs(app).getLong("nextSync", 0) - System.currentTimeMillis()));
        IO.schedule(() -> {
            QUEUED.set(false);
            if (sharing(app) && System.currentTimeMillis() >= prefs(app).getLong("nextSync", 0)) {
                sync(app, null, null, false);
            }
        }, delay, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    static void pause(Activity a, Runnable done) {
        prefs(a).edit().putBoolean("sharing", false).apply();
        done.run();
    }

    static void refreshReadings(Activity a, Runnable done) {
        if (!sharing(a)) return;
        IO.execute(() -> {
            if (sharing(a) && System.currentTimeMillis() >= prefs(a).getLong("nextSync", 0)) {
                sync(a, null, done, false);
            }
        });
    }

    static void history(androidx.appcompat.app.AppCompatActivity a, String ref, String title) {
        IO.execute(() -> {
            try {
                JSONObject setup = read(a, "meters");
                String token = read(a, "device").getString("token");
                ConnectMeters meters = new ConnectMeters(Base64.getUrlDecoder().decode(setup.getString("key")));
                JSONArray history = meters.history((method, path, data) -> request(method, path, token, data),
                        ref, System.currentTimeMillis());
                java.text.DateFormat time = android.text.format.DateFormat.getTimeFormat(a);
                StringBuilder lines = new StringBuilder();
                for (int i = 0; i < history.length(); i++) {
                    JSONObject reading = history.getJSONObject(i);
                    if (i > 0) lines.append("\n\n");
                    lines.append(time.format(new java.util.Date(reading.getLong("at"))));
                    JSONArray windows = reading.getJSONObject("summary").getJSONArray("windows");
                    for (int j = 0; j < windows.length(); j++) {
                        JSONObject window = windows.getJSONObject(j);
                        lines.append("\n").append(window.getString("name")).append("  ")
                                .append(window.getInt("usedPercent")).append("%");
                    }
                }
                a.runOnUiThread(() -> {
                    if (!a.isDestroyed() && !a.isFinishing() && linked(a)) {
                        new AppDialog(a).setTitle(title + " · Last 6 hours")
                                .setMessage(lines.length() == 0 ? "No recent readings." : lines.toString())
                                .setPositiveButton("Done", null).show();
                    }
                });
            } catch (SignedOut revoked) {
                clear(a);
                message(a, "This phone has been signed out.");
            } catch (Exception unavailable) {
                message(a, "Could not load synced history. Try again later.");
            }
        });
    }

    static void startSync(Activity a, char[] phrase, Runnable done) {
        String device = prefs(a).getString("device", null);
        if (device == null) {
            message(a, "Sign in to connect this phone.");
            return;
        }
        IO.execute(() -> {
            try {
                if (!device.equals(prefs(a).getString("device", null)) || (phrase != null && paired(a))) return;
                sync(a, phrase, done, true);
            } finally {
                if (phrase != null) java.util.Arrays.fill(phrase, '\0');
            }
        });
    }

    private static void sync(Context c, char[] phrase, Runnable done, boolean manual) {
        SharedPreferences p = prefs(c);
        try {
            String token = read(c, "device").getString("token");
            boolean firstPair = false;
            if (phrase != null) {
                JSONObject first = ConnectMeters.firstSnapshot(request("GET", "/v1/state", token, null));
                firstPair = first == null;
                byte[] salt = new byte[16];
                RANDOM.nextBytes(salt);
                String body = first == null ? "" : first.getJSONObject("snapshot").getString("bodySealed");
                if (first != null) salt = Base64.getUrlDecoder().decode(body.split("[.]")[1]);
                byte[] key = ConnectMeters.unlock(phrase, salt);
                if (first != null) new ConnectMeters(key).open(first.getString("ref"), body);
                JSONObject data = new JSONObject().put("origin", ORIGIN).put("salt", encode(salt)).put("key", encode(key));
                if (!p.edit().putString("meters", SecureTokenStore.seal(ALIAS, data.toString())).commit()) {
                    throw new IOException();
                }
            }
            JSONObject setup = read(c, "meters");
            if (manual) p.edit().putBoolean("sharing", true).apply();
            ConnectMeters meters = new ConnectMeters(Base64.getUrlDecoder().decode(setup.getString("key")));
            for (UsageProvider provider : UsageProvider.values()) {
                if (!sharing(c)) return;
                if (!ProviderPreferences.isEnabled(c, provider) || DemoMode.isOn(c, provider)) continue;
                synchronized (ProviderAccountSlots.refreshLock(provider)) {
                    for (ProviderAccountSlots.Account a : ProviderAccountSlots.accounts(c, provider)) {
                        UsageSnapshot snapshot = a.active ? ProviderPreferences.loadSnapshot(c, provider) : a.snapshot;
                        meters.add(provider, a.key, snapshot, !a.needsSignIn && (!a.active
                                || ProviderPreferences.getLastError(c, provider).isEmpty()));
                    }
                }
            }
            if (firstPair && meters.local.values().stream().noneMatch(r -> r.healthy)) {
                p.edit().remove("sharing").remove("meters").apply();
                message((Activity) c, "Refresh a signed-in provider before setting up sync.");
                return;
            }
            JSONArray readings = meters.exchange((method, path, data) -> {
                if (!sharing(c)) throw new IOException();
                return request(method, path, token, data);
            }, setup.getString("salt"));
            long now = System.currentTimeMillis();
            p.edit().putString("readings", readings.toString()).putLong("synced", now)
                    .putLong("nextSync", now + 60000L).remove("syncError").remove("failures").apply();
        } catch (SignedOut revoked) {
            clear(c);
            if (manual) message((Activity) c, "This phone has been signed out.");
        } catch (Exception unavailable) {
            if (phrase != null && !p.contains("synced")) p.edit().remove("sharing").remove("meters").apply();
            int failures = Math.min(7, p.getInt("failures", 0) + 1);
            p.edit().putBoolean("syncError", true).putInt("failures", failures)
                    .putLong("nextSync", System.currentTimeMillis() + Math.min(3600000L, 30000L << failures)).apply();
            if (manual) message((Activity) c, phrase == null ? "Could not sync. Try again later."
                    : "Check your sync passphrase and connection, then try again.");
        } finally {
            if (done != null) {
                Activity a = (Activity) c;
                a.runOnUiThread(() -> { if (!a.isDestroyed() && !a.isFinishing()) done.run(); });
            }
        }
    }

    static CloudSync.Agent agent(JSONObject data) throws Exception {
        JSONArray scopes = data.getJSONArray("scopes");
        boolean refresh = false;
        boolean resets = false;
        for (int i = 0; i < scopes.length(); i++) {
            refresh |= "usage:refresh".equals(scopes.getString(i));
            resets |= "resets:use".equals(scopes.getString(i));
        }
        return new CloudSync.Agent(data.getString("id"), data.getString("name"), data.getLong("created"),
                data.optLong("lastUsed"), refresh, resets);
    }

    private static final class SignedOut extends IOException {
        private static final long serialVersionUID = 1L;
    }

    private static JSONObject request(String method, String path, String token, JSONObject body) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(ORIGIN + path).openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestMethod(method);
            if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                try (OutputStream stream = connection.getOutputStream()) {
                    stream.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            if (status == 401 && token != null) throw new SignedOut();
            if (status == 204 || (status == 404 && "DELETE".equals(method) && path.startsWith("/v1/agents/"))) {
                return new JSONObject();
            }
            if (status != 200 && status != 201) throw new IOException();
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (bytes.size() + n > 262144) throw new IOException();
                    bytes.write(buffer, 0, n);
                }
                return new JSONObject(bytes.toString("UTF-8"));
            }
        } finally {
            connection.disconnect();
        }
    }
}
