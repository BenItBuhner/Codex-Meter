import CodexMeterCore
import CryptoKit
import Foundation

nonisolated struct ProviderAccountInfo: Identifiable, Equatable, Sendable {
    let key: String
    let label: String
    let plan: String
    let active: Bool

    var id: String { key }

    var summary: String { plan.isEmpty ? label : "\(label) · \(plan)" }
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

    private let defaults: UserDefaults
    private let directory: URL
    private let makeStore: @Sendable (String) -> any TokenStoring

    init(
        defaultsSuite: String? = nil,
        directory: URL = AppCacheStore.defaultDirectoryURL(),
        makeStore: @escaping @Sendable (String) -> any TokenStoring = { KeychainTokenStore(account: $0) }
    ) {
        self.defaults = defaultsSuite.flatMap { UserDefaults(suiteName: $0) } ?? .standard
        self.directory = directory
        self.makeStore = makeStore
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
        var result: [ProviderAccountInfo] = []
        var listedActive = false
        for key in order(provider) {
            if key == activeKey, let active {
                result.append(.init(key: key, label: Self.label(of: active, provider: provider),
                                    plan: await plan(provider, key: nil), active: true))
                listedActive = true
            } else if let parked = try? await store(provider, key: key).load(), parked.isUsable {
                result.append(.init(key: key, label: Self.label(of: parked, provider: provider),
                                    plan: await plan(provider, key: key), active: false))
            }
        }
        if let activeKey, let active, !listedActive {
            result.insert(.init(key: activeKey, label: Self.label(of: active, provider: provider),
                                plan: await plan(provider, key: nil), active: true), at: 0)
        }
        return result
    }

    private func plan(_ provider: UsageProvider, key: String?) async -> String {
        guard let name = Self.fileNames(for: provider).first,
              let snapshot = try? await AppCacheStore(fileURL: fileURL(name, key: key)).load(),
              let plan = snapshot.usage?.planType, !plan.isEmpty else { return "" }
        switch provider {
        case .codex: return UsageFormat.planLabel(plan)
        case .claudeCode: return ClaudeUsageParser.currentPlanName(plan)
        default: return plan
        }
    }

    // MARK: Changing

    func receive(_ provider: UsageProvider, signingIn tokens: AuthTokens) async {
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
        try? await store(provider, key: key).delete()
        removeFiles(provider, key: key)
        setOrder(order(provider).filter { $0 != key }, provider)
        Self.announce(provider)
    }

    func promoteNext(_ provider: UsageProvider, removing removedKey: String?) async -> Bool {
        var keys = order(provider)
        if let removedKey { keys.removeAll { $0 == removedKey } }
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
