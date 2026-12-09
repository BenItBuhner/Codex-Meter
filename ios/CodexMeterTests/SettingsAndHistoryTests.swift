import CodexMeterCore
import Foundation
import XCTest
@testable import CodexMeter

final class SettingsAndHistoryTests: XCTestCase {
    func testResetAutoUseSettingsDefaultAndRoundTrip() throws {
        let legacy = try JSONDecoder().decode(AppSettings.self, from: Data("{}".utf8))
        XCTAssertTrue(legacy.creditExpiryAutoApplyEnabled)
        XCTAssertEqual(legacy.creditExpiryAutoApplyLeadMinutes, 30)
        XCTAssertFalse(legacy.lowUsageAutoUseEnabled)
        XCTAssertEqual(legacy.lowUsageAutoUseThreshold, 1)
        XCTAssertEqual(legacy.lowUsageAutoUseMetric, .both)

        var custom = AppSettings()
        custom.creditExpiryAutoApplyLeadMinutes = 60
        custom.lowUsageAutoUseEnabled = true
        custom.lowUsageAutoUseThreshold = 2
        custom.lowUsageAutoUseMetric = .weekly
        let decoded = try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(custom))
        XCTAssertEqual(decoded, custom)
    }

    /// Issue #214: the running-low waits default to 15 minutes, keep their own value per limit
    /// and provider, and fall back to the default when a stored value isn't on the menu.
    func testRunningLowWaitsDefaultRoundTripAndFallBack() throws {
        let legacy = try JSONDecoder().decode(AppSettings.self, from: Data("{}".utf8))
        XCTAssertEqual(legacy.lowUsageFiveHourWaitMinutes, 15)
        XCTAssertEqual(legacy.lowUsageWeeklyWaitMinutes, 15)
        XCTAssertEqual(legacy.claudeResetFiveHourWaitMinutes, 15)
        XCTAssertEqual(legacy.claudeResetWeeklyWaitMinutes, 15)

        var custom = AppSettings()
        custom.lowUsageWeeklyWaitMinutes = 1_440
        custom.claudeResetFiveHourWaitMinutes = 120
        let decoded = try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(custom))
        XCTAssertEqual(decoded, custom)
        XCTAssertEqual(decoded.lowUsageFiveHourWaitMinutes, 15)
        XCTAssertEqual(decoded.claudeResetWeeklyWaitMinutes, 15)

        let offMenu = try JSONDecoder().decode(AppSettings.self, from: Data(
            #"{"lowUsageFiveHourWaitMinutes":1440,"lowUsageWeeklyWaitMinutes":0}"#.utf8))
        XCTAssertEqual(offMenu.lowUsageFiveHourWaitMinutes, 15, "a day isn't offered for the 5-hour limit")
        XCTAssertEqual(offMenu.lowUsageWeeklyWaitMinutes, 0, "Don't wait is kept")
    }

    func testDashboardSettingsOrderVisibilityAndTransferRoundTrip() throws {
        let spark = "limit:codex-spark"
        var settings = AppSettings()
        settings.setDashboardSectionVisible(DashboardSections.weekly, visible: false)
        settings.setDashboardSectionVisible(spark, visible: false)
        settings.setDashboardOrder([
            DashboardSections.usageHistory,
            spark,
            DashboardSections.fiveHour,
            DashboardSections.usageHistory
        ])

        XCTAssertFalse(settings.isDashboardSectionVisible(DashboardSections.weekly))
        XCTAssertFalse(settings.isDashboardSectionVisible(spark))
        XCTAssertEqual(
            settings.dashboardOrder,
            [DashboardSections.usageHistory, spark, DashboardSections.fiveHour]
        )

        XCTAssertTrue(settings.isDashboardSectionVisible(DashboardSections.spendControl))
        settings.setDashboardSectionVisible(DashboardSections.spendControl, visible: false)
        XCTAssertFalse(settings.showSpendControl)
        XCTAssertFalse(settings.isDashboardSectionVisible(DashboardSections.spendControl))

        let data = try JSONEncoder().encode(settings)
        let decoded = try SettingsTransferDocument.decode(data)
        XCTAssertEqual(decoded, settings)
        XCTAssertFalse(decoded.showSpendControl)
        XCTAssertTrue(
            try SettingsTransferDocument.decode(Data("{\"showWeekly\":false}".utf8)).showSpendControl,
            "Exports written before the monthly credit limit card keep it enabled"
        )

        var shown = decoded
        shown.setDashboardSectionVisible(spark, visible: true)
        XCTAssertTrue(shown.showAdditionalLimits)
        XCTAssertTrue(shown.isDashboardSectionVisible(spark))
        XCTAssertFalse(shown.dashboardHiddenSections.contains(spark))
    }

    func testEachProviderKeepsItsOwnDashboardLayout() throws {
        let spend = "limit:cursor_on_demand"
        var settings = AppSettings()
        settings.setDashboardOrder([DashboardSections.weekly, DashboardSections.fiveHour], for: .codex)
        settings.setDashboardOrder([spend, DashboardSections.weekly], for: .grokBuild)
        settings.setDashboardSectionVisible(DashboardSections.weekly, visible: false, for: .claudeCode)

        // Codex still uses its original fields, so existing layouts carry over.
        XCTAssertEqual(settings.dashboardOrder, [DashboardSections.weekly, DashboardSections.fiveHour])
        XCTAssertEqual(settings.savedDashboardOrder(for: .grokBuild), [spend, DashboardSections.weekly])
        XCTAssertEqual(settings.savedDashboardOrder(for: .claudeCode), [])
        XCTAssertTrue(settings.isDashboardSectionVisible(DashboardSections.weekly, for: .codex))
        XCTAssertTrue(settings.isDashboardSectionVisible(DashboardSections.weekly, for: .grokBuild))
        XCTAssertFalse(settings.isDashboardSectionVisible(DashboardSections.weekly, for: .claudeCode))
        XCTAssertTrue(settings.showWeekly)

        settings.setDashboardSectionVisible(DashboardSections.weekly, visible: false, for: .codex)
        XCTAssertFalse(settings.showWeekly)
        XCTAssertTrue(settings.isDashboardSectionVisible(DashboardSections.weekly, for: .grokBuild))

        let decoded = try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(settings))
        XCTAssertEqual(decoded, settings)

        settings.setDashboardSectionVisible(DashboardSections.weekly, visible: true, for: .claudeCode)
        XCTAssertTrue(settings.isDashboardSectionVisible(DashboardSections.weekly, for: .claudeCode))
    }

    func testUsagePaceSettingsDefaultRoundTripAndLegacyDecode() throws {
        XCTAssertTrue(AppSettings.defaults.usagePaceEnabled)
        XCTAssertEqual(AppSettings.defaults.usagePaceSensitivity, .balanced)

        var settings = AppSettings()
        settings.usagePaceEnabled = false
        settings.usagePaceSensitivity = .relaxed
        let decoded = try SettingsTransferDocument.decode(JSONEncoder().encode(settings))
        XCTAssertEqual(decoded, settings)
        XCTAssertFalse(decoded.usagePaceEnabled)
        XCTAssertEqual(decoded.usagePaceSensitivity, .relaxed)

        let legacy = try SettingsTransferDocument.decode(Data(#"{"refreshMinutes": 15}"#.utf8))
        XCTAssertEqual(legacy.refreshMinutes, 15)
        XCTAssertTrue(legacy.usagePaceEnabled)
        XCTAssertEqual(legacy.usagePaceSensitivity, .balanced)
    }

    func testPaceEstimateLabelsFollowTheProjection() {
        let observedAt = Date(timeIntervalSince1970: 2_000_000_000)

        let onPace = UsagePace.assess(
            window: UsageWindow(
                usedPercent: 50,
                windowSeconds: 18_000,
                resetAt: observedAt.addingTimeInterval(9_000)
            ),
            observedAt: observedAt,
            now: observedAt
        )
        XCTAssertTrue(onPace.isAvailable)
        XCTAssertFalse(onPace.isAccelerated)
        XCTAssertEqual(onPace.estimateLabel(now: observedAt), "Est. 2h 30m")
        XCTAssertEqual(
            onPace.estimateAccessibilityValue(now: observedAt),
            "estimated 2h 30m left"
        )
        XCTAssertEqual(
            onPace.estimateLabel(now: observedAt.addingTimeInterval(8_970)),
            "Est. 1m"
        )

        let later = observedAt.addingTimeInterval(1_800)
        let exhausted = UsagePace.assess(
            window: UsageWindow(
                usedPercent: 90,
                windowSeconds: 18_000,
                resetAt: observedAt.addingTimeInterval(10_800)
            ),
            observedAt: observedAt,
            now: later
        )
        XCTAssertTrue(exhausted.isAccelerated)
        XCTAssertEqual(exhausted.estimateLabel(now: later), "Est. depleted")
        XCTAssertEqual(exhausted.estimateAccessibilityValue(now: later), "estimated depleted")

        XCTAssertNil(UsagePaceAssessment.unavailable.estimateLabel())
        XCTAssertNil(UsagePaceAssessment.unavailable.estimateAccessibilityValue())
    }

    func testUsageHistoryStoreRecordsPersistsAndClearsBoundedSamples() async throws {
        let fileURL = temporaryFileURL("usage-history.json")
        defer { try? FileManager.default.removeItem(at: fileURL) }
        let store = UsageHistoryStore(fileURL: fileURL)
        let observedAt = Date(timeIntervalSince1970: 2_000_000_000)

        let first = UsageSnapshot(
            planType: "plus",
            allowed: true,
            limitReached: false,
            fiveHour: UsageWindow(
                usedPercent: 20,
                windowSeconds: 18_000,
                resetAt: observedAt.addingTimeInterval(3_600)
            ),
            weekly: UsageWindow(
                usedPercent: 40,
                windowSeconds: 604_800,
                resetAt: observedAt.addingTimeInterval(300_000)
            ),
            fetchedAt: observedAt
        )
        let recorded = try await store.record(first)
        XCTAssertEqual(recorded.fiveHour.samples.count, 1)
        XCTAssertEqual(recorded.weekly.samples.count, 1)
        XCTAssertTrue(recorded.monthly.samples.isEmpty)

        let duplicate = UsageSnapshot(
            planType: "plus",
            allowed: true,
            limitReached: false,
            fiveHour: UsageWindow(
                usedPercent: 20,
                windowSeconds: 18_000,
                resetAt: observedAt.addingTimeInterval(3_600)
            ),
            weekly: first.weekly,
            fetchedAt: observedAt.addingTimeInterval(60)
        )
        let coalesced = try await store.record(duplicate)
        XCTAssertEqual(coalesced.fiveHour.samples.count, 1)
        XCTAssertEqual(coalesced.fiveHour.samples.first?.observedAt, duplicate.fetchedAt)

        let reloaded = await UsageHistoryStore(fileURL: fileURL).load()
        XCTAssertEqual(reloaded, coalesced)

        try await store.clear()
        let cleared = await store.load()
        XCTAssertEqual(cleared, .empty)
        XCTAssertFalse(FileManager.default.fileExists(atPath: fileURL.path))
    }
}
