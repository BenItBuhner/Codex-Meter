import CodexMeterCore
import Foundation
import XCTest
@testable import CodexMeter

/// Several accounts per provider on iPhone and Mac: the same slot swap as Android and desktop.
final class ProviderAccountSlotsTests: XCTestCase {
    /// Keychain stand-in shared by every store of one test, keyed by Keychain account name.
    private final class MemoryKeychain: @unchecked Sendable {
        private let lock = NSLock()
        private var items: [String: AuthTokens] = [:]
        func get(_ account: String) -> AuthTokens? { lock.lock(); defer { lock.unlock() }; return items[account] }
        func set(_ account: String, _ tokens: AuthTokens?) { lock.lock(); items[account] = tokens; lock.unlock() }
    }

    private struct MemoryStore: TokenStoring {
        let keychain: MemoryKeychain
        let account: String
        func load() async throws -> AuthTokens? { keychain.get(account) }
        func save(_ tokens: AuthTokens) async throws { keychain.set(account, tokens) }
        func delete() async throws { keychain.set(account, nil) }
    }

    private var directory: URL!
    private var defaults: UserDefaults!
    private let keychain = MemoryKeychain()
    private var slots: ProviderAccountSlots!

    override func setUp() {
        directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let suite = "slots-\(UUID().uuidString)"
        defaults = UserDefaults(suiteName: suite)
        let keychain = keychain
        slots = ProviderAccountSlots(defaultsSuite: suite, directory: directory) { MemoryStore(keychain: keychain, account: $0) }
    }

    override func tearDown() {
        try? FileManager.default.removeItem(at: directory)
    }

    private func tokens(_ email: String) -> AuthTokens {
        AuthTokens(accessToken: "a-\(email)", refreshToken: "r-\(email)", idToken: "",
                   expiresAt: .distantFuture, accountID: "", email: email)
    }

    private func signIn(_ email: String, provider: UsageProvider = .claudeCode) async throws {
        let store = AccountSlotTokenStore(
            provider: provider,
            inner: MemoryStore(keychain: keychain, account: ProviderAccountSlots.keychainAccount(for: provider)),
            slots: slots
        )
        try await store.save(tokens(email))
    }

    private var claudeCache: URL { directory.appendingPathComponent(AppCacheStore.claudeFileName) }

    private func writeCache(plan: String, used: Int) async throws {
        let usage = UsageSnapshot(planType: plan, allowed: true, limitReached: false,
                                  fiveHour: UsageWindow(usedPercent: used, windowSeconds: 18_000, resetAt: .now.addingTimeInterval(3_600)),
                                  weekly: nil, fetchedAt: .now)
        _ = try await AppCacheStore(fileURL: claudeCache).updateUsage(usage)
    }

    private func cachedUsed() async -> Int? {
        try? await AppCacheStore(fileURL: claudeCache).load()?.usage?.fiveHour?.usedPercent
    }

    func testSecondSignInSetsTheFirstAsideAndSwitchingBringsItBack() async throws {
        try await signIn("me@home.example")
        try await writeCache(plan: "max", used: 40)
        try await signIn("me@work.example")
        let afterSecond = await cachedUsed()
        XCTAssertNil(afterSecond, "the new account must not show the first account's numbers")

        var accounts = await slots.accounts(.claudeCode)
        XCTAssertEqual(accounts.map(\.label), ["me@home.example", "me@work.example"])
        XCTAssertEqual(accounts.map(\.active), [false, true])

        try await writeCache(plan: "team", used: 10)
        let switched = await slots.switchTo(.claudeCode, key: accounts[0].key)
        XCTAssertTrue(switched)
        let home = await cachedUsed()
        XCTAssertEqual(home, 40)
        XCTAssertEqual(keychain.get(ClaudeCodeService.keychainAccount)?.email, "me@home.example")

        accounts = await slots.accounts(.claudeCode)
        XCTAssertEqual(accounts.map(\.active), [true, false])
        XCTAssertEqual(accounts[1].plan, "team")
    }

    func testSigningInAgainToTheSameAccountKeepsItsNumbers() async throws {
        try await signIn("me@home.example")
        try await writeCache(plan: "max", used: 40)
        try await signIn("ME@home.example")
        let used = await cachedUsed()
        XCTAssertEqual(used, 40)
        let count = await slots.accounts(.claudeCode).count
        XCTAssertEqual(count, 1)
    }

    func testRemovingAndPromoting() async throws {
        try await signIn("me@home.example")
        try await writeCache(plan: "max", used: 40)
        try await signIn("me@work.example")
        // Sign out of the shown (work) account, as the service does, then let the next take over.
        keychain.set(ClaudeCodeService.keychainAccount, nil)
        try? FileManager.default.removeItem(at: claudeCache)
        let promoted = await slots.promoteNext(.claudeCode, removing: ProviderAccountSlots.key(of: tokens("me@work.example")))
        XCTAssertTrue(promoted)
        XCTAssertEqual(keychain.get(ClaudeCodeService.keychainAccount)?.email, "me@home.example")
        let used = await cachedUsed()
        XCTAssertEqual(used, 40)

        try await signIn("me@work.example")
        await slots.removeParked(.claudeCode, key: ProviderAccountSlots.key(of: tokens("me@home.example")))
        let left = await slots.accounts(.claudeCode)
        XCTAssertEqual(left.map(\.label), ["me@work.example"])
        let parkedFiles = try FileManager.default.contentsOfDirectory(atPath: directory.path).filter { $0.contains(".acct-") }
        XCTAssertEqual(parkedFiles, [])
    }

    func testKeysPreferIdThenEmailThenKey() {
        let withID = AuthTokens(accessToken: "a", refreshToken: "r", idToken: "", expiresAt: .distantFuture, accountID: "org_1", email: "x@y.z")
        XCTAssertEqual(ProviderAccountSlots.key(of: withID), "id:org_1")
        XCTAssertEqual(ProviderAccountSlots.key(of: tokens(" A@B.c")), "email:a@b.c")
        let apiKey = AuthTokens(accessToken: "sk-1234abcd", refreshToken: "sk-1234abcd", idToken: "", expiresAt: .distantFuture,
                                accountID: providerAPIKeyAccount)
        XCTAssertTrue(ProviderAccountSlots.key(of: apiKey).hasPrefix("key:"))
        XCTAssertEqual(ProviderAccountSlots.label(of: apiKey, provider: .openrouter), "API key ending abcd")
    }
}
