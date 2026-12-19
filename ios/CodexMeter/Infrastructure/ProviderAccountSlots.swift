import CodexMeterCore
import CryptoKit
import Foundation

nonisolated struct ProviderAccountInfo: Identifiable, Equatable, Sendable {
    let key: String
    let label: String
    let plan: String
    var active: Bool
    var provider: UsageProvider = .codex
    var kind = ""
    var parked = false
    var needsSignIn = false
    var usage: UsageSnapshot?

    var id: String { WidgetAccounts.memberID(backend: provider.rawValue, accountKey: key) }

    var detail: String { [kind, plan].filter { !$0.isEmpty }.joined(separator: " · ") }

    var summary: String { detail.isEmpty ? label : "\(label) · \(detail)" }

    var pooledMember: PooledUsage.Member {
        PooledUsage.Member(id: id, label: label, kind: kind, snapshot: usage, needsSignIn: needsSignIn)
    }

    func shown(as backend: UsageProvider, kind: String, active: Bool) -> ProviderAccountInfo {
        var copy = self
        copy.provider = backend
        copy.kind = kind
        copy.active = active
        return copy
    }
}

nonisolated struct ParkedAccountState: Codable, Equatable, Sendable {
    var attemptAt: Date?
    var failures = 0
    var needsSignIn = false
}

extension Notification.Name {
    nonisolated static let providerAccountsChanged = Notification.Name("codex-meter.provider-accounts-changed")
}

nonisolated final class StoreGeneration: @unchecked Sendable {
    static let shared = StoreGeneration()
    private let lock = NSLock()
    private var value = 0

    var current: Int {
        lock.lock(); defer { lock.unlock() }
        return value
    }

    func bump() {
        lock.lock(); value += 1; lock.unlock()
    }
}

public actor ProviderAccountSlots {
    public static let shared = ProviderAccountSlots()

    typealias ParkedFetch = @Sendable (UsageProvider, any TokenStoring, URL) async throws -> Void

    nonisolated static let minimumParkedGap: TimeInterval = 60

    private let defaults: UserDefaults
    private let directory: URL
    private let makeStore: @Sendable (String) -> any TokenStoring
    private let fetchParked: ParkedFetch
    private var busy = false
    private var waiters: [CheckedContinuation<Void, Never>] = []

    init(
        defaultsSuite: String? = nil,
        directory: URL = AppCacheStore.defaultDirectoryURL(),
        fetchParked: @escaping ParkedFetch = ParkedAccountFetch.live,
        makeStore: @escaping @Sendable (String) -> any TokenStoring = { KeychainTokenStore(account: $0) }
    ) {
        self.defaults = defaultsSuite.flatMap { UserDefaults(suiteName: $0) } ?? .standard
        self.directory = directory
        self.fetchParked = fetchParked
        self.makeStore = makeStore
    }

    // MARK: One change at a time

    private func lock() async {
        guard busy else {
            busy = true
            return
        }
        await withCheckedContinuation { waiters.append($0) }
    }

    private func unlock() {
        if waiters.isEmpty {
            busy = false
        } else {
            waiters.removeFirst().resume()
        }
    }

    // MARK: Where each provider keeps its account

    nonisolated static func keychainAccount(for provider: UsageProvider) -> String {
        switch provider {
        case .codex: "chatgpt-tokens"
        case .claudeCode: ClaudeCodeService.keychainAccount
        case .grokBuild: GrokBuildService.keychainAccount
        default: ProviderUsageService.keychainAccount(for: provider)
        }
    }

    nonisolated static func fileNames(for provider: UsageProvider) -> [String] {
        switch provider {
        case .codex: [AppCacheStore.defaultFileName, UsageHistoryStore.defaultFileName]
        case .claudeCode: [AppCacheStore.claudeFileName]
        case .grokBuild: [AppCacheStore.grokBuildFileName]
        default: [ProviderUsageService.cacheFileName(for: provider)]
        }
    }

    nonisolated static func key(of tokens: AuthTokens) -> String {
        if !tokens.accountID.isEmpty, tokens.accountID != providerAPIKeyAccount { return "id:\(tokens.accountID)" }
        let email = tokens.email.trimmingCharacters(in: .whitespaces).lowercased()
        if !email.isEmpty { return "email:\(email)" }
        return "key:" + fingerprint(tokens.accessToken)
    }

    nonisolated static func label(of tokens: AuthTokens, provider: UsageProvider) -> String {
        if !tokens.email.isEmpty { return tokens.email }
        if tokens.accountID == providerAPIKeyAccount, tokens.accessToken.count >= 4 {
            return "API key ending \(tokens.accessToken.suffix(4))"
        }
        return "\(provider.accountName) account"
    }

    nonisolated static func fingerprint(_ text: String) -> String {
        SHA256.hash(data: Data(text.utf8)).map { String(format: "%02x", $0) }.joined().prefix(16).description
    }

    nonisolated static func slotSuffix(_ key: String) -> String {
        ".acct-" + fingerprint(key).prefix(12)
    }

    private func store(_ provider: UsageProvider, key: String? = nil) -> any TokenStoring {
        makeStore(Self.keychainAccount(for: provider) + (key.map(Self.slotSuffix) ?? ""))
    }

    private func fileURL(_ name: String, key: String? = nil) -> URL {
        directory.appendingPathComponent(name + (key.map(Self.slotSuffix) ?? ""))
    }

    // MARK: Order (keys in the order the accounts were added)

    private func orderKey(_ provider: UsageProvider) -> String { "codex-meter.accounts.v1.\(provider.rawValue)" }

    private func order(_ provider: UsageProvider) -> [String] {
        defaults.stringArray(forKey: orderKey(provider)) ?? []
    }

    private func setOrder(_ keys: [String], _ provider: UsageProvider) {
        if keys.isEmpty { defaults.removeObject(forKey: orderKey(provider)) } else { defaults.set(keys, forKey: orderKey(provider)) }
    }

    // MARK: Reading

    func accounts(_ provider: UsageProvider) async -> [ProviderAccountInfo] {
        let active = try? await store(provider).load()
        let activeKey = active.flatMap { $0.isUsable ? Self.key(of: $0) : nil }
        let states = parkedStates(provider)
        var result: [ProviderAccountInfo] = []
        var listedActive = false
        for key in order(provider) {
            if key == activeKey, let active {
                result.append(await info(provider, key: key, tokens: active, parked: false, state: nil))
                listedActive = true
            } else if let parked = try? await store(provider, key: key).load(), parked.isUsable {
                result.append(await info(provider, key: key, tokens: parked, parked: true, state: states[key]))
            }
        }
        if let activeKey, let active, !listedActive {
            result.insert(await info(provider, key: activeKey, tokens: active, parked: false, state: nil), at: 0)
        }
        return result
    }

    func count(_ provider: UsageProvider) async -> Int {
        await accounts(provider).count
    }

    private func info(_ provider: UsageProvider, key: String, tokens: AuthTokens, parked: Bool,
                      state: ParkedAccountState?) async -> ProviderAccountInfo {
        let usage = await cachedUsage(provider, key: parked ? key : nil)
        return ProviderAccountInfo(key: key, label: Self.label(of: tokens, provider: provider),
                                   plan: Self.plan(provider, usage: usage), active: !parked, provider: provider,
                                   parked: parked, needsSignIn: parked && state?.needsSignIn == true, usage: usage)
    }

    private func cachedUsage(_ provider: UsageProvider, key: String?) async -> UsageSnapshot? {
        guard let name = Self.fileNames(for: provider).first else { return nil }
        return try? await AppCacheStore(fileURL: fileURL(name, key: key)).load()?.usage
    }

    nonisolated private static func plan(_ provider: UsageProvider, usage: UsageSnapshot?) -> String {
        guard let plan = usage?.planType, !plan.isEmpty else { return "" }
        switch provider {
        case .codex: return UsageFormat.planLabel(plan)
        case .claudeCode: return ClaudeUsageParser.currentPlanName(plan)
        default: return plan
        }
    }

    // MARK: Keeping parked accounts fresh

    private func statesKey(_ provider: UsageProvider) -> String { "codex-meter.accounts.parked-state.v1.\(provider.rawValue)" }

    private func parkedStates(_ provider: UsageProvider) -> [String: ParkedAccountState] {
        guard let data = defaults.data(forKey: statesKey(provider)) else { return [:] }
        return (try? JSONDecoder().decode([String: ParkedAccountState].self, from: data)) ?? [:]
    }

    private func setParkedState(_ state: ParkedAccountState?, _ provider: UsageProvider, key: String) {
        var states = parkedStates(provider)
        states[key] = state
        if states.isEmpty {
            defaults.removeObject(forKey: statesKey(provider))
        } else if let data = try? JSONEncoder().encode(states) {
            defaults.set(data, forKey: statesKey(provider))
        }
    }

    nonisolated static func parkedFetchDue(now: Date, attemptAt: Date?, failures: Int, random01: Double) -> Bool {
        guard failures > 0 else {
            return attemptAt.map { now.timeIntervalSince($0) >= minimumParkedGap } ?? true
        }
        return StatusPollPolicy.shouldFetch(now: now, lastAttempt: attemptAt, failures: failures,
                                            retryAfterUntil: nil, foreground: true, random01: random01)
    }

    @discardableResult
    func refreshParked(_ provider: UsageProvider, now: Date = Date(),
                       random01: Double = Double.random(in: 0..<1)) async -> Int {
        var updated = 0
        for key in order(provider) {
            await lock()
            let fresh = await refreshOne(provider, key: key, now: now, random01: random01)
            unlock()
            if fresh { updated += 1 }
        }
        if updated > 0 {
            NotificationCenter.default.post(name: .providerAccountUsageChanged, object: provider.rawValue)
        }
        return updated
    }

    private func refreshOne(_ provider: UsageProvider, key: String, now: Date, random01: Double) async -> Bool {
        if let active = try? await store(provider).load(), active.isUsable, Self.key(of: active) == key {
            return false
        }
        let slot = store(provider, key: key)
        guard let tokens = try? await slot.load(), tokens.isUsable,
              let name = Self.fileNames(for: provider).first else { return false }
        var state = parkedStates(provider)[key] ?? ParkedAccountState()
        guard Self.parkedFetchDue(now: now, attemptAt: state.attemptAt, failures: state.failures,
                                  random01: random01) else { return false }
        state.attemptAt = now
        var fresh = false
        let cacheURL = fileURL(name, key: key)
        let kept = try? Data(contentsOf: cacheURL)
        do {
            try await fetchParked(provider, ParkedTokenStore(inner: slot), cacheURL)
            state.failures = 0
            state.needsSignIn = false
            fresh = true
        } catch {
            state.failures += 1
            if ParkedAccountFetch.needsSignIn(error) {
                state.needsSignIn = true
                DiagnosticLog.info("refresh", "parked_account_needs_sign_in", details: ["provider": provider.rawValue])
            } else {
                DiagnosticLog.error("refresh", "parked_account_refresh_failed", error: error,
                                    details: ["provider": provider.rawValue])
            }
            if let kept, !FileManager.default.fileExists(atPath: cacheURL.path) {
                try? kept.write(to: cacheURL, options: [.atomic])
            }
        }
        setParkedState(state, provider, key: key)
        return fresh
    }

    // MARK: Changing

    func receive(_ provider: UsageProvider, signingIn tokens: AuthTokens) async {
        await lock()
        defer { unlock() }
        await performReceive(provider, signingIn: tokens)
    }

    private func performReceive(_ provider: UsageProvider, signingIn tokens: AuthTokens) async {
        guard tokens.isUsable else { return }
        let key = Self.key(of: tokens)
        var keys = order(provider)
        let active = try? await store(provider).load()
        if let active, active.isUsable {
            let activeKey = Self.key(of: active)
            if activeKey == key {
                if !keys.contains(key) { keys.append(key); setOrder(keys, provider) }
                return
            }
            await park(provider, tokens: active, key: activeKey)
            if !keys.contains(activeKey) { keys.append(activeKey) }
        }
        if (try? await store(provider, key: key).load()) != nil {
            moveFiles(provider, from: key, to: nil)
            try? await store(provider, key: key).delete()
        } else {
            removeFiles(provider, key: nil)
        }
        if !keys.contains(key) { keys.append(key) }
        setOrder(keys, provider)
        StoreGeneration.shared.bump()
        Self.announce(provider)
    }

    @discardableResult
    func switchTo(_ provider: UsageProvider, key: String) async -> Bool {
        await lock()
        defer { unlock() }
        return await performSwitch(provider, key: key)
    }

    private func performSwitch(_ provider: UsageProvider, key: String) async -> Bool {
        guard let target = try? await store(provider, key: key).load(), target.isUsable else { return false }
        if let active = try? await store(provider).load(), active.isUsable {
            let activeKey = Self.key(of: active)
            if activeKey == key { return true }
            await park(provider, tokens: active, key: activeKey)
        } else {
            removeFiles(provider, key: nil)
        }
        try? await store(provider).save(target)
        moveFiles(provider, from: key, to: nil)
        try? await store(provider, key: key).delete()
        StoreGeneration.shared.bump()
        Self.announce(provider)
        return true
    }

    func removeParked(_ provider: UsageProvider, key: String) async {
        await lock()
        defer { unlock() }
        try? await store(provider, key: key).delete()
        removeFiles(provider, key: key)
        setOrder(order(provider).filter { $0 != key }, provider)
        setParkedState(nil, provider, key: key)
        Self.announce(provider)
    }

    func promoteNext(_ provider: UsageProvider, removing removedKey: String?) async -> Bool {
        await lock()
        defer { unlock() }
        return await performPromoteNext(provider, removing: removedKey)
    }

    private func performPromoteNext(_ provider: UsageProvider, removing removedKey: String?) async -> Bool {
        var keys = order(provider)
        if let removedKey {
            keys.removeAll { $0 == removedKey }
            setParkedState(nil, provider, key: removedKey)
        }
        setOrder(keys, provider)
        defer { Self.announce(provider) }
        guard (try? await store(provider).load())?.isUsable != true else { return false }
        for key in keys {
            guard let next = try? await store(provider, key: key).load(), next.isUsable else { continue }
            try? await store(provider).save(next)
            moveFiles(provider, from: key, to: nil)
            try? await store(provider, key: key).delete()
            StoreGeneration.shared.bump()
            return true
        }
        return false
    }

    private func park(_ provider: UsageProvider, tokens: AuthTokens, key: String) async {
        try? await store(provider, key: key).save(tokens)
        moveFiles(provider, from: nil, to: key)
    }

    private func moveFiles(_ provider: UsageProvider, from: String?, to: String?) {
        let manager = FileManager.default
        try? manager.createDirectory(at: directory, withIntermediateDirectories: true)
        for name in Self.fileNames(for: provider) {
            let source = fileURL(name, key: from)
            let destination = fileURL(name, key: to)
            try? manager.removeItem(at: destination)
            if manager.fileExists(atPath: source.path) { try? manager.moveItem(at: source, to: destination) }
        }
    }

    private func removeFiles(_ provider: UsageProvider, key: String?) {
        for name in Self.fileNames(for: provider) { try? FileManager.default.removeItem(at: fileURL(name, key: key)) }
    }

    nonisolated private static func announce(_ provider: UsageProvider) {
        NotificationCenter.default.post(name: .providerAccountsChanged, object: provider.rawValue)
    }
}

nonisolated struct ParkedTokenStore: TokenStoring {
    let inner: any TokenStoring

    func load() async throws -> AuthTokens? { try await inner.load() }

    func save(_ tokens: AuthTokens) async throws { try await inner.save(tokens) }

    func delete() async throws {}
}

public nonisolated struct AccountSlotTokenStore: TokenStoring {
    let provider: UsageProvider
    let inner: any TokenStoring
    let slots: ProviderAccountSlots

    public init(provider: UsageProvider, inner: (any TokenStoring)? = nil, slots: ProviderAccountSlots = .shared) {
        self.provider = provider
        self.inner = inner ?? KeychainTokenStore(account: ProviderAccountSlots.keychainAccount(for: provider))
        self.slots = slots
    }

    public func load() async throws -> AuthTokens? { try await inner.load() }

    public func save(_ tokens: AuthTokens) async throws {
        if let current = try? await inner.load(), current.isUsable,
           ProviderAccountSlots.key(of: current) == ProviderAccountSlots.key(of: tokens) {
            try await inner.save(tokens)
            return
        }
        await slots.receive(provider, signingIn: tokens)
        try await inner.save(tokens)
    }

    public func delete() async throws { try await inner.delete() }
}
