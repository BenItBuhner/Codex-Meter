package dev.bennett.codexmeter;

import android.content.Context;
import android.os.SystemClock;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class ClaudeUsageApi {
    private static final UsageProvider PROVIDER = UsageProvider.CLAUDE_CODE;
    public static final long STALE_AFTER_MILLIS = 5L * 60L * 1000L;
    static final Object LOCK = new Object();

    private ClaudeUsageApi() {
    }

    public static void refreshInBackgroundIfDue(Context context, boolean userRequested) {
        try {
            if (!SecureTokenStore.isSignedIn(context, PROVIDER)
                    || !ProviderPreferences.isEnabled(context, PROVIDER)) return;
            long now = System.currentTimeMillis();
            UsageSnapshot cached = ProviderPreferences.loadSnapshot(context, PROVIDER);
            if (!ClaudeCodeApi.isRefreshDue(now,
                    cached == null ? 0L : cached.fetchedAtMillis,
                    ProviderPreferences.getRateLimitedAt(context, PROVIDER),
                    userRequested ? STALE_AFTER_MILLIS
                            : ClaudeCodeApi.BACKGROUND_INTERVAL_MILLIS)) {
                return;
            }
            refreshAndCache(context);
        } catch (Exception exception) {
            DiagnosticLog.warn(context, "scheduler", "claude_background_refresh_failed",
                    "error", exception.getClass().getSimpleName());
        }
    }

    public static boolean isStale(Context context) {
        UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(context, PROVIDER);
        return snapshot == null
                || System.currentTimeMillis() - snapshot.fetchedAtMillis > STALE_AFTER_MILLIS;
    }

    public static UsageSnapshot refreshAndCache(Context context) throws Exception {
        return refreshAndCache(context, true);
    }

    static UsageSnapshot refreshAndCache(Context context, boolean autoUse) throws Exception {
        if (DemoMode.isOn(context, PROVIDER)) return DemoMode.refresh(context, PROVIDER);
        UsageSnapshot fresh;
        try {
            fresh = refreshAndCacheLocked(context);
        } finally {
            ParkedAccountRefresh.request(context, PROVIDER);
        }
        if (autoUse) ClaudeResetApi.autoUseIfDue(context);
        try {
            ClaudeResetExpiryReceiver.schedule(context);
        } catch (RuntimeException exception) {
            DiagnosticLog.warn(context, "reset", "claude_reset_expiry_schedule_failed",
                    "error", exception.getClass().getSimpleName());
        }
        return fresh;
    }

    private static UsageSnapshot refreshAndCacheLocked(Context context) throws Exception {
        long started = SystemClock.elapsedRealtime();
        DiagnosticLog.info(context, "refresh", "claude_usage_refresh_started");
        try {
            synchronized (LOCK) {
                AuthTokens tokens = usableTokens(context);
                boolean plainOnly = false;
                Response usage = get(context, "claude_usage",
                        ClaudeCodeApi.USAGE_WITH_SAVED_RESETS_URL, tokens);
                if (usage.status == 401) {
                    DiagnosticLog.warn(context, "auth", "claude_token_rejected_refreshing");
                    tokens = refresh(context, tokens);
                    SecureTokenStore.save(context, PROVIDER, tokens);
                    usage = get(context, "claude_usage",
                            ClaudeCodeApi.USAGE_WITH_SAVED_RESETS_URL, tokens);
                }
                if (shouldRetryPlain(usage.status)) {
                    DiagnosticLog.warn(context, "refresh", "claude_usage_retry_plain",
                            "status", usage.status);
                    Response plain = get(context, "claude_usage_plain", ClaudeCodeApi.USAGE_URL,
                            tokens);
                    if (plain.status >= 200 && plain.status < 300) {
                        plainOnly = true;
                        usage = plain;
                    } else if (plain.status == 429) {
                        usage = plain;
                    }
                }
                if (usage.status == 429 || usage.status == 403) {
                    ProviderPreferences.setRateLimitedAt(context, PROVIDER,
                            System.currentTimeMillis());
                }
                if (usage.status < 200 || usage.status >= 300) {
                    throw new Exception(usageError(usage));
                }
                String plan = "";
                try {
                    Response profile = get(context, "claude_profile", ClaudeCodeApi.PROFILE_URL,
                            tokens);
                    if (profile.status >= 200 && profile.status < 300) {
                        plan = ClaudeUsageParser.planLabel(profile.body);
                        ProviderPreferences.setEmail(context, PROVIDER,
                                ClaudeUsageParser.email(profile.body));
                        ProviderPreferences.setOrganization(context, PROVIDER,
                                ClaudeUsageParser.organizationUuid(profile.body));
                    }
                } catch (Exception profileError) {
                    DiagnosticLog.warn(context, "refresh", "claude_profile_failed",
                            "error", profileError.getClass().getSimpleName());
                }
                if (plan.isEmpty()) {
                    UsageSnapshot previous = ProviderPreferences.loadSnapshot(context, PROVIDER);
                    if (previous != null) {
                        plan = ClaudeUsageParser.currentPlanName(previous.planType);
                    }
                }
                UsageSnapshot snapshot = ClaudeUsageParser.parse(usage.body, plan,
                        System.currentTimeMillis());
                if (snapshot.fiveHour == null && snapshot.weekly == null
                        && snapshot.additionalLimits.isEmpty()) {
                    throw new Exception("Anthropic returned no recognizable Claude usage data.");
                }
                ClaudeSavedResets savedResets = plainOnly
                        ? ProviderPreferences.loadSavedResets(context, PROVIDER)
                        : ClaudeSavedResets.fromUsageBody(usage.body, snapshot.fetchedAtMillis);
                if (!plainOnly) {
                    ProviderPreferences.saveSavedResets(context, PROVIDER, savedResets);
                }
                UsageSnapshot saved = ProviderPreferences.loadSnapshot(context, PROVIDER);
                if (RefillHold.shouldHold(context, PROVIDER, saved, snapshot)) {
                    return saved;
                }
                if (!ProviderPreferences.saveSnapshot(context, PROVIDER, snapshot)) {
                    throw new Exception("Usage was received, but it could not be saved on this device.");
                }
                UsageHistoryRecorder.record(context, PROVIDER, snapshot);
                DiagnosticLog.info(context, "refresh", "claude_usage_refresh_succeeded",
                        "duration_ms", SystemClock.elapsedRealtime() - started,
                        "five_hour", snapshot.fiveHour != null,
                        "weekly", snapshot.weekly != null,
                        "additional_limits", snapshot.additionalLimits.size(),
                        "saved_resets", savedResets == null ? -1
                                : savedResets.availableCount(System.currentTimeMillis()),
                        "saved_resets_eligible", savedResets != null && savedResets.eligible,
                        "saved_resets_reason", savedResets == null ? "absent"
                                : savedResets.ineligibleReason,
                        "saved_reset_grants", savedResets == null ? 0
                                : savedResets.grants.size());
                return snapshot;
            }
        } catch (Exception exception) {
            DiagnosticLog.error(context, "refresh", "claude_usage_refresh_failed", exception,
                    "duration_ms", SystemClock.elapsedRealtime() - started);
            ProviderPreferences.setLastError(context, PROVIDER, MainActivity.safeMessage(exception));
            throw exception;
        }
    }

    static ProviderAccountSlots.Fetched fetchFor(Context context, AuthTokens tokens,
            UsageSnapshot previous) throws Exception {
        AuthTokens current = tokens;
        if (current.shouldRefresh(System.currentTimeMillis())) {
            current = refreshDetached(context, current);
        }
        Response usage = get(context, "claude_usage", ClaudeCodeApi.USAGE_WITH_SAVED_RESETS_URL,
                current);
        if (usage.status == 401) {
            current = refreshDetached(context, current);
            usage = get(context, "claude_usage", ClaudeCodeApi.USAGE_WITH_SAVED_RESETS_URL,
                    current);
        }
        if (usage.status == 401) {
            throw new ProviderClient.Unauthorized(SIGN_IN_AGAIN_MESSAGE);
        }
        if (shouldRetryPlain(usage.status)) {
            Response plain = get(context, "claude_usage_plain", ClaudeCodeApi.USAGE_URL, current);
            if (plain.status >= 200 && plain.status < 300 || plain.status == 429) usage = plain;
        }
        if (usage.status < 200 || usage.status >= 300) {
            throw new Exception(usageError(usage));
        }
        String plan = "";
        String email = current.email;
        try {
            Response profile = get(context, "claude_profile", ClaudeCodeApi.PROFILE_URL, current);
            if (profile.status >= 200 && profile.status < 300) {
                plan = ClaudeUsageParser.planLabel(profile.body);
                String profileEmail = ClaudeUsageParser.email(profile.body);
                if (!profileEmail.isEmpty()) email = profileEmail;
            }
        } catch (Exception profileError) {
            DiagnosticLog.warn(context, "refresh", "claude_profile_failed",
                    "error", profileError.getClass().getSimpleName());
        }
        if (plan.isEmpty() && previous != null) {
            plan = ClaudeUsageParser.currentPlanName(previous.planType);
        }
        UsageSnapshot snapshot = ClaudeUsageParser.parse(usage.body, plan,
                System.currentTimeMillis());
        if (snapshot.fiveHour == null && snapshot.weekly == null
                && snapshot.additionalLimits.isEmpty()) {
            throw new Exception("Anthropic returned no recognizable Claude usage data.");
        }
        return new ProviderAccountSlots.Fetched(current, snapshot, email);
    }

    private static AuthTokens refreshDetached(Context context, AuthTokens current)
            throws Exception {
        Response response = postRefresh(context,
                ClaudeCodeApi.refreshBody(current.refreshToken, ClaudeCodeApi.SCOPE));
        if (response.status == 400 && !isGrantError(response.body)) {
            response = postRefresh(context, ClaudeCodeApi.refreshBody(current.refreshToken));
        }
        if ((response.status == 400 || response.status == 401) && isGrantError(response.body)) {
            throw new ProviderClient.Unauthorized(SIGN_IN_AGAIN_MESSAGE);
        }
        return current.mergeRefresh(parseTokens(response, current));
    }

    static boolean shouldRetryPlain(int status) {
        return status == 400 || status == 403 || status == 404 || status == 422
                || status >= 500;
    }

    private static String usageError(Response response) {
        switch (response.status) {
            case 401:
                return SIGN_IN_AGAIN_MESSAGE;
            case 403:
                return "Claude is refusing usage checks for now (HTTP 403). Your sign-in is kept; "
                        + "try again in a few minutes.";
            case 404:
                return "The Claude usage endpoint is unavailable or has changed.";
            case 429:
                return "Claude is rate-limiting usage checks. Try again in a few minutes.";
            default:
                return OAuthClient.readError(response.body,
                        "Claude usage refresh failed (HTTP " + response.status + ").");
        }
    }

    static AuthTokens usableTokens(Context context) throws Exception {
        DemoMode.requireRealAccount(context, PROVIDER);
        AuthTokens tokens = SecureTokenStore.load(context, PROVIDER);
        if (tokens == null) {
            throw new Exception("Sign in with Claude first.");
        }
        long now = System.currentTimeMillis();
        if (tokens.shouldRefresh(now) || wantsScopeUpgrade(context, now)) {
            DiagnosticLog.info(context, "auth", "claude_token_refresh_due");
            tokens = refresh(context, tokens);
            SecureTokenStore.save(context, PROVIDER, tokens);
        }
        return tokens;
    }

    public static AuthTokens exchangeCode(Context context, String code, String redirectUri,
            String verifier, String state) throws Exception {
        Map<String, String> body = ClaudeCodeApi.codeExchangeBody(code, redirectUri, verifier,
                state);
        Response response = postForm(context, "claude_code_exchange", body);
        if (shouldRetryAsJson(response)) {
            response = postJson(context, "claude_code_exchange", body);
        }
        AuthTokens tokens = parseTokens(response, null);
        ProviderPreferences.setEmail(context, PROVIDER, tokens.email);
        ProviderPreferences.setGrantedScope(context, PROVIDER, grantedScope(response));
        return tokens;
    }

    public static final String SIGN_IN_AGAIN_MESSAGE =
            "Your Claude sign-in has expired. Sign in again to keep loading usage; your history "
                    + "and settings stay.";

    static AuthTokens refresh(Context context, AuthTokens current) throws Exception {
        AuthTokens stored = SecureTokenStore.load(context, PROVIDER);
        if (stored != null && stored.isUsable()
                && !stored.refreshToken.equals(current.refreshToken)
                && !stored.shouldRefresh(System.currentTimeMillis())) {
            DiagnosticLog.info(context, "auth", "claude_refresh_already_rotated");
            return stored;
        }
        if (stored != null && stored.isUsable()
                && !stored.refreshToken.equals(current.refreshToken)) {
            current = stored;
        }
        ProviderPreferences.setScopeUpgradeTriedAt(context, PROVIDER, System.currentTimeMillis());
        Response response = postRefresh(context,
                ClaudeCodeApi.refreshBody(current.refreshToken, ClaudeCodeApi.SCOPE));
        if (response.status == 400 && !isGrantError(response.body)) {
            DiagnosticLog.warn(context, "auth", "claude_scope_upgrade_rejected");
            response = postRefresh(context, ClaudeCodeApi.refreshBody(current.refreshToken));
        }
        if ((response.status == 400 || response.status == 401) && isGrantError(response.body)) {
            DiagnosticLog.warn(context, "auth", "claude_refresh_token_rejected",
                    "status", response.status);
            throw new Exception(SIGN_IN_AGAIN_MESSAGE);
        }
        AuthTokens tokens = current.mergeRefresh(parseTokens(response, current));
        SecureTokenStore.save(context, PROVIDER, tokens);
        ProviderPreferences.setGrantedScope(context, PROVIDER, grantedScope(response));
        return tokens;
    }

    static boolean isGrantError(String body) {
        String code = "";
        String description = "";
        try {
            JSONObject object = new JSONObject(body == null ? "" : body);
            Object error = object.opt("error");
            if (error instanceof String) code = (String) error;
            if (error instanceof JSONObject) {
                code = ((JSONObject) error).optString("type", "");
                description = ((JSONObject) error).optString("message", "");
            }
            if (description.isEmpty()) description = object.optString("error_description", "");
        } catch (Exception ignored) {
            return false;
        }
        String text = (code + " " + description).toLowerCase(java.util.Locale.ROOT);
        return text.contains("invalid_grant") || text.contains("refresh token")
                || text.contains("revoked");
    }

    private static Response postRefresh(Context context, Map<String, String> body)
            throws Exception {
        Response response = postForm(context, "claude_token_refresh", body);
        if (shouldRetryAsJson(response)) {
            response = postJson(context, "claude_token_refresh", body);
        }
        return response;
    }

    private static boolean wantsScopeUpgrade(Context context, long now) {
        String granted = ProviderPreferences.getGrantedScope(context, PROVIDER);
        boolean missing = granted.isEmpty() || ClaudeSavedResets.needsClaudeCodeSignIn(granted);
        return missing && now - ProviderPreferences.getScopeUpgradeTriedAt(context, PROVIDER)
                > 24L * 60L * 60L * 1000L;
    }

    static String grantedScope(Response response) {
        try {
            return new JSONObject(response.body).optString("scope", "");
        } catch (Exception exception) {
            return "";
        }
    }

    private static boolean shouldRetryAsJson(Response response) {
        if (response.status != 400 && response.status != 415) return false;
        if (isGrantError(response.body)) return false;
        String error = OAuthClient.readError(response.body, "");
        return !error.contains("invalid_grant") && !error.contains("expired");
    }

    static AuthTokens parseTokens(Response response, AuthTokens previous) throws Exception {
        if (response.status < 200 || response.status >= 300) {
            throw new Exception(OAuthClient.readError(response.body,
                    "Claude sign-in failed (HTTP " + response.status + ")."));
        }
        JSONObject object = new JSONObject(response.body);
        String access = object.optString("access_token", "");
        String refresh = object.optString("refresh_token", "");
        if (refresh.isEmpty() && previous != null) refresh = previous.refreshToken;
        long expiresIn = Math.max(60L, object.optLong("expires_in", 3600L));
        JSONObject account = object.optJSONObject("account");
        JSONObject organization = object.optJSONObject("organization");
        String email = account == null ? "" : account.optString("email_address",
                account.optString("email", ""));
        String orgId = organization == null ? "" : organization.optString("uuid", "");
        AuthTokens tokens = new AuthTokens(access, refresh, "",
                System.currentTimeMillis() + expiresIn * 1000L, orgId, email);
        if (!tokens.isUsable()) {
            throw new Exception("Claude returned incomplete credentials.");
        }
        return tokens;
    }

    static Response get(Context context, String operation, String url, AuthTokens tokens)
            throws Exception {
        HttpsURLConnection connection =
                (HttpsURLConnection) URI.create(url).toURL().openConnection();
        long started = SystemClock.elapsedRealtime();
        DiagnosticLog.info(context, "network", "request_started", "operation", operation,
                "method", "GET", "url", DiagnosticSanitizer.safeUrl(url));
        try {
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(25000);
            connection.setUseCaches(false);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + tokens.accessToken);
            connection.setRequestProperty("anthropic-beta", ClaudeCodeApi.OAUTH_BETA);
            connection.setRequestProperty("User-Agent", ClaudeCodeApi.CLI_USER_AGENT);
            connection.setRequestProperty("x-app", ClaudeCodeApi.CLI_APP);
            int status = connection.getResponseCode();
            String body = OAuthClient.readBody(connection, status);
            DiagnosticLog.info(context, "network", "request_finished", "operation", operation,
                    "status", status, "duration_ms", SystemClock.elapsedRealtime() - started);
            return new Response(status, body);
        } catch (Exception exception) {
            DiagnosticLog.error(context, "network", "request_failed", exception,
                    "operation", operation,
                    "duration_ms", SystemClock.elapsedRealtime() - started);
            throw exception;
        } finally {
            connection.disconnect();
        }
    }

    private static Response postForm(Context context, String operation, Map<String, String> body)
            throws Exception {
        return post(context, operation, "application/x-www-form-urlencoded",
                ClaudeCodeApi.encode(body).getBytes(StandardCharsets.UTF_8));
    }

    private static Response postJson(Context context, String operation, Map<String, String> body)
            throws Exception {
        return post(context, operation, "application/json",
                new JSONObject(body).toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Response post(Context context, String operation, String contentType,
            byte[] payload) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection)
                URI.create(ClaudeCodeApi.TOKEN_URL).toURL().openConnection();
        long started = SystemClock.elapsedRealtime();
        DiagnosticLog.info(context, "network", "request_started", "operation", operation,
                "method", "POST", "url", DiagnosticSanitizer.safeUrl(ClaudeCodeApi.TOKEN_URL),
                "content_type", contentType);
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(60000);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Content-Type", contentType);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", AppConstants.userAgent());
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }
            int status = connection.getResponseCode();
            String body = OAuthClient.readBody(connection, status);
            DiagnosticLog.info(context, "network", "request_finished", "operation", operation,
                    "status", status, "duration_ms", SystemClock.elapsedRealtime() - started);
            return new Response(status, body);
        } catch (Exception exception) {
            DiagnosticLog.error(context, "network", "request_failed", exception,
                    "operation", operation,
                    "duration_ms", SystemClock.elapsedRealtime() - started);
            throw exception;
        } finally {
            connection.disconnect();
        }
    }

    static final class Response {
        final int status;
        final String body;

        Response(int status, String body) {
            this.status = status;
            this.body = body == null ? "" : body;
        }
    }
}
