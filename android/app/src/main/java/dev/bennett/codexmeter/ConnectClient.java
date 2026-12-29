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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/** Device enrollment and MCP management only. Never reads provider accounts. */
final class ConnectClient {
    static final String ORIGIN = BuildConfig.CONNECT_ORIGIN;
    private static final String ALIAS = "codex_meter_connect_v1";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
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
