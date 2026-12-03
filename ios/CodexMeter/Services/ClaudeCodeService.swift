import CodexMeterCore
import Foundation

nonisolated public enum ClaudeServiceError: Error, Sendable, Equatable {
    case signedOut
    case message(String)
}

extension ClaudeServiceError: LocalizedError {
    public var errorDescription: String? {
        switch self {
        case .signedOut:
            "Sign in with Claude first."
        case let .message(message):
            message
        }
    }
}

/// Claude Code subscription sign-in and usage refresh, using the routes the Claude Code CLI
/// calls for `/login` and `/usage`.
///
/// Credentials use their own Keychain item and the usage snapshot its own cache file, so the
/// Codex session is never touched. The usage route rate-limits aggressively, so Claude usage
/// is only fetched when the user opens or refreshes the Claude Code tab, never in background
/// refresh.
public actor ClaudeCodeService {
    public nonisolated static let keychainAccount = "claude-code-tokens"
    /// Opening the tab only re-fetches when the cached data is older than this.
    public nonisolated static let staleAfter: TimeInterval = 5 * 60

    private let tokenStore: any TokenStoring
    private let session: URLSession
    private let cache: AppCacheStore
    private let now: @Sendable () -> Date
    private var activeRefresh: Task<UsageSnapshot, Error>?

    public init(
        tokenStore: any TokenStoring = AccountSlotTokenStore(provider: .claudeCode),
        session: URLSession? = nil,
        cache: AppCacheStore = .claude,
        now: @escaping @Sendable () -> Date = Date.init
    ) {
        self.tokenStore = tokenStore
        self.session = session ?? Self.makeSession()
        self.cache = cache
        self.now = now
    }

    public func currentTokens() async throws -> AuthTokens? {
        try await tokenStore.load()
    }

    public func cachedSnapshot() async -> AppCacheSnapshot? {
        try? await cache.load()
    }

    /// Exchanges the code the user pasted from Claude's callback page for tokens.
    public func signIn(pasted text: String, request: ClaudeAuthorizationRequest) async throws -> AuthTokens {
        let code = try request.pastedCode(text)
        let body = ClaudeCodeAPI.codeExchangeBody(
            code: code,
            redirectURI: request.redirectURI,
            verifier: request.verifier,
            state: request.state
        )
        let payload = try await postToken(body)
        let response = try decodeTokens(
            payload,
            fallback: "Claude sign-in failed (HTTP \(payload.statusCode))."
        )
        let tokens = AuthTokens(
            accessToken: response.accessToken,
            refreshToken: response.refreshToken,
            idToken: "",
            expiresAt: now().addingTimeInterval(response.expiresIn),
            accountID: response.organizationID,
            email: response.email
        )
        guard tokens.isUsable else {
            throw ClaudeAuthorizationError.incompleteCredentials
        }
        // Saving through the account slots sets a different account aside (files and all) first,
        // so the cache now holds this account's numbers or none.
        try await tokenStore.save(tokens)
        return tokens
    }

    public func refreshUsage() async throws -> UsageSnapshot {
        if let activeRefresh {
            return try await activeRefresh.value
        }
        let task = Task<UsageSnapshot, Error> {
            try await self.performRefresh()
        }
        activeRefresh = task
        defer { activeRefresh = nil }
        return try await task.value
    }

    public func signOut() async {
        activeRefresh?.cancel()
        activeRefresh = nil
        try? await tokenStore.delete()
        try? await cache.clear()
    }

    private func performRefresh() async throws -> UsageSnapshot {
        do {
            var tokens = try await usableTokens()
            // Claude Code's own `/usage` route also reports saved resets. If Anthropic ever
            // refuses that variant, fall back to the plain route and keep the last saved resets.
            var usage = try await get(ClaudeSavedResets.usageURL, tokens: tokens, asClaudeCode: true)
            if usage.statusCode == 401 {
                tokens = try await refreshTokens(tokens)
                usage = try await get(ClaudeSavedResets.usageURL, tokens: tokens, asClaudeCode: true)
            }
            var plainOnly = false
            if [400, 404, 422].contains(usage.statusCode) {
                plainOnly = true
                usage = try await get(ClaudeCodeAPI.usageURL, tokens: tokens)
            }
            guard (200..<300).contains(usage.statusCode) else {
                throw ClaudeServiceError.message(Self.usageErrorMessage(usage))
            }

            // The profile only decorates the plan badge and email; never fail usage over it.
            var plan = ""
            if let profile = try? await get(ClaudeCodeAPI.profileURL, tokens: tokens),
               (200..<300).contains(profile.statusCode) {
                plan = ClaudeUsageParser.planLabel(profile: profile.data)
                let email = ClaudeUsageParser.email(profile: profile.data)
                if !email.isEmpty, email != tokens.email {
                    tokens = AuthTokens(
                        accessToken: tokens.accessToken,
                        refreshToken: tokens.refreshToken,
                        idToken: tokens.idToken,
                        expiresAt: tokens.expiresAt,
                        accountID: tokens.accountID,
                        email: email
                    )
                    try? await tokenStore.save(tokens)
                }
            }
            if plan.isEmpty, let previous = try? await cache.load()?.usage {
                plan = ClaudeUsageParser.currentPlanName(previous.planType)
            }

            let snapshot = try ClaudeUsageParser.parse(usage.data, planLabel: plan, fetchedAt: now())
            guard snapshot.fiveHour != nil || snapshot.weekly != nil
                    || !snapshot.additionalLimits.isEmpty else {
                throw ClaudeServiceError.message(
                    "Anthropic returned no recognizable Claude Code usage data."
                )
            }
            try await cache.updateUsage(snapshot, at: now())
            if !plainOnly {
                try? await cache.updateClaudeSavedResets(
                    ClaudeSavedResets.fromUsageBody(usage.data, fetchedAt: now()),
                    at: now()
                )
            }
            return snapshot
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            await cache.recordUsageError(error.localizedDescription, at: now())
            throw error
        }
    }

    private func usableTokens() async throws -> AuthTokens {
        guard let tokens = try await tokenStore.load(), tokens.isUsable else {
            throw ClaudeServiceError.signedOut
        }
        if tokens.shouldRefresh(at: now()) {
            return try await refreshTokens(tokens)
        }
        return tokens
    }

    /// Claude refresh tokens are single-use. If the saved tokens were rotated since `previous`
    /// was read (for example by the widget or another window), use them instead of sending the
    /// retired refresh token, which Anthropic would reject.
    private func refreshTokens(_ previous: AuthTokens) async throws -> AuthTokens {
        var previous = previous
        if let stored = try? await tokenStore.load(), stored.isUsable,
           stored.refreshToken != previous.refreshToken {
            if !stored.shouldRefresh(at: now()) { return stored }
            previous = stored
        }
        let payload = try await postToken(
            ClaudeCodeAPI.refreshBody(refreshToken: previous.refreshToken)
        )
        if payload.statusCode == 400 || payload.statusCode == 401 {
            throw ClaudeServiceError.message(
                "Claude rejected the saved sign-in. Sign in with Claude again."
            )
        }
        let response = try decodeTokens(
            payload,
            fallback: "Claude session refresh failed (HTTP \(payload.statusCode))."
        )
        let refreshed = AuthTokens(
            accessToken: response.accessToken,
            refreshToken: response.refreshToken.isEmpty ? previous.refreshToken : response.refreshToken,
            idToken: "",
            expiresAt: now().addingTimeInterval(response.expiresIn),
            accountID: response.organizationID.isEmpty ? previous.accountID : response.organizationID,
            email: response.email.isEmpty ? previous.email : response.email
        )
        guard refreshed.isUsable else {
            throw ClaudeAuthorizationError.incompleteCredentials
        }
        try await tokenStore.save(refreshed)
        return refreshed
    }

    /// Form body first; a 400/415 that is not a definitive grant error gets one JSON retry.
    private func postToken(_ body: [String: String]) async throws -> HTTPPayload {
        var form = URLRequest(url: ClaudeCodeAPI.tokenURL)
        form.httpMethod = "POST"
        form.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        form.setValue("application/json", forHTTPHeaderField: "Accept")
        form.httpBody = Data(
            ClaudeCodeAPI.encode(body.sorted { $0.key < $1.key }.map { ($0.key, $0.value) }).utf8
        )
        let payload = try await HTTPClientSupport.send(form, using: session)
        guard ClaudeCodeAPI.shouldRetryAsJSON(statusCode: payload.statusCode, body: payload.data) else {
            return payload
        }
        let json = try HTTPClientSupport.jsonRequest(url: ClaudeCodeAPI.tokenURL, body: body)
        return try await HTTPClientSupport.send(json, using: session)
    }

    private func decodeTokens(_ payload: HTTPPayload, fallback: String) throws -> ClaudeTokenResponse {
        guard (200..<300).contains(payload.statusCode) else {
            throw ClaudeServiceError.message(Self.oauthErrorMessage(payload.data, fallback: fallback))
        }
        return try ClaudeTokenResponse.parse(payload.data)
    }

    private func get(_ url: URL, tokens: AuthTokens, asClaudeCode: Bool = false) async throws -> HTTPPayload {
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        authorize(&request, tokens: tokens, asClaudeCode: asClaudeCode)
        return try await HTTPClientSupport.send(request, using: session)
    }

    /// Anthropic only reports and redeems saved resets for a Claude Code client, so those
    /// requests carry Claude Code's user agent and `x-app` header.
    private func authorize(_ request: inout URLRequest, tokens: AuthTokens, asClaudeCode: Bool) {
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.setValue("Bearer \(tokens.accessToken)", forHTTPHeaderField: "Authorization")
        request.setValue(ClaudeCodeAPI.oauthBeta, forHTTPHeaderField: "anthropic-beta")
        if asClaudeCode {
            request.setValue(ClaudeSavedResets.cliUserAgent, forHTTPHeaderField: "User-Agent")
            request.setValue(ClaudeSavedResets.cliApp, forHTTPHeaderField: "x-app")
        }
    }

    // MARK: Saved resets

    public func cachedSavedResets() async -> ClaudeSavedResets? {
        try? await cache.load()?.claudeSavedResets
    }

    /// Spends one saved reset from `grantID`. Anthropic answers `not_limited` and spends nothing
    /// when no limit is in the way, so this is safe to call early. The usage is re-read after a
    /// reset so the dashboard shows the refilled limits.
    public func claimSavedReset(grantID: String) async throws -> ClaudeResetClaimResult {
        var tokens = try await usableTokens()
        let organization = try await organizationID(tokens)
        guard let url = ClaudeSavedResets.resetURL(organization: organization),
              let body = ClaudeSavedResets.claimBody(grantID: grantID, requestID: UUID().uuidString.lowercased()) else {
            return ClaudeResetClaimResult(result: .error, reason: "bad_request")
        }
        var payload = try await post(url, body: body, tokens: tokens)
        if payload.statusCode == 401 {
            tokens = try await refreshTokens(tokens)
            payload = try await post(url, body: body, tokens: tokens)
        }
        let result: ClaudeResetClaimResult
        switch payload.statusCode {
        case 200..<300:
            result = ClaudeResetClaimResult.parse(payload.data)
        case 401:
            result = ClaudeResetClaimResult(result: .authError)
        case 429:
            result = ClaudeResetClaimResult(result: .rateLimited)
        default:
            // A 4xx body may still carry the server's word (`ineligible`, `cooldown`, ...).
            let parsed = ClaudeResetClaimResult.parse(payload.data)
            result = parsed.result == .error || payload.statusCode >= 500
                ? ClaudeResetClaimResult(result: .error, reason: "http_\(payload.statusCode)")
                : parsed
        }
        if result.applied {
            _ = try? await refreshUsage()
        } else if let saved = await cachedSavedResets(), result.result == .alreadyUsed {
            try? await cache.updateClaudeSavedResets(saved.afterUse(grantID), at: now())
        }
        return result
    }

    private func post(_ url: URL, body: Data, tokens: AuthTokens) async throws -> HTTPPayload {
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = body
        authorize(&request, tokens: tokens, asClaudeCode: true)
        return try await HTTPClientSupport.send(request, using: session)
    }

    /// The organization a reset is claimed for: saved at sign-in, else read from the profile.
    private func organizationID(_ tokens: AuthTokens) async throws -> String {
        if !tokens.accountID.isEmpty { return tokens.accountID }
        let profile = try await get(ClaudeCodeAPI.profileURL, tokens: tokens)
        let organization = (try? JSONSerialization.jsonObject(with: profile.data) as? [String: Any])
            .flatMap { $0["organization"] as? [String: Any] }
        guard let uuid = organization?["uuid"] as? String, !uuid.isEmpty else {
            throw ClaudeServiceError.message("Claude did not say which organization to reset. Sign in with Claude again.")
        }
        try? await tokenStore.save(AuthTokens(
            accessToken: tokens.accessToken, refreshToken: tokens.refreshToken, idToken: tokens.idToken,
            expiresAt: tokens.expiresAt, accountID: uuid, email: tokens.email
        ))
        return uuid
    }

    nonisolated static func usageErrorMessage(_ payload: HTTPPayload) -> String {
        switch payload.statusCode {
        case 401:
            "Claude rejected the saved sign-in. Sign in with Claude again."
        case 403:
            "Claude is refusing usage checks for now (HTTP 403). Your sign-in is kept; try again in a few minutes."
        case 404:
            "The Claude usage endpoint is unavailable or has changed."
        case 429:
            "Claude is rate-limiting usage checks. Try again in a few minutes."
        default:
            HTTPClientSupport.serverMessage(
                from: payload.data,
                fallback: "Claude usage refresh failed (HTTP \(payload.statusCode))."
            )
        }
    }

    /// OAuth errors use `error_description`; API errors use `error.message`.
    nonisolated static func oauthErrorMessage(_ data: Data, fallback: String) -> String {
        if let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
           let description = object["error_description"] as? String,
           !description.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return String(description.prefix(240))
        }
        return HTTPClientSupport.serverMessage(from: data, fallback: fallback)
    }

    /// The token route has been slow during incidents, so sign-in gets a longer budget than
    /// the shared 25-second resource timeout.
    nonisolated static func makeSession() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 30
        configuration.timeoutIntervalForResource = 60
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.urlCache = nil
        configuration.httpShouldSetCookies = false
        configuration.httpAdditionalHeaders = [
            "Accept": "application/json",
            "User-Agent": "codex-meter-ios/2.8.0"
        ]
        return URLSession(configuration: configuration)
    }
}
