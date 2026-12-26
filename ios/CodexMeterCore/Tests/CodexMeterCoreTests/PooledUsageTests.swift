import CodexMeterCore
import XCTest

final class PooledUsageTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)
    private let hour: TimeInterval = 3_600
    private let fiveHours: Int64 = 18_000
    private let week: Int64 = 604_800
    private let month: Int64 = 2_592_000

    private func window(_ used: Int, _ seconds: Int64, _ resetAt: Date?) -> UsageWindow {
        UsageWindow(usedPercent: used, windowSeconds: seconds, resetAt: resetAt)
    }

    private func snapshot(_ five: UsageWindow?, _ weekly: UsageWindow?, _ monthly: UsageWindow?,
                          _ fetchedAt: Date, limits: [UsageLimit] = []) -> UsageSnapshot {
        UsageSnapshot(planType: "", allowed: true, limitReached: false, fiveHour: five, weekly: weekly,
                      monthly: monthly, additionalLimits: limits, fetchedAt: fetchedAt)
    }

    private func member(_ id: String, _ snapshot: UsageSnapshot?) -> PooledUsage.Member {
        PooledUsage.Member(id: id, label: "\(id)@example.com", snapshot: snapshot)
    }

    private func after(_ hours: Double) -> Date { now.addingTimeInterval(hours * hour) }

    func testAveragesEveryAccountEqually() throws {
        let pool = PooledUsage.pool([
            member("plus", snapshot(window(37, fiveHours, after(4)), window(61, week, after(100)), nil, now)),
            member("team", snapshot(window(82, fiveHours, after(2)), window(44, week, after(70)), nil, after(-1))),
        ], now: now)
        XCTAssertEqual(pool.meters.count, 2)
        let five = try XCTUnwrap(pool.meter(DashboardSections.fiveHour))
        XCTAssertEqual(five.remainingPercent, 41)
        XCTAssertEqual(five.reporting, 2)
        XCTAssertEqual(five.lines.map(\.remainingPercent), [63, 18])
        XCTAssertEqual(five.title, "5-hour")
        XCTAssertEqual(pool.meter(DashboardSections.weekly)?.remainingPercent, 48)
        XCTAssertEqual(pool.fetchedAt, now)
        XCTAssertTrue(PooledUsage.pool(nil, now: now).meters.isEmpty)
    }

    func testSoonestResetWins() throws {
        let five = try XCTUnwrap(PooledUsage.pool([
            member("a", snapshot(window(10, fiveHours, after(4)), nil, nil, now)),
            member("b", snapshot(window(20, fiveHours, after(2)), nil, nil, now)),
            member("c", snapshot(window(30, fiveHours, nil), nil, nil, now)),
        ], now: now).meter(DashboardSections.fiveHour))
        XCTAssertEqual(five.resetAt, after(2))
        XCTAssertEqual(five.remainingPercent, 80)
        XCTAssertNil(five.lines[2].resetAt)
        XCTAssertEqual(five.window.resetAt, after(2))
        XCTAssertEqual(five.window.remainingPercent, 80)
    }

    func testLimitReachedNeedsEveryAccount() throws {
        let mixed = try XCTUnwrap(PooledUsage.pool([
            member("a", snapshot(window(100, fiveHours, after(1)), nil, nil, now)),
            member("b", snapshot(window(40, fiveHours, after(1)), nil, nil, now)),
        ], now: now).meter(DashboardSections.fiveHour))
        XCTAssertFalse(mixed.limitReached)
        XCTAssertEqual(mixed.remainingPercent, 30)
        XCTAssertEqual(mixed.lines.map(\.limitReached), [true, false])
        let all = try XCTUnwrap(PooledUsage.pool([
            member("a", snapshot(window(100, fiveHours, after(1)), nil, nil, now)),
            member("b", snapshot(window(100, fiveHours, after(2)), nil, nil, now)),
        ], now: now).meter(DashboardSections.fiveHour))
        XCTAssertTrue(all.limitReached)
        XCTAssertEqual(all.remainingPercent, 0)
    }

    func testStaleAndMissingAccountsAreLeftOut() throws {
        let fresh = member("fresh", snapshot(window(20, fiveHours, after(1)), nil, nil, after(-1)))
        let stale = member("stale", snapshot(window(90, fiveHours, after(1)), nil, nil,
                                             now.addingTimeInterval(-PooledUsage.staleAfter - 1)))
        let missing = member("missing", nil)
        let edge = member("edge", snapshot(window(40, fiveHours, after(1)), nil, nil,
                                           now.addingTimeInterval(-PooledUsage.staleAfter)))
        let pool = PooledUsage.pool([fresh, stale, missing, edge], now: now)
        let five = try XCTUnwrap(pool.meter(DashboardSections.fiveHour))
        XCTAssertEqual(five.remainingPercent, 70)
        XCTAssertEqual(five.reporting, 2)
        XCTAssertEqual(five.lines.map(\.updated), [true, false, false, true])
        XCTAssertEqual(PooledUsage.lineValue(five.lines[1], now: now), "Not updated")
        let none = PooledUsage.pool([stale, missing], now: now)
        XCTAssertTrue(none.meters.isEmpty)
        XCTAssertNil(none.snapshot)
        XCTAssertEqual(PooledUsage.idle(none.members).count, 2)
    }

    func testDifferentCadencesStayApart() throws {
        let pool = PooledUsage.pool([
            member("weekly", snapshot(nil, window(30, week, after(50)), nil, now)),
            member("monthly", snapshot(nil, nil, window(60, month, after(300)), now)),
        ], now: now)
        XCTAssertEqual(pool.meters.count, 2)
        let weekly = try XCTUnwrap(pool.meter(DashboardSections.weekly))
        let monthly = try XCTUnwrap(pool.meter(DashboardSections.monthly))
        XCTAssertEqual(weekly.remainingPercent, 70)
        XCTAssertEqual(weekly.reporting, 1)
        XCTAssertEqual(weekly.lines.count, 1)
        XCTAssertEqual(monthly.remainingPercent, 40)
        XCTAssertEqual(monthly.reporting, 1)
        let shortWindows = PooledUsage.pool([
            member("five", snapshot(window(10, fiveHours, after(1)), nil, nil, now)),
            member("day", snapshot(window(50, 86_400, after(1)), nil, nil, now)),
        ], now: now)
        XCTAssertEqual(shortWindows.meters.map(\.title), ["5-hour", "Daily"])
    }

    func testPassedResetCountsAsFull() throws {
        let five = try XCTUnwrap(PooledUsage.pool([
            member("reset", snapshot(window(90, fiveHours, after(-1)), nil, nil, after(-2))),
            member("busy", snapshot(window(50, fiveHours, after(1)), nil, nil, now)),
        ], now: now).meter(DashboardSections.fiveHour))
        XCTAssertEqual(five.lines[0].remainingPercent, 100)
        XCTAssertNil(five.lines[0].resetAt)
        XCTAssertEqual(five.remainingPercent, 75)
        XCTAssertEqual(five.resetAt, after(1))
    }

    func testAdditionalLimitsPoolByName() throws {
        let one = UsageLimit(id: "opus", name: "Opus", meteredFeature: "", allowed: true, limitReached: false,
                             primary: window(20, week, after(30)), secondary: nil)
        let two = UsageLimit(id: "opus", name: "Opus", meteredFeature: "", allowed: true, limitReached: false,
                             primary: window(60, week, after(20)), secondary: nil)
        let pool = PooledUsage.pool([
            member("a", snapshot(nil, nil, nil, now, limits: [one])),
            member("b", snapshot(nil, nil, nil, now, limits: [two])),
        ], now: now)
        XCTAssertEqual(pool.meters.count, 1)
        let limit = try XCTUnwrap(pool.meters.first)
        XCTAssertEqual(limit.sectionKey, DashboardSections.limitKey(one))
        XCTAssertEqual(limit.title, "Opus · Weekly")
        XCTAssertEqual(limit.remainingPercent, 60)
        XCTAssertEqual(limit.resetAt, after(20))
    }

    func testPooledSnapshotForWidgets() throws {
        let pooled = try XCTUnwrap(PooledUsage.pool([
            member("a", snapshot(window(20, fiveHours, after(1)), window(40, week, after(90)), nil, now)),
            member("b", snapshot(window(60, fiveHours, after(3)), window(80, week, after(30)), nil, after(-1))),
        ], now: now).snapshot)
        XCTAssertEqual(pooled.fiveHour?.remainingPercent, 60)
        XCTAssertEqual(pooled.weekly?.remainingPercent, 40)
        XCTAssertEqual(pooled.fiveHour?.resetAt, after(1))
        XCTAssertEqual(pooled.weekly?.resetAt, after(30))
        XCTAssertNil(pooled.monthly)
        XCTAssertFalse(pooled.limitReached)
        XCTAssertEqual(pooled.fetchedAt, now)
    }

    func testLineValues() throws {
        let five = try XCTUnwrap(PooledUsage.pool([
            member("a", snapshot(window(37, fiveHours, now.addingTimeInterval(3 * 3_600 + 59 * 60)), nil, nil, now)),
            member("b", snapshot(window(100, fiveHours, nil), nil, nil, now)),
            PooledUsage.Member(id: "c", label: "c", kind: "Grok Build", snapshot: nil, needsSignIn: true),
        ], now: now).meter(DashboardSections.fiveHour))
        XCTAssertEqual(PooledUsage.lineValue(five.lines[0], now: now), "63% left · Resets in 3h 59m")
        XCTAssertEqual(PooledUsage.lineValue(five.lines[1], now: now), "Limit reached")
        XCTAssertEqual(PooledUsage.lineValue(five.lines[2], now: now), "Needs sign-in again")
        XCTAssertEqual(five.lines[2].member.title, "c · Grok Build")
    }

    func testWidgetChoiceResolution() {
        let two = ["codex|id:a", "codex|id:b"]
        let one = ["codex|id:a"]
        XCTAssertEqual(WidgetAccounts.resolve("", memberIDs: two, appShowsAll: false), WidgetAccounts.active)
        XCTAssertEqual(WidgetAccounts.resolve("", memberIDs: two, appShowsAll: true), WidgetAccounts.all)
        XCTAssertEqual(WidgetAccounts.resolve(WidgetAccounts.all, memberIDs: two, appShowsAll: false), WidgetAccounts.all)
        XCTAssertEqual(WidgetAccounts.resolve("codex|id:b", memberIDs: two, appShowsAll: true), "codex|id:b")
        XCTAssertEqual(WidgetAccounts.resolve("codex|id:gone", memberIDs: two, appShowsAll: false), WidgetAccounts.active)
        XCTAssertEqual(WidgetAccounts.resolve("codex|id:gone", memberIDs: two, appShowsAll: true), WidgetAccounts.all)
        XCTAssertEqual(WidgetAccounts.resolve(WidgetAccounts.all, memberIDs: one, appShowsAll: true), WidgetAccounts.active)
        XCTAssertEqual(WidgetAccounts.resolve(nil, memberIDs: [], appShowsAll: true), WidgetAccounts.active)
        XCTAssertTrue(WidgetAccounts.offersChoice(two))
        XCTAssertFalse(WidgetAccounts.offersChoice(one))
        XCTAssertFalse(WidgetAccounts.offersChoice(nil))
    }

    func testWidgetChoiceStorage() {
        XCTAssertEqual(WidgetAccounts.choice(nil, family: "codex"), "")
        XCTAssertEqual(WidgetAccounts.choice("", family: "codex"), "")
        XCTAssertEqual(WidgetAccounts.choice("not json", family: "codex"), "")
        var stored = WidgetAccounts.with("", family: "codex", choice: WidgetAccounts.all)
        stored = WidgetAccounts.with(stored, family: "grok",
                                     choice: WidgetAccounts.memberID(backend: "grok", accountKey: "email:a@b.c"))
        XCTAssertEqual(WidgetAccounts.choice(stored, family: "codex"), WidgetAccounts.all)
        XCTAssertEqual(WidgetAccounts.choice(stored, family: "grok"), "grok|email:a@b.c")
        XCTAssertEqual(WidgetAccounts.choice(stored, family: "claude_code"), "")
        stored = WidgetAccounts.with(stored, family: "codex", choice: WidgetAccounts.sameAsApp)
        XCTAssertEqual(WidgetAccounts.choice(stored, family: "codex"), "")
        XCTAssertEqual(WidgetAccounts.with(stored, family: "grok", choice: ""), "")
        XCTAssertEqual(WidgetAccounts.choice(WidgetAccounts.with("broken", family: "codex", choice: WidgetAccounts.all),
                                             family: "codex"), WidgetAccounts.all)
    }

    func testSharedWidgetAccountsPickTheChosenAccountOrThePool() throws {
        let personal = snapshot(window(20, fiveHours, after(1)), window(40, week, after(90)), nil, now)
        let work = snapshot(window(60, fiveHours, after(3)), window(80, week, after(30)), nil, now)
        func payload(appShowsAll: Bool) -> SharedWidgetAccounts {
            SharedWidgetAccounts(families: [
                .init(id: "grok", name: "Grok", shown: "grok", appShowsAll: appShowsAll, accounts: [
                    .init(id: "cursor|email:a", backend: "cursor", label: "a", kind: "Grok Build", active: false,
                          needsSignIn: false, usage: personal),
                    .init(id: "grok|email:b", backend: "grok", label: "b", kind: "Grok", active: true,
                          needsSignIn: false, usage: work),
                ]),
                .init(id: "codex", name: "ChatGPT", shown: "codex", appShowsAll: true, accounts: [
                    .init(id: "codex|id:1", backend: "codex", label: "one", kind: "", active: true,
                          needsSignIn: false, usage: personal),
                ]),
            ])
        }
        let followsApp = payload(appShowsAll: false)
        XCTAssertNil(followsApp.usage(for: .grokBuild, choice: nil, now: now))
        XCTAssertEqual(followsApp.usage(for: .grokBuild, choice: "grok|email:b", now: now), work)
        XCTAssertEqual(followsApp.usage(for: .grok, choice: "cursor|email:a", now: now), personal)
        XCTAssertNil(followsApp.usage(for: .grok, choice: "grok|email:gone", now: now))
        XCTAssertEqual(followsApp.usage(for: .grok, choice: WidgetAccounts.all, now: now)?.fiveHour?.remainingPercent, 60)
        XCTAssertEqual(payload(appShowsAll: true).usage(for: .grok, choice: "", now: now)?.weekly?.remainingPercent, 40)
        XCTAssertEqual(payload(appShowsAll: true).usage(for: .grok, choice: "grok|email:gone", now: now)?
            .weekly?.remainingPercent, 40)
        XCTAssertNil(payload(appShowsAll: true).usage(for: .grokBuild, choice: "", now: now))
        XCTAssertNil(payload(appShowsAll: true).usage(for: .grokBuild, choice: "grok|email:gone", now: now))
        XCTAssertEqual(payload(appShowsAll: true).usage(for: .grokBuild, choice: WidgetAccounts.all, now: now)?
            .weekly?.remainingPercent, 40)
        XCTAssertNil(followsApp.usage(for: .codex, choice: WidgetAccounts.all, now: now))
        XCTAssertTrue(followsApp.offersChoice(.grokBuild))
        XCTAssertFalse(followsApp.offersChoice(.codex))
        XCTAssertFalse(followsApp.offersChoice(.claudeCode))
        XCTAssertEqual(followsApp.shownMember(of: .grokBuild), .grok)
        XCTAssertEqual(followsApp.shownMember(of: .claudeCode), .claudeCode)

        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        XCTAssertEqual(try decoder.decode(SharedWidgetAccounts.self, from: encoder.encode(followsApp)), followsApp)
    }
}
