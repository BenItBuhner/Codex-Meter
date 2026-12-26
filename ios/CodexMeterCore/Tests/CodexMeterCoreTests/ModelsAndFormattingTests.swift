import Foundation
import XCTest
@testable import CodexMeterCore

final class ModelsAndFormattingTests: XCTestCase {
    func testUsageWindowAndSnapshotBusinessRules() {
        let now = Date(timeIntervalSince1970: 1_000)
        let fiveHour = UsageWindow(
            usedPercent: 125,
            windowSeconds: -1,
            resetAfterSeconds: 60,
            resetAt: nil
        )
        let weekly = UsageWindow(
            usedPercent: -10,
            windowSeconds: 604_800,
            resetAt: now.addingTimeInterval(120)
        )
        XCTAssertEqual(fiveHour.usedPercent, 100)
        XCTAssertEqual(fiveHour.remainingPercent, 0)
        XCTAssertEqual(fiveHour.windowSeconds, 0)
        XCTAssertEqual(fiveHour.effectiveResetDate(relativeTo: now), now.addingTimeInterval(60))
        XCTAssertTrue(fiveHour.showsResetCountdown)
        XCTAssertTrue(fiveHour.hasRemainingAllowance(atOrBelow: 10))
        XCTAssertNil(
            UsageWindow(
                usedPercent: 1,
                windowSeconds: 1,
                resetAt: Date(timeIntervalSince1970: 0)
            ).resetAt
        )

        let snapshot = UsageSnapshot(
            planType: "plus",
            allowed: true,
            limitReached: false,
            fiveHour: fiveHour,
            weekly: weekly,
            resetCreditsAvailable: -5,
            fetchedAt: now
        )
        XCTAssertEqual(snapshot.resetCreditsAvailable, 0)
        XCTAssertEqual(snapshot.nextReset(after: now), now.addingTimeInterval(60))
        XCTAssertTrue(snapshot.isStale(at: now.addingTimeInterval(61), maxAge: 60))
    }

    func testAdaptiveUsageModelsAndNextResetAcrossEveryLimit() {
        let now = Date(timeIntervalSince1970: 5_000)
        let standard = UsageWindow(
            usedPercent: 10,
            windowSeconds: 18_000,
            resetAfterSeconds: 600
        )
        let additional = UsageWindow(
            usedPercent: 20,
            windowSeconds: 3_600,
            resetAfterSeconds: 120
        )
        let limit = UsageLimit(
            id: " spark ",
            meteredFeature: "codex_bengalfox",
            primary: additional,
            secondary: nil
        )
        let snapshot = UsageSnapshot(
            planType: "plus",
            allowed: true,
            limitReached: false,
            fiveHour: standard,
            weekly: nil,
            additionalLimits: [limit, UsageLimit(id: "empty", primary: nil, secondary: nil)],
            usageCredits: UsageCredits(hasCredits: true, unlimited: false, balance: "10"),
            fetchedAt: now
        )

        XCTAssertEqual(limit.id, "spark")
        XCTAssertEqual(limit.displayName, "Codex Bengalfox")
        XCTAssertEqual(snapshot.additionalLimits.count, 1)
        XCTAssertEqual(snapshot.nextReset(after: now), now.addingTimeInterval(120))
        XCTAssertTrue(snapshot.hasDisplayableData)
    }

    func testUsageCreditVisibilityThresholdAndNumericParsing() {
        XCTAssertFalse(
            UsageCredits(hasCredits: false, unlimited: false, balance: "100").shouldDisplay
        )
        XCTAssertTrue(
            UsageCredits(hasCredits: false, unlimited: true, balance: nil).shouldDisplay
        )
        XCTAssertTrue(
            UsageCredits(hasCredits: true, unlimited: false, balance: nil).shouldDisplay
        )
        XCTAssertFalse(
            UsageCredits(hasCredits: true, unlimited: false, balance: "-1").shouldDisplay
        )
        XCTAssertFalse(
            UsageCredits(hasCredits: true, unlimited: false, balance: "0.0049").shouldDisplay
        )
        XCTAssertTrue(
            UsageCredits(hasCredits: true, unlimited: false, balance: "0.005").shouldDisplay
        )
        XCTAssertEqual(
            UsageCredits(hasCredits: true, unlimited: false, balance: "2,500.5").numericBalance,
            Decimal(string: "2500.5")
        )
        XCTAssertTrue(
            UsageCredits(hasCredits: true, unlimited: false, balance: "pending").shouldDisplay
        )
    }

    func testSpendControlLimitSanitizesAmountsAndFormatsCopy() throws {
        let english = Locale(identifier: "en_US")
        let limit = SpendControlLimit(
            source: " workspace_spend_controls ",
            limit: " 25000 ",
            used: "8000",
            remaining: "",
            usedPercent: 132,
            resetAfterSeconds: -5,
            resetAt: Date(timeIntervalSince1970: 0)
        )
        XCTAssertEqual(limit.source, "workspace_spend_controls")
        XCTAssertEqual(limit.limit, "25000")
        XCTAssertNil(limit.remaining)
        XCTAssertEqual(limit.numericRemaining, 17_000)
        XCTAssertEqual(limit.usedPercent, 100)
        XCTAssertEqual(limit.remainingPercent, 0)
        XCTAssertEqual(limit.resetAfterSeconds, 0)
        XCTAssertNil(limit.resetAt)
        XCTAssertFalse(limit.showsResetCountdown)
        XCTAssertNil(limit.effectiveResetDate(relativeTo: Date(timeIntervalSince1970: 1_000)))
        XCTAssertEqual(
            UsageFormat.spendControlUsage(limit, locale: english),
            "8,000 of 25,000 credits used"
        )
        XCTAssertEqual(
            UsageFormat.spendControlRemaining(limit, locale: english),
            "17,000 credits remaining"
        )

        let fractional = SpendControlLimit(
            limit: "2,500.5",
            used: "1",
            remaining: "1",
            usedPercent: 0,
            resetAfterSeconds: 600
        )
        XCTAssertEqual(
            UsageFormat.spendControlUsage(fractional, locale: english),
            "1 of 2,500.5 credits used"
        )
        XCTAssertEqual(
            UsageFormat.spendControlRemaining(fractional, locale: english),
            "1 credit remaining"
        )
        XCTAssertEqual(
            fractional.effectiveResetDate(relativeTo: Date(timeIntervalSince1970: 1_000)),
            Date(timeIntervalSince1970: 1_600)
        )

        let opaque = SpendControlLimit(limit: "pending", used: nil, usedPercent: 40)
        XCTAssertNil(opaque.numericLimit)
        XCTAssertNil(opaque.numericRemaining)
        XCTAssertNil(UsageFormat.spendControlUsage(opaque, locale: english))
        XCTAssertNil(UsageFormat.spendControlRemaining(opaque, locale: english))

        let control = SpendControl(reached: true, individualLimit: limit)
        XCTAssertEqual(
            try JSONDecoder().decode(SpendControl.self, from: JSONEncoder().encode(control)),
            control
        )
        XCTAssertEqual(
            try JSONDecoder().decode(SpendControl.self, from: Data("{}".utf8)),
            SpendControl(reached: false, individualLimit: nil)
        )
        XCTAssertEqual(
            try JSONDecoder().decode(
                SpendControlLimit.self,
                from: Data("{\"limit\":\"10\",\"usedPercent\":-3}".utf8)
            ),
            SpendControlLimit(limit: "10", used: nil, usedPercent: 0)
        )
    }

    func testSharedSnapshotIsSanitizedAndCodable() throws {
        let now = Date(timeIntervalSince1970: 2_000)
        let shared = SharedWidgetSnapshot(
            version: -1,
            mode: .demo,
            fetchedAt: now,
            planType: "plus",
            fiveHour: UsageWindow(usedPercent: -1, windowSeconds: -2),
            weekly: nil,
            resetCreditsAvailable: -3,
            freshness: .fresh
        )
        XCTAssertEqual(shared.version, 1)
        XCTAssertEqual(shared.fiveHour?.usedPercent, 0)
        XCTAssertEqual(shared.fiveHour?.windowSeconds, 0)
        XCTAssertEqual(shared.resetCreditsAvailable, 0)

        let encoded = try JSONEncoder().encode(shared)
        let decoded = try JSONDecoder().decode(SharedWidgetSnapshot.self, from: encoded)
        XCTAssertEqual(decoded, shared)
        XCTAssertEqual(SharedWidgetSnapshot.defaultFileName, "widget-snapshot.json")
        XCTAssertEqual(SharedWidgetSnapshot.signedOut.mode, .signedOut)
    }

    func testCacheModelsDecodeTolerantlyAndReapplySanitization() throws {
        let decoder = JSONDecoder()
        let usage = try decoder.decode(
            UsageSnapshot.self,
            from: Data("{\"resetCreditsAvailable\":-4}".utf8)
        )
        XCTAssertEqual(usage.planType, "")
        XCTAssertTrue(usage.allowed)
        XCTAssertFalse(usage.limitReached)
        XCTAssertEqual(usage.resetCreditsAvailable, 0)
        XCTAssertEqual(usage.fetchedAt, Date(timeIntervalSince1970: 0))

        let credits = try decoder.decode(
            ResetCreditsSnapshot.self,
            from: Data("{\"availableCount\":-2}".utf8)
        )
        XCTAssertEqual(credits.availableCount, 0)
        XCTAssertTrue(credits.credits.isEmpty)

        let result = try decoder.decode(
            ResetConsumeResult.self,
            from: Data("{\"windowsReset\":-3,\"refreshWarning\":\"\"}".utf8)
        )
        XCTAssertEqual(result.outcome, .unknown(""))
        XCTAssertEqual(result.windowsReset, 0)
        XCTAssertNil(result.refreshWarning)
    }

    func testFreshnessEvaluation() {
        let now = Date(timeIntervalSince1970: 100)
        XCTAssertEqual(
            WidgetSnapshotFreshness.evaluate(fetchedAt: nil, now: now, staleAfter: 10),
            .unavailable
        )
        XCTAssertEqual(
            WidgetSnapshotFreshness.evaluate(
                fetchedAt: now.addingTimeInterval(-10),
                now: now,
                staleAfter: 10
            ),
            .fresh
        )
        XCTAssertEqual(
            WidgetSnapshotFreshness.evaluate(
                fetchedAt: now.addingTimeInterval(-11),
                now: now,
                staleAfter: 10
            ),
            .stale
        )
    }

    func testResetOutcomeMessagesAndRoundTrip() throws {
        let success = ResetConsumeResult(
            outcome: .reset,
            windowsReset: 2,
            refreshWarning: "Refresh pending."
        )
        XCTAssertTrue(success.applied)
        XCTAssertEqual(
            success.userMessage,
            "Reset applied to 2 usage windows. Refresh pending."
        )
        XCTAssertEqual(
            try JSONDecoder().decode(
                ResetConsumeResult.self,
                from: JSONEncoder().encode(success)
            ),
            success
        )
        XCTAssertEqual(
            ResetConsumeResult(outcome: .nothingToReset, windowsReset: 0).userMessage,
            "There is no used ChatGPT allowance to reset right now."
        )
        XCTAssertEqual(ResetConsumeOutcome(code: "future_code"), .unknown("future_code"))
    }

    func testResetCountdownFollowsApiTimeline() {
        let unusedNoReset = UsageWindow(usedPercent: 0, windowSeconds: 18_000)
        let unusedWithResetAt = UsageWindow(
            usedPercent: 0,
            windowSeconds: 18_000,
            resetAt: Date(timeIntervalSince1970: 2_000_000_000)
        )
        let unusedWithResetAfter = UsageWindow(
            usedPercent: 0,
            windowSeconds: 18_000,
            resetAfterSeconds: 600
        )
        let usedNoReset = UsageWindow(usedPercent: 37, windowSeconds: 18_000)
        let usedWithReset = UsageWindow(
            usedPercent: 37,
            windowSeconds: 18_000,
            resetAfterSeconds: 600,
            resetAt: Date(timeIntervalSince1970: 2_000_000_000)
        )
        XCTAssertEqual(unusedNoReset.remainingPercent, 100)
        XCTAssertFalse(unusedNoReset.showsResetCountdown)
        XCTAssertTrue(unusedWithResetAt.showsResetCountdown)
        XCTAssertTrue(unusedWithResetAfter.showsResetCountdown)
        XCTAssertFalse(usedNoReset.showsResetCountdown)
        XCTAssertTrue(usedWithReset.showsResetCountdown)
    }

    func testUsageFormattingMatchesUpstreamLabelsAndDurations() {
        XCTAssertEqual(UsageFormat.planLabel(" pro-lite "), "Pro 100")
        XCTAssertEqual(UsageFormat.planLabel("pro_20x"), "Pro 200")
        XCTAssertEqual(UsageFormat.planLabel("pro_500"), "Pro 500")
        XCTAssertEqual(UsageFormat.planLabel("team"), "")
        let window = UsageWindow(usedPercent: 37, windowSeconds: 18_000)
        XCTAssertEqual(UsageFormat.percent(window), "63% left")
        XCTAssertEqual(UsageFormat.percent(window, display: .used, compact: true), "37%")
        XCTAssertEqual(UsageFormat.percent(nil, compact: false), "Unavailable")
        XCTAssertEqual(UsageFormat.percent(nil, compact: true), "—")

        let now = Date(timeIntervalSince1970: 0)
        XCTAssertEqual(
            UsageFormat.relative(until: now.addingTimeInterval(2 * 86_400 + 3 * 3_600 + 59), from: now),
            "in 2d 3h"
        )
        XCTAssertEqual(
            UsageFormat.relative(until: now.addingTimeInterval(3_600 + 5 * 60), from: now),
            "in 1h 5m"
        )
        XCTAssertEqual(UsageFormat.relative(until: now.addingTimeInterval(59), from: now), "now")
        XCTAssertEqual(
            UsageFormat.reset(
                UsageWindow(usedPercent: 0, windowSeconds: 18_000),
                display: .relative,
                fetchedAt: now,
                now: now
            ),
            ""
        )
        XCTAssertEqual(
            UsageFormat.reset(
                UsageWindow(
                    usedPercent: 0,
                    windowSeconds: 18_000,
                    resetAfterSeconds: 600
                ),
                display: .relative,
                fetchedAt: now,
                now: now
            ),
            "Resets in 10m"
        )
        XCTAssertEqual(UsageFormat.updated(fetchedAt: now, now: now), "Updated just now")
        XCTAssertEqual(
            UsageFormat.updated(fetchedAt: now, now: now.addingTimeInterval(25 * 3_600)),
            "Updated 1d ago"
        )
    }
}
