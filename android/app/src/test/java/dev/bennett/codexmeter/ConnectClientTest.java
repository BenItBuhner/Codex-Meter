package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public final class ConnectClientTest {
    @Test public void challengeMatchesRfc7636() throws Exception {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
                ConnectClient.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
    }

    @Test public void callbackRequiresExactDestinationStateLifetimeAndOneCode() {
        String state = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
        String code = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789abcdefg";
        String url = "dev.bennett.codexmeter://connect/complete?state=" + state + "&code=" + code;
        assertTrue(ConnectClient.accepts(Uri.parse(url), state, 1000));
        assertFalse(ConnectClient.accepts(Uri.parse(url), code, 1000));
        assertFalse(ConnectClient.accepts(Uri.parse(url), state, 600001));
        assertFalse(ConnectClient.accepts(Uri.parse(url + "&code=" + code), state, 0));
        assertFalse(ConnectClient.accepts(Uri.parse(url.replace("connect/", "other/")), state, 0));
        assertFalse(ConnectClient.accepts(Uri.parse(url.replace("/complete", "/wrong")), state, 0));
        assertFalse(ConnectClient.accepts(Uri.parse(url.replace(code, "bad")), state, 0));
    }

    @Test public void readPermissionDoesNotImplyRefreshOrReset() throws Exception {
        JSONArray scopes = new JSONArray().put("usage:read");
        JSONObject json = new JSONObject().put("id", "id").put("name", "Assistant")
                .put("created", 12).put("scopes", scopes);
        CloudSync.Agent read = ConnectClient.agent(json);
        assertFalse(read.refresh);
        assertFalse(read.resets);
        scopes.put("usage:refresh");
        assertTrue(ConnectClient.agent(json).refresh);
        assertFalse(ConnectClient.agent(json).resets);
        scopes.put("resets:use");
        assertTrue(ConnectClient.agent(json).resets);
    }
}
