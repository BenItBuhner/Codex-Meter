package dev.bennett.codexmeter;

import static org.junit.Assert.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public final class ConnectMetersTest {
    private static final String SALT = "AAAAAAAAAAAAAAAAAAAAAA";
    private static final String ACCOUNT = "email:example@example.invalid";

    private UsageSnapshot sample(long at) {
        return new UsageSnapshot("private plan", true, false, new UsageWindow(37, 18000, 100, 1900000000),
                new UsageWindow(55, 604800, 0, 0), 8, at);
    }

    private static final class Service implements ConnectMeters.Transport {
        final List<String> requests = new ArrayList<>();
        JSONObject snapshot;
        JSONObject account;
        boolean elected = true;

        public JSONObject call(String method, String path, JSONObject data) throws Exception {
            requests.add(method + " " + path + " " + data);
            if ("POST".equals(method)) {
                assertEquals("/v1/state", path);
                JSONArray held = data.getJSONArray("held");
                if (account == null) account = held.getJSONObject(0);
                account.put("youHold", held.length() > 0 && held.getJSONObject(0).getBoolean("healthy"))
                        .put("youAreFetcher", elected).put("snapshot", snapshot);
                return new JSONObject().put("accounts", new JSONArray().put(account)).put("now", 100000)
                        .put("commands", new JSONArray().put(new JSONObject().put("kind", "use_reset")));
            }
            assertEquals("PUT", method);
            assertEquals("/v1/accounts/" + account.getString("ref") + "/snapshot", path);
            snapshot = data;
            return new JSONObject().put("ok", true);
        }
    }

    @Test public void summaryAndSealedBodyNeverContainAccountMetadataOrCredits() throws Exception {
        ConnectMeters m = new ConnectMeters(new byte[32]);
        m.add(UsageProvider.CODEX, ACCOUNT, sample(2000), true);
        Service service = new Service();
        m.exchange(service, SALT);
        assertEquals(2, service.requests.size());
        String payload = service.requests.toString();
        assertFalse(payload.contains("example"));
        assertFalse(payload.contains("private plan"));
        assertFalse(payload.contains("resetCredits"));
        assertFalse(payload.contains("use_reset"));
        assertEquals("chatgpt", service.account.getString("provider"));
        JSONObject first = service.snapshot.getJSONObject("summary").getJSONArray("windows").getJSONObject(0);
        assertEquals(37, first.getInt("usedPercent"));
        assertEquals(1900000000000L, first.getLong("resetsAt"));
        String ref = service.account.getString("ref");
        String body = service.snapshot.getString("bodySealed");
        assertFalse(m.open(ref, body).toString().contains("private plan"));
        assertThrows(java.security.GeneralSecurityException.class, () -> m.open("another", body));
        byte[] wrong = new byte[32];
        wrong[0] = 1;
        assertThrows(java.security.GeneralSecurityException.class, () -> new ConnectMeters(wrong).open(ref, body));
    }

    @Test public void readerWithoutCredentialsCanReadAndOnlyElectedHolderCanAdvance() throws Exception {
        ConnectMeters m = new ConnectMeters(new byte[32]);
        Service s = new Service();
        m.add(UsageProvider.CODEX, ACCOUNT, sample(2000), true);
        m.exchange(s, SALT);
        ConnectMeters second = new ConnectMeters(new byte[32]);
        assertEquals(2000, second.exchange(s, SALT).getJSONObject(0).getLong("at"));
        second.add(UsageProvider.CODEX, ACCOUNT, sample(1000), true);
        second.exchange(s, SALT);
        assertEquals(4, s.requests.size());
        second.add(UsageProvider.CODEX, ACCOUNT, sample(3000), true);
        s.elected = false;
        second.exchange(s, SALT);
        assertEquals(5, s.requests.size());
        s.elected = true;
        second.exchange(s, SALT);
        assertEquals(7, s.requests.size());
        assertEquals(3000, s.snapshot.getLong("takenAt"));
        second.exchange(s, SALT);
        assertEquals(8, s.requests.size());
    }

    @Test public void failuresDoNotCreateFalseReadingsOrSendCommands() throws Exception {
        ConnectMeters m = new ConnectMeters(new byte[32]);
        m.add(UsageProvider.CODEX, "", sample(2000), true);
        m.add(UsageProvider.CODEX, ACCOUNT, null, true);
        assertTrue(m.local.isEmpty());
        m.add(UsageProvider.CODEX, ACCOUNT, sample(2000), false);
        Service s = new Service();
        assertEquals(0, m.exchange(s, SALT).length());
        assertEquals(1, s.requests.size());
        assertThrows(IOException.class, () -> m.exchange((method, path, data) -> {
            throw new IOException();
        }, SALT));
        assertThrows(IOException.class, () -> ConnectMeters.unlock(new char[1], new byte[16]));
    }
}
