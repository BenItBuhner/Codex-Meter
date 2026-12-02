package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyStore;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes.dex */
@SuppressLint({"ApplySharedPref"})
public final class SecureTokenStore {
    private static final String KEY_ALIAS = "codex_meter_auth_key_v1";
    private static final String KEY_BLOB = "blob";
    private static final Object LOCK = new Object();
    /**
     * Whether each provider has usable tokens, by prefs file. Asking means a Keystore decrypt,
     * which the screens did on the main thread for every provider on every redraw; the answer only
     * changes on save and clear, which keep it current.
     */
    /** Bumps on every save or clear, so screens can tell their cached account list is old. */
    static final java.util.concurrent.atomic.AtomicInteger CHANGES =
            new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> SIGNED_IN =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final String PREFS = "secure_auth_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private SecureTokenStore() {
    }

    /** Codex (ChatGPT) credentials: the original, unchanged storage slot. */
    public static void save(Context context, AuthTokens authTokens) throws Exception {
        save(context, UsageProvider.CODEX, authTokens);
    }

    public static AuthTokens load(Context context) {
        return load(context, UsageProvider.CODEX);
    }

    public static boolean isSignedIn(Context context) {
        return load(context) != null;
    }

    public static void clear(Context context) {
        clear(context, UsageProvider.CODEX);
    }

    public static boolean isSignedIn(Context context, UsageProvider provider) {
        Boolean known = SIGNED_IN.get(prefsName(provider));
        return known != null ? known : load(context, provider) != null;
    }

    /** Each provider gets its own prefs file and Keystore key so sign-outs never cross over. */
    private static String prefsName(UsageProvider provider) {
        return provider == UsageProvider.CODEX ? PREFS : "secure_auth_" + provider.id + "_v1";
    }

    private static String keyAlias(UsageProvider provider) {
        return provider == UsageProvider.CODEX ? KEY_ALIAS
                : "codex_meter_" + provider.id + "_auth_key_v1";
    }

    /**
     * Saves the tokens a sign-in (not a token refresh) returned. Signing in again over a saved
     * sign-in can be a different account, whose numbers must never show the old account's plan,
     * email, history or held reading, so those go first; see {@link SignInAccount}.
     */
    public static void saveSignIn(Context context, UsageProvider provider, AuthTokens authTokens)
            throws Exception {
        AuthTokens previous = DemoMode.isOn(context, provider) ? null : load(context, provider);
        save(context, provider, authTokens);
        forgetPreviousAccount(context, provider, previous, authTokens);
    }

    /**
     * What a sign-in forgets of the one before it. Split from {@link #saveSignIn} so tests can
     * run it without the Android Keystore.
     */
    static SignInAccount.Change forgetPreviousAccount(Context context, UsageProvider provider,
            AuthTokens previous, AuthTokens authTokens) {
        SignInAccount.Change change = SignInAccount.compare(previous, authTokens);
        if (change == SignInAccount.Change.SAME) return change;
        DiagnosticLog.info(context, "auth", "sign_in_account_changed", "provider", provider.id,
                "change", change.name().toLowerCase(java.util.Locale.ROOT));
        if (change == SignInAccount.Change.DIFFERENT) {
            // The earlier account isn't lost: it stays as another account to switch back to, and
            // an account added before comes back with its own numbers and history.
            ProviderAccountSlots.park(context, provider, previous);
            ProviderPreferences.clearProvider(context, provider);
            ProviderAccountSlots.adopt(context, provider, authTokens);
        } else {
            ProviderPreferences.clearReading(context, provider);
        }
        RefillHold.clear(context, provider);
        return change;
    }

    public static void save(Context context, UsageProvider provider, AuthTokens authTokens)
            throws Exception {
        // A real sign-in replaces the demo account: its sample usage goes first.
        if (!DemoMode.isDemoTokens(authTokens) && DemoMode.isOn(context, provider)) {
            DemoMode.clear(context, provider);
        }
        synchronized (LOCK) {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(1, getOrCreateKey(keyAlias(provider)));
            byte[] ciphertext = cipher.doFinal(authTokens.toJson().toString().getBytes(StandardCharsets.UTF_8));
            JSONObject blob = new JSONObject();
            blob.put("iv", Base64.getEncoder().encodeToString(cipher.getIV()));
            blob.put("ct", Base64.getEncoder().encodeToString(ciphertext));
            if (!context.getSharedPreferences(prefsName(provider), 0).edit().putString(KEY_BLOB, blob.toString()).commit()) {
                throw new Exception("Could not persist encrypted credentials.");
            }
            SIGNED_IN.put(prefsName(provider), authTokens.isUsable());
            CHANGES.incrementAndGet();
        }
    }

    public static AuthTokens load(Context context, UsageProvider provider) {
        AuthTokens authTokens = null;
        synchronized (LOCK) {
            SharedPreferences sharedPreferences =
                    context.getSharedPreferences(prefsName(provider), 0);
            String stored = sharedPreferences.getString(KEY_BLOB, null);
            if (stored != null && !stored.isEmpty()) {
                try {
                    JSONObject blob = new JSONObject(stored);
                    byte[] iv = Base64.getDecoder().decode(blob.getString("iv"));
                    byte[] ciphertext = Base64.getDecoder().decode(blob.getString("ct"));
                    Cipher cipher = Cipher.getInstance(TRANSFORMATION);
                    cipher.init(2, getOrCreateKey(keyAlias(provider)), new GCMParameterSpec(128, iv));
                    AuthTokens decoded = AuthTokens.fromJson(new JSONObject(new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)));
                    if (!decoded.isUsable()) {
                        decoded = null;
                    }
                    authTokens = decoded;
                } catch (Exception e) {
                    sharedPreferences.edit().remove(KEY_BLOB).commit();
                }
            }
            SIGNED_IN.put(prefsName(provider), authTokens != null);
        }
        return authTokens;
    }

    public static void clear(Context context, UsageProvider provider) {
        DemoMode.clear(context, provider);
        synchronized (LOCK) {
            SIGNED_IN.put(prefsName(provider), false);
            CHANGES.incrementAndGet();
            context.getSharedPreferences(prefsName(provider), 0).edit().clear().commit();
            try {
                KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
                keyStore.load(null);
                if (keyStore.containsAlias(keyAlias(provider))) {
                    keyStore.deleteEntry(keyAlias(provider));
                }
            } catch (Exception error) {
                // The tokens are already gone with the preferences; a leftover key can't decrypt
                // anything, but it should show up in diagnostics.
                DiagnosticLog.error(context, "auth", "token_key_delete_failed", error,
                        "provider", provider.id);
            }
        }
    }

    /** Encrypts {@code plain} with the Keystore key {@code alias}: "iv" and "ct" in base64. */
    static String seal(String alias, String plain) throws Exception {
        synchronized (LOCK) {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(1, getOrCreateKey(alias));
            byte[] ciphertext = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return new JSONObject()
                    .put("iv", Base64.getEncoder().encodeToString(cipher.getIV()))
                    .put("ct", Base64.getEncoder().encodeToString(ciphertext))
                    .toString();
        }
    }

    /** Reverses {@link #seal}. */
    static String open(String alias, String sealed) throws Exception {
        synchronized (LOCK) {
            JSONObject blob = new JSONObject(sealed);
            byte[] iv = Base64.getDecoder().decode(blob.getString("iv"));
            byte[] ciphertext = Base64.getDecoder().decode(blob.getString("ct"));
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(2, getOrCreateKey(alias), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        }
    }

    private static SecretKey getOrCreateKey(String alias) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        Key key = keyStore.getKey(alias, null);
        if (key instanceof SecretKey) {
            return (SecretKey) key;
        }
        KeyGenerator keyGenerator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        keyGenerator.init(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
        return keyGenerator.generateKey();
    }
}
