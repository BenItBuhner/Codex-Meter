import CodexMeterCore
import Foundation
import XCTest
@testable import CodexMeter

final class ProviderAccountSlotsTests: XCTestCase {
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
        slots = ProviderAccountSlots(defaultsSuite: suite, directory: directory,
                                     makeStore: { MemoryStore(keychain: keychain, account: $0) })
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

    private final class FetchLog: @unchecked Sendable {
        private let lock = NSLock()
        private var emails: [String] = []
        private var failure: (any Error)?
        private var slots: ProviderAccountSlots?
        private var switching: Task<Bool, Never>?
        private var activeDuringFetch: String?

        var fetched: [String] { lock.lock(); defer { lock.unlock() }; return emails }
        var error: (any Error)? {
            get { lock.lock(); defer { lock.unlock() }; return failure }
            set { lock.lock(); failure = newValue; lock.unlock() }
        }
        var switchTask: Task<Bool, Never>? { lock.lock(); defer { lock.unlock() }; return switching }
        var seenActive: String? { lock.lock(); defer { lock.unlock() }; return activeDuringFetch }

        func record(_ email: String) { lock.lock(); emails.append(email); lock.unlock() }
        func switchDuringFetch(_ slots: ProviderAccountSlots) { lock.lock(); self.slots = slots; lock.unlock() }
        func slotsToSwitch() -> ProviderAccountSlots? {
            lock.lock(); defer { lock.unlock() }
            let once = slots
            slots = nil
            return once
        }
        func started(_ task: Task<Bool, Never>) { lock.lock(); switching = task; lock.unlock() }
        func sawActive(_ email: String?) { lock.lock(); activeDuringFetch = email; lock.unlock() }
    }

    private func usage(used: Int, at date: Date) -> UsageSnapshot {
        UsageSnapshot(planType: "pro", allowed: true, limitReached: false,
                      fiveHour: UsageWindow(usedPercent: used, windowSeconds: 18_000, resetAt: date.addingTimeInterval(3_600)),
                      weekly: nil, fetchedAt: date)
    }

    private func refreshingSlots(_ log: FetchLog, used: Int = 70) -> ProviderAccountSlots {
        let keychain = keychain
        let fresh = usage(used: used, at: Date(timeIntervalSince1970: 1_900_000_000))
        let activeAccount = ClaudeCodeService.keychainAccount
        return ProviderAccountSlots(
            defaultsSuite: "slots-\(UUID().uuidString)",
            directory: directory,
            fetchParked: { provider, store, cacheURL in
                guard let tokens = try await store.load() else { return }
                log.record(tokens.email)
                if let slots = log.slotsToSwitch() {
                    let key = ProviderAccountSlots.key(of: tokens)
                    log.started(Task { await slots.switchTo(provider, key: key) })
                    for _ in 0..<50 { await Task.yield() }
                    log.sawActive(keychain.get(activeAccount)?.email)
                }
                if let error = log.error {
                    try await store.delete()
                    throw error
                }
                try await store.save(AuthTokens(accessToken: "rotated", refreshToken: tokens.refreshToken, idToken: "",
                                                expiresAt: .distantFuture, accountID: "", email: tokens.email))
                _ = try await AppCacheStore(fileURL: cacheURL).updateUsage(fresh)
            },
            makeStore: { MemoryStore(keychain: keychain, account: $0) }
        )
    }

    private func parkedAccount(_ email: String) -> String {
        ClaudeCodeService.keychainAccount + ProviderAccountSlots.slotSuffix(ProviderAccountSlots.key(of: tokens(email)))
    }

    func testParkedAccountsRefreshWithTheirOwnTokensAtMostOnceAMinute() async throws {
        let log = FetchLog()
        slots = refreshingSlots(log)
        try await signIn("me@home.example")
        try await writeCache(plan: "max", used: 40)
        try await signIn("me@work.example")
        try await writeCache(plan: "team", used: 10)
        let start = Date(timeIntervalSince1970: 1_900_000_000)

        let first = await slots.refreshParked(.claudeCode, now: start)
        XCTAssertEqual(first, 1)
        XCTAssertEqual(log.fetched, ["me@home.example"], "only the parked account is fetched here")
        XCTAssertEqual(keychain.get(parkedAccount("me@home.example"))?.accessToken, "rotated")
        XCTAssertEqual(keychain.get(ClaudeCodeService.keychainAccount)?.accessToken, "a-me@work.example")
        let active = await cachedUsed()
        XCTAssertEqual(active, 10, "the active account's numbers are untouched")

        let accounts = await slots.accounts(.claudeCode)
        XCTAssertEqual(accounts.map(\.parked), [true, false])
        XCTAssertEqual(accounts[0].usage?.fiveHour?.usedPercent, 70)
        XCTAssertEqual(accounts[1].usage?.fiveHour?.usedPercent, 10)
        XCTAssertFalse(accounts[0].needsSignIn)

        let tooSoon = await slots.refreshParked(.claudeCode, now: start.addingTimeInterval(59))
        XCTAssertEqual(tooSoon, 0)
        XCTAssertEqual(log.fetched.count, 1)
        let later = await slots.refreshParked(.claudeCode, now: start.addingTimeInterval(60))
        XCTAssertEqual(later, 1)
        XCTAssertEqual(log.fetched.count, 2)

        let back = await slots.switchTo(.claudeCode, key: accounts[0].key)
        XCTAssertTrue(back)
        let shown = await cachedUsed()
        XCTAssertEqual(shown, 70, "bringing an account back shows what was fetched while it was parked")
    }

    func testARejectedParkedAccountNeedsSignInAgainAndIsNeverRemoved() async throws {
        let log = FetchLog()
        slots = refreshingSlots(log)
        try await signIn("me@home.example")
        try await writeCache(plan: "max", used: 40)
        try await signIn("me@work.example")
        let start = Date(timeIntervalSince1970: 1_900_000_000)

        log.error = ProviderClientError.unauthorized("Sign in again.")
        let rejected = await slots.refreshParked(.claudeCode, now: start)
        XCTAssertEqual(rejected, 0)
        var accounts = await slots.accounts(.claudeCode)
        XCTAssertEqual(accounts.map(\.label), ["me@home.example", "me@work.example"])
        XCTAssertTrue(accounts[0].needsSignIn)
        XCTAssertEqual(accounts[0].usage?.fiveHour?.usedPercent, 40, "the last numbers stay")
        XCTAssertEqual(keychain.get(parkedAccount("me@home.example"))?.accessToken, "a-me@home.example")

        let backingOff = await slots.refreshParked(.claudeCode, now: start.addingTimeInterval(1), random01: 0.5)
        XCTAssertEqual(backingOff, 0)
        XCTAssertEqual(log.fetched.count, 1, "a failed account waits before trying again")

        log.error = nil
        let recovered = await slots.refreshParked(.claudeCode, now: start.addingTimeInterval(86_400))
        XCTAssertEqual(recovered, 1)
        accounts = await slots.accounts(.claudeCode)
        XCTAssertFalse(accounts[0].needsSignIn)
        XCTAssertEqual(accounts[0].usage?.fiveHour?.usedPercent, 70)
    }

    func testAFailedRefreshKeepsTheLastNumbersWithoutAskingToSignIn() async throws {
        let log = FetchLog()
        slots = refreshingSlots(log)
        try await signIn("me@home.example")
        try await writeCache(plan: "max", used: 40)
        try await signIn("me@work.example")

        log.error = URLError(.notConnectedToInternet)
        let failed = await slots.refreshParked(.claudeCode, now: Date(timeIntervalSince1970: 1_900_000_000))
        XCTAssertEqual(failed, 0)
        let accounts = await slots.accounts(.claudeCode)
        XCTAssertFalse(accounts[0].needsSignIn)
        XCTAssertEqual(accounts[0].usage?.fiveHour?.usedPercent, 40)
    }

    func testASwitchWaitsForARefreshInFlight() async throws {
        let log = FetchLog()
        slots = refreshingSlots(log)
        try await signIn("me@home.example")
        try await signIn("me@work.example")
        log.switchDuringFetch(slots)

        let updated = await slots.refreshParked(.claudeCode, now: Date(timeIntervalSince1970: 1_900_000_000))
        XCTAssertGreaterThanOrEqual(updated, 1)
        XCTAssertEqual(log.seenActive, "me@work.example", "the switch did not run in the middle of the fetch")
        let switched = await log.switchTask?.value
        XCTAssertEqual(switched, true)
        XCTAssertEqual(keychain.get(ClaudeCodeService.keychainAccount)?.email, "me@home.example")
        XCTAssertEqual(keychain.get(ClaudeCodeService.keychainAccount)?.accessToken, "rotated")
        let shown = await cachedUsed()
        XCTAssertEqual(shown, 70)
    }

    func testParkedFetchTimingAndSignInErrors() {
        let now = Date(timeIntervalSince1970: 1_900_000_000)
        XCTAssertTrue(ProviderAccountSlots.parkedFetchDue(now: now, attemptAt: nil, failures: 0, random01: 0))
        XCTAssertFalse(ProviderAccountSlots.parkedFetchDue(now: now, attemptAt: now.addingTimeInterval(-59), failures: 0, random01: 0))
        XCTAssertTrue(ProviderAccountSlots.parkedFetchDue(now: now, attemptAt: now.addingTimeInterval(-60), failures: 0, random01: 0))
        XCTAssertFalse(ProviderAccountSlots.parkedFetchDue(now: now, attemptAt: now.addingTimeInterval(-1), failures: 3, random01: 0.5))

        XCTAssertTrue(ParkedAccountFetch.needsSignIn(ProviderClientError.signedOut))
        XCTAssertTrue(ParkedAccountFetch.needsSignIn(CodexServiceError.http(status: 401, message: "")))
        XCTAssertTrue(ParkedAccountFetch.needsSignIn(ClaudeServiceError.message(ClaudeCodeService.rejectedSignInMessage)))
        XCTAssertTrue(ParkedAccountFetch.needsSignIn(GrokBuildServiceError.message(GrokBuildService.expiredSignInMessage)))
        XCTAssertFalse(ParkedAccountFetch.needsSignIn(CodexServiceError.http(status: 500, message: "")))
        XCTAssertFalse(ParkedAccountFetch.needsSignIn(ProviderClientError.message("Offline")))
        XCTAssertFalse(ParkedAccountFetch.needsSignIn(URLError(.timedOut)))
    }

    func testAccountRowsNameTheirKindAndPlan() {
        let account = ProviderAccountInfo(key: "email:a@b.c", label: "a@b.c", plan: "Pro", active: true, provider: .grokBuild)
            .shown(as: .grokBuild, kind: UsageProvider.grokBuild.backendName, active: false)
        XCTAssertEqual(account.detail, "Grok Build · Pro")
        XCTAssertEqual(account.summary, "a@b.c · Grok Build · Pro")
        XCTAssertEqual(account.id, "cursor|email:a@b.c")
        XCTAssertFalse(account.active)
        XCTAssertEqual(ProviderAccountInfo(key: "k", label: "me", plan: "", active: true).summary, "me")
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
