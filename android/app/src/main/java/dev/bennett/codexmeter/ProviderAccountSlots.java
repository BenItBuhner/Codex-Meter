package dev.bennett.codexmeter;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import dev.bennett.codexmeter.wear.PhoneWearSync;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

@android.annotation.SuppressLint("ApplySharedPref")
public final class ProviderAccountSlots {
    private static final String PREFS = "codex_meter_account_slots_v1";
    private static final String KEY_ALIAS = "codex_meter_parked_accounts_key_v1";
    private static final String SUFFIX_PARKED = "_parked";
    private static final String SUFFIX_ORDER = "_order";
    private static final Object STORE_LOCK = new Object();

    interface Sealer {
        String seal(String plain) throws Exception;

        String open(String sealed) throws Exception;
    }

    static Sealer sealer = new Sealer() {
        @Override
        public String seal(String plain) throws Exception {
            return SecureTokenStore.seal(KEY_ALIAS, plain);
        }

        @Override
        public String open(String sealed) throws Exception {
            return SecureTokenStore.open(KEY_ALIAS, sealed);
        }
    };

    private ProviderAccountSlots() {
    }

    public static final class Account {
        public final String key;
        public final String label;
        public final String plan;
        public final boolean active;

        Account(String key, String label, String plan, boolean active) {
            this.key = key;
            this.label = label;
            this.plan = plan;
            this.active = active;
        }

        public String summary() {
            return plan.isEmpty() ? label : label + " · " + plan;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Object refreshLock(UsageProvider provider) {
        switch (provider) {
            case CODEX:
                return UsageApi.NETWORK_LOCK;
            case CLAUDE_CODE:
                return ClaudeUsageApi.LOCK;
            case GROK_BUILD:
                return GrokBuildUsageApi.LOCK;
            default:
                return ProviderUsageApi.LOCK;
        }
    }

    public static List<Account> accounts(Context context, UsageProvider provider) {
        List<Account> out = new ArrayList<>();
        AuthTokens tokens = SecureTokenStore.load(context, provider);
        String activeKey = tokens == null ? null : SignInAccount.key(tokens);
        Account active = tokens == null ? null
                : new Account(activeKey == null ? "" : activeKey, activeLabel(context, provider, tokens),
                        ProviderAccounts.plan(context, provider), true);
        JSONArray parked = parked(context, provider);
        List<String> order = order(context, provider);
        boolean activeListed = false;
        for (String key : order) {
            if (active != null && !activeListed && key.equals(active.key)) {
                out.add(active);
                activeListed = true;
                continue;
            }
            JSONObject record = find(parked, key);
            if (record != null) out.add(fromRecord(record));
        }
        if (active != null && !activeListed) out.add(0, active);
        for (int i = 0; i < parked.length(); i++) {
            JSONObject record = parked.optJSONObject(i);
            if (record != null && !order.contains(record.optString("key"))) {
                out.add(fromRecord(record));
            }
        }
        return out;
    }

    public static int count(Context context, UsageProvider provider) {
        return parked(context, provider).length()
                + (SecureTokenStore.isSignedIn(context, provider) ? 1 : 0);
    }

    public static boolean hasOthers(Context context, UsageProvider provider) {
        return parked(context, provider).length() > 0;
    }

    private static String activeLabel(Context context, UsageProvider provider, AuthTokens tokens) {
        String email = ProviderAccounts.email(context, provider);
        return email.isEmpty() ? labelFor(tokens, "") : email;
    }

    static String labelFor(AuthTokens tokens, String email) {
        if (email != null && !email.trim().isEmpty()) return email.trim();
        if (tokens != null && !tokens.email.isEmpty()) return tokens.email;
        String ending = SignInAccount.keyEnding(tokens);
        if (tokens != null && ProviderClient.API_KEY_ACCOUNT.equals(tokens.accountId)) {
            return ending.isEmpty() ? "API key" : "API key ending " + ending;
        }
        return "Signed in";
    }

    private static Account fromRecord(JSONObject record) {
        return new Account(record.optString("key"), record.optString("label", "Signed in"),
                record.optString("plan", ""), false);
    }

    static void park(Context context, UsageProvider provider, AuthTokens tokens) {
        if (tokens == null || DemoMode.isDemoTokens(tokens)) return;
        String key = SignInAccount.key(tokens);
        if (key.isEmpty()) return;
        try {
            JSONObject record = new JSONObject()
                    .put("key", key)
                    .put("label", activeLabel(context, provider, tokens))
                    .put("plan", ProviderAccounts.plan(context, provider))
                    .put("tokens", sealer.seal(tokens.toJson().toString()))
                    .put("state", ProviderPreferences.exportAccount(context, provider))
                    .put("parked_at", System.currentTimeMillis());
            synchronized (STORE_LOCK) {
                JSONArray parked = without(parked(context, provider), key);
                parked.put(record);
                List<String> order = order(context, provider);
                if (!order.contains(key)) order.add(key);
                save(context, provider, parked, order);
            }
            DiagnosticLog.info(context, "auth", "account_set_aside", "provider", provider.id,
                    "accounts", parked(context, provider).length() + 1);
        } catch (Exception error) {
            DiagnosticLog.error(context, "auth", "account_set_aside_failed", error,
                    "provider", provider.id);
        }
    }

    static void adopt(Context context, UsageProvider provider, AuthTokens tokens) {
        String key = SignInAccount.key(tokens);
        if (key.isEmpty()) return;
        synchronized (STORE_LOCK) {
            JSONArray parked = parked(context, provider);
            JSONObject record = find(parked, key);
            if (record != null) {
                ProviderPreferences.restoreAccount(context, provider, record.optJSONObject("state"));
            }
            List<String> order = order(context, provider);
            if (!order.contains(key)) order.add(key);
            save(context, provider, without(parked, key), order);
        }
    }

    public static boolean switchTo(Context context, UsageProvider provider, String key)
            throws Exception {
        Context app = context.getApplicationContext();
        synchronized (refreshLock(provider)) {
            JSONObject record;
            synchronized (STORE_LOCK) {
                record = find(parked(app, provider), key);
            }
            if (record == null) return false;
            AuthTokens next = AuthTokens.fromJson(new JSONObject(sealer.open(record.getString("tokens"))));
            AuthTokens current = SecureTokenStore.load(app, provider);
            if (current != null) park(app, provider, current);
            bringBack(app, provider, record, next);
        }
        DiagnosticLog.info(app, "user", "account_switched", "provider", provider.id);
        afterChange(app, provider);
        return true;
    }

    public static void remove(Context context, UsageProvider provider, String key) {
        Context app = context.getApplicationContext();
        AuthTokens current = SecureTokenStore.load(app, provider);
        if (current != null && key.equals(SignInAccount.key(current))) {
            signOutActive(app, provider);
            return;
        }
        synchronized (STORE_LOCK) {
            List<String> order = order(app, provider);
            order.remove(key);
            save(app, provider, without(parked(app, provider), key), order);
        }
        DiagnosticLog.info(app, "user", "account_removed", "provider", provider.id);
        afterChange(app, provider);
    }

    public static void signOutActive(Context context, UsageProvider provider) {
        Context app = context.getApplicationContext();
        AuthTokens current = SecureTokenStore.load(app, provider);
        String currentKey = current == null ? "" : SignInAccount.key(current);
        ProviderAccounts.signOut(app, provider);
        JSONObject next = null;
        synchronized (STORE_LOCK) {
            List<String> order = order(app, provider);
            order.remove(currentKey);
            JSONArray parked = parked(app, provider);
            save(app, provider, parked, order);
            for (String key : order) {
                next = find(parked, key);
                if (next != null) break;
            }
            if (next == null && parked.length() > 0) next = parked.optJSONObject(0);
        }
        if (next == null) return;
        try {
            synchronized (refreshLock(provider)) {
                AuthTokens tokens = AuthTokens.fromJson(
                        new JSONObject(sealer.open(next.getString("tokens"))));
                bringBack(app, provider, next, tokens);
            }
            ProviderPreferences.setEnabled(app, provider, true);
            RefreshScheduler.schedulePeriodic(app);
        } catch (Exception error) {
            DiagnosticLog.error(app, "auth", "account_switch_failed", error, "provider", provider.id);
        }
        afterChange(app, provider);
    }

    public static void forgetAll(Context context) {
        synchronized (STORE_LOCK) {
            prefs(context).edit().clear().commit();
            SecureTokenStore.CHANGES.incrementAndGet();
        }
    }

    private static void bringBack(Context app, UsageProvider provider, JSONObject record,
            AuthTokens tokens) throws Exception {
        String key = record.optString("key");
        SecureTokenStore.save(app, provider, tokens);
        ProviderPreferences.restoreAccount(app, provider, record.optJSONObject("state"));
        RefillHold.clear(app, provider);
        UsageRefillAlerts.clear(app, provider);
        ProviderAlerts.clear(app, provider);
        synchronized (STORE_LOCK) {
            save(app, provider, without(parked(app, provider), key), order(app, provider));
        }
    }

    private static void afterChange(Context app, UsageProvider provider) {
        WidgetRenderer.updateAll(app);
        PhoneWearSync.pushProviders(app);
        app.sendBroadcast(new Intent(AppConstants.ACTION_USAGE_UPDATED).setPackage(app.getPackageName()),
                AppConstants.INTERNAL_PERMISSION);
    }

    private static JSONArray parked(Context context, UsageProvider provider) {
        String raw = prefs(context).getString(provider.id + SUFFIX_PARKED, null);
        if (raw == null || raw.isEmpty()) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (JSONException broken) {
            return new JSONArray();
        }
    }

    private static List<String> order(Context context, UsageProvider provider) {
        List<String> out = new ArrayList<>();
        String raw = prefs(context).getString(provider.id + SUFFIX_ORDER, null);
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray keys = new JSONArray(raw);
            for (int i = 0; i < keys.length(); i++) {
                String key = keys.optString(i, "");
                if (!key.isEmpty() && !out.contains(key)) out.add(key);
            }
        } catch (JSONException broken) {
        }
        return out;
    }

    private static void save(Context context, UsageProvider provider, JSONArray parked,
            List<String> order) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (parked.length() == 0) {
            edit.remove(provider.id + SUFFIX_PARKED);
        } else {
            edit.putString(provider.id + SUFFIX_PARKED, parked.toString());
        }
        if (order.isEmpty()) {
            edit.remove(provider.id + SUFFIX_ORDER);
        } else {
            edit.putString(provider.id + SUFFIX_ORDER, new JSONArray(order).toString());
        }
        edit.commit();
        SecureTokenStore.CHANGES.incrementAndGet();
    }

    private static JSONObject find(JSONArray parked, String key) {
        for (int i = 0; i < parked.length(); i++) {
            JSONObject record = parked.optJSONObject(i);
            if (record != null && key.equals(record.optString("key"))) return record;
        }
        return null;
    }

    private static JSONArray without(JSONArray parked, String key) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < parked.length(); i++) {
            JSONObject record = parked.optJSONObject(i);
            if (record != null && !key.equals(record.optString("key"))) out.put(record);
        }
        return out;
    }
}
