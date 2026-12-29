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
    private static final String SUFFIX_ACTIVE_KEY = "_active_key";
    private static final String SUFFIX_ACTIVE_LABEL = "_active_label";
    static final long MIN_PARKED_GAP_MILLIS = 60_000L;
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

    static final class Fetched {
        final AuthTokens tokens;
        final UsageSnapshot snapshot;
        final String email;

        Fetched(AuthTokens tokens, UsageSnapshot snapshot, String email) {
            this.tokens = tokens;
            this.snapshot = snapshot;
            this.email = email == null ? "" : email;
        }
    }

    interface Fetcher {
        Fetched fetch(Context context, UsageProvider provider, AuthTokens tokens,
                UsageSnapshot previous) throws Exception;
    }

    static Fetcher fetcher = ParkedAccountFetch::fetch;
    static java.util.function.LongSupplier clock = System::currentTimeMillis;

    private static final class ParsedParked {
        final int changes;
        final List<Account> accounts;

        ParsedParked(int changes, List<Account> accounts) {
            this.changes = changes;
            this.accounts = accounts;
        }
    }

    private static final java.util.Map<UsageProvider, ParsedParked> PARKED_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private ProviderAccountSlots() {
    }

    public static final class Account {
        public final String key;
        public final String label;
        public final String plan;
        public final boolean active;
        public final boolean parked;
        public final UsageProvider provider;
        public final String kind;
        public final UsageSnapshot snapshot;
        public final boolean needsSignIn;

        Account(String key, String label, String plan, boolean active) {
            this(key, label, plan, active, !active, null, "");
        }

        Account(String key, String label, String plan, boolean active, boolean parked,
                UsageProvider provider, String kind) {
            this(key, label, plan, active, parked, provider, kind, null, false);
        }

        Account(String key, String label, String plan, boolean active, boolean parked,
                UsageProvider provider, String kind, UsageSnapshot snapshot,
                boolean needsSignIn) {
            this.key = key;
            this.label = label;
            this.plan = plan;
            this.active = active;
            this.parked = parked;
            this.provider = provider;
            this.kind = kind == null ? "" : kind;
            this.snapshot = snapshot;
            this.needsSignIn = needsSignIn;
        }

        Account shownAs(UsageProvider provider, String kind, boolean active) {
            return new Account(key, label, plan, active, parked, provider, kind, snapshot,
                    needsSignIn);
        }

        Account with(UsageSnapshot snapshot) {
            return new Account(key, label, plan, active, parked, provider, kind, snapshot,
                    needsSignIn);
        }

        public String detail() {
            if (kind.isEmpty()) return plan;
            return plan.isEmpty() ? kind : kind + " · " + plan;
        }

        public String shortSummary() {
            String tag = kind.isEmpty() ? plan : kind;
            return tag.isEmpty() ? label : label + " · " + tag;
        }

        public String summary() {
            String detail = detail();
            return detail.isEmpty() ? label : label + " · " + detail;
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
        if (tokens != null) noteActive(context, provider, tokens);
        return ordered(context, provider, active);
    }

    public static List<Account> roster(Context context, UsageProvider provider) {
        Account active = null;
        if (SecureTokenStore.isSignedIn(context, provider)) {
            SharedPreferences prefs = prefs(context);
            String label = ProviderPreferences.getEmail(context, provider);
            if (label.isEmpty()) {
                label = prefs.getString(provider.id + SUFFIX_ACTIVE_LABEL, "Signed in");
            }
            active = new Account(prefs.getString(provider.id + SUFFIX_ACTIVE_KEY, ""), label,
                    ProviderAccounts.plan(context, provider), true, false, null, "",
                    ProviderPreferences.loadSnapshot(context, provider), false);
        }
        return ordered(context, provider, active);
    }

    static void noteActive(Context context, UsageProvider provider, AuthTokens tokens) {
        String key = SignInAccount.key(tokens);
        if (key.isEmpty() || DemoMode.isDemoTokens(tokens)) return;
        String label = labelFor(tokens, "");
        SharedPreferences prefs = prefs(context);
        if (key.equals(prefs.getString(provider.id + SUFFIX_ACTIVE_KEY, ""))
                && label.equals(prefs.getString(provider.id + SUFFIX_ACTIVE_LABEL, ""))) {
            return;
        }
        prefs.edit().putString(provider.id + SUFFIX_ACTIVE_KEY, key)
                .putString(provider.id + SUFFIX_ACTIVE_LABEL, label).commit();
        SecureTokenStore.CHANGES.incrementAndGet();
    }

    private static List<Account> parkedAccounts(Context context, UsageProvider provider) {
        int changes = SecureTokenStore.CHANGES.get();
        ParsedParked cached = PARKED_CACHE.get(provider);
        if (cached != null && cached.changes == changes) return cached.accounts;
        List<Account> accounts = new ArrayList<>();
        JSONArray parked = parked(context, provider);
        for (int i = 0; i < parked.length(); i++) {
            JSONObject record = parked.optJSONObject(i);
            if (record != null) accounts.add(fromRecord(provider, record));
        }
        PARKED_CACHE.put(provider, new ParsedParked(changes, accounts));
        return accounts;
    }

    private static Account findAccount(List<Account> accounts, String key) {
        for (Account account : accounts) {
            if (account.key.equals(key)) return account;
        }
        return null;
    }

    private static List<Account> ordered(Context context, UsageProvider provider,
            Account active) {
        List<Account> out = new ArrayList<>();
        List<Account> parked = parkedAccounts(context, provider);
        List<String> order = order(context, provider);
        boolean activeListed = false;
        for (String key : order) {
            if (active != null && !activeListed && key.equals(active.key)) {
                out.add(active);
                activeListed = true;
                continue;
            }
            Account record = findAccount(parked, key);
            if (record != null) out.add(record);
        }
        if (active != null && !activeListed) out.add(0, active);
        for (Account record : parked) {
            if (!order.contains(record.key)) out.add(record);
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
        if (provider == UsageProvider.CODEX) return labelFor(tokens, "");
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

    private static Account fromRecord(UsageProvider provider, JSONObject record) {
        return new Account(record.optString("key"), record.optString("label", "Signed in"),
                record.optString("plan", ""), false, true, null, "",
                ProviderPreferences.accountSnapshot(record.optJSONObject("state"), provider),
                record.optBoolean("needs_sign_in", false));
    }

    static int refreshParked(Context context, UsageProvider provider) {
        Context app = context.getApplicationContext();
        if (!hasOthers(app, provider) || DemoMode.isOn(app, provider)) return 0;
        AuthTokens current = SecureTokenStore.load(app, provider);
        if (current != null) noteActive(app, provider, current);
        List<String> keys = new ArrayList<>();
        JSONArray listed = parked(app, provider);
        for (int i = 0; i < listed.length(); i++) {
            JSONObject record = listed.optJSONObject(i);
            if (record != null) keys.add(record.optString("key"));
        }
        int updated = 0;
        for (String key : keys) {
            if (refreshOne(app, provider, key)) updated++;
        }
        if (updated > 0) ConnectClient.usageChanged(app);
        return updated;
    }

    static boolean parkedFetchDue(long now, long attemptAt, int failures, double random01) {
        if (failures <= 0) return attemptAt <= 0L || now - attemptAt >= MIN_PARKED_GAP_MILLIS;
        return StatusPollPolicy.shouldFetch(now, attemptAt, failures, 0L, true, random01);
    }

    private static boolean refreshOne(Context app, UsageProvider provider, String key) {
        synchronized (refreshLock(provider)) {
            JSONObject record;
            synchronized (STORE_LOCK) {
                record = find(parked(app, provider), key);
            }
            long now = clock.getAsLong();
            if (record == null || !parkedFetchDue(now, record.optLong("attempt_at", 0L),
                    record.optInt("failures", 0), Math.random())) {
                return false;
            }
            boolean fresh = false;
            try {
                JSONObject state = record.optJSONObject("state");
                if (state == null) {
                    state = new JSONObject();
                    record.put("state", state);
                }
                record.put("attempt_at", now);
                try {
                    AuthTokens tokens = AuthTokens.fromJson(
                            new JSONObject(sealer.open(record.getString("tokens"))));
                    Fetched fetched = fetcher.fetch(app, provider, tokens,
                            ProviderPreferences.accountSnapshot(state, provider));
                    if (fetched.tokens != null && !fetched.tokens.toJson().toString()
                            .equals(tokens.toJson().toString())) {
                        record.put("tokens", sealer.seal(fetched.tokens.toJson().toString()));
                    }
                    ProviderPreferences.putAccountSnapshot(state, provider, fetched.snapshot);
                    ProviderPreferences.putAccountEmail(state, provider, fetched.email);
                    if (!fetched.email.isEmpty()) record.put("label", fetched.email);
                    String plan = fetched.snapshot.planType;
                    if (!plan.isEmpty()) {
                        record.put("plan", provider == UsageProvider.CODEX
                                ? UsageFormat.planLabel(plan) : plan);
                    }
                    record.put("failures", 0);
                    record.remove("needs_sign_in");
                    fresh = true;
                } catch (ProviderClient.Unauthorized rejected) {
                    record.put("needs_sign_in", true);
                    record.put("failures", record.optInt("failures", 0) + 1);
                    DiagnosticLog.warn(app, "refresh", "parked_account_needs_sign_in",
                            "provider", provider.id);
                } catch (Exception failed) {
                    record.put("failures", record.optInt("failures", 0) + 1);
                    DiagnosticLog.warn(app, "refresh", "parked_account_refresh_failed",
                            "provider", provider.id,
                            "error", failed.getClass().getSimpleName());
                }
                synchronized (STORE_LOCK) {
                    JSONArray parked = parked(app, provider);
                    if (find(parked, key) == null) return false;
                    JSONArray next = new JSONArray();
                    for (int i = 0; i < parked.length(); i++) {
                        JSONObject existing = parked.optJSONObject(i);
                        if (existing == null) continue;
                        next.put(key.equals(existing.optString("key")) ? record : existing);
                    }
                    save(app, provider, next, order(app, provider));
                }
            } catch (JSONException impossible) {
                return false;
            }
            return fresh;
        }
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
        noteActive(context, provider, tokens);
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
            PARKED_CACHE.clear();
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
        noteActive(app, provider, tokens);
    }

    static void afterChange(Context app, UsageProvider provider) {
        ConnectClient.usageChanged(app);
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
