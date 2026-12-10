package dev.bennett.codexmeter;

import android.content.Context;
import java.util.Map;
import org.json.JSONObject;

public abstract class ProviderClient {
    public static final String API_KEY_ACCOUNT = "api_key";

    public final UsageProvider provider;

    protected ProviderClient(UsageProvider provider) {
        this.provider = provider;
    }

    public static final class Unauthorized extends Exception {
        private static final long serialVersionUID = 1L;
        public Unauthorized(String message) {
            super(message);
        }
    }

    public static final class Session {
        public final String verifier = DeviceAuth.randomToken(48);
        public final String challenge = DeviceAuth.s256(verifier);
        public final String state = DeviceAuth.randomToken(24);
        public DeviceAuth.DeviceCode device;
        public final JSONObject extra = new JSONObject();
    }

    public DeviceAuth.DeviceCode startDevice(Context context, Session session) throws Exception {
        throw new UnsupportedOperationException("No device sign-in for " + provider.displayName);
    }

    public DeviceAuth.Poll pollDevice(Context context, Session session) throws Exception {
        throw new UnsupportedOperationException("No device sign-in for " + provider.displayName);
    }

    public AuthTokens finishDevice(Context context, Session session, DeviceAuth.Tokens tokens)
            throws Exception {
        return tokens.toAuthTokens(System.currentTimeMillis(), "");
    }

    public String loopbackPath() {
        return "/callback";
    }

    public int loopbackPort() {
        return 0;
    }

    public String loopbackAuthUrl(String redirectUri, Session session) throws Exception {
        throw new UnsupportedOperationException("No browser sign-in for " + provider.displayName);
    }

    public AuthTokens finishLoopback(Context context, Session session,
            Map<String, String> parameters, String redirectUri) throws Exception {
        throw new UnsupportedOperationException("No browser sign-in for " + provider.displayName);
    }

    public String pasteUrl(Session session) {
        throw new UnsupportedOperationException("No paste sign-in for " + provider.displayName);
    }

    public String pasteHint() {
        return "Paste what the page shows after you sign in.";
    }

    public AuthTokens finishPaste(Context context, Session session, String pasted)
            throws Exception {
        throw new UnsupportedOperationException("No paste sign-in for " + provider.displayName);
    }

    public AuthTokens fromApiKey(Context context, String key) throws Exception {
        String clean = key == null ? "" : key.trim();
        if (clean.isEmpty()) throw new Exception("Paste a key first.");
        AuthTokens tokens = new AuthTokens(clean, clean, "", 0L, API_KEY_ACCOUNT, "");
        fetch(context, tokens);
        return tokens;
    }

    public AuthTokens connectWithoutAccount(Context context) throws Exception {
        throw new UnsupportedOperationException(provider.displayName + " needs a sign-in.");
    }

    public boolean canRefresh(AuthTokens tokens) {
        return false;
    }

    public AuthTokens refresh(Context context, AuthTokens tokens) throws Exception {
        return tokens;
    }

    public abstract UsageSnapshot fetch(Context context, AuthTokens tokens) throws Exception;

    protected static boolean isApiKey(AuthTokens tokens) {
        return API_KEY_ACCOUNT.equals(tokens.accountId);
    }

    protected ProviderHttp.Response check(ProviderHttp.Response response, String what)
            throws Exception {
        if (response.status == 401) {
            throw new Unauthorized(provider.displayName + " rejected the saved sign-in.");
        }
        if (response.ok()) return response;
        switch (response.status) {
            case 403:
                throw new Unauthorized(provider.displayName + " denied " + what
                        + " for this account.");
            case 404:
                throw new Exception("The " + provider.displayName + " " + what
                        + " endpoint is unavailable or has changed.");
            case 429:
                throw new Exception(provider.displayName
                        + " is rate-limiting checks. Try again in a few minutes.");
            default:
                throw new Exception(OAuthClient.readError(response.body, provider.displayName
                        + " " + what + " failed (HTTP " + response.status + ")."));
        }
    }

    protected static long now() {
        return System.currentTimeMillis();
    }

    protected UsageSnapshot nonEmpty(UsageSnapshot snapshot) throws Exception {
        if (!snapshot.hasDisplayableData()) {
            throw new Exception(provider.displayName + " returned no recognizable usage data.");
        }
        return snapshot;
    }
}
