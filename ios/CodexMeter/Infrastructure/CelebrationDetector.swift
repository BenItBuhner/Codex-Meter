import CodexMeterCore
import Foundation

/// Pure decision logic for unexpected allowance refills and reset-credit increases
/// (parity with upstream CelebrationDetector from Codex Meter 2.1+).
nonisolated public enum CelebrationDetector {
    public struct RefillMask: OptionSet, Sendable, Equatable {
        public let rawValue: Int

        public init(rawValue: Int) {
            self.rawValue = rawValue
        }

        public static let fiveHour = RefillMask(rawValue: 1 << 0)
        public static let weekly = RefillMask(rawValue: 1 << 1)
        public static let monthly = RefillMask(rawValue: 1 << 2)
    }

    public static let unknownUserResetSuppression: TimeInterval = 15 * 60

    /// Windows that became completely available before their previously advertised reset deadline,
    /// by more than `RefillGuard.onTimeTolerance`.
    public static func detectUnexpectedRefills(
        previous: UsageSnapshot?,
        current: UsageSnapshot
    ) -> RefillMask {
        guard let previous else { return [] }
        var mask: RefillMask = []
        if isUnexpectedRefill(
            previous: previous,
            oldWindow: previous.fiveHour,
            newWindow: current.fiveHour,
            observedAt: current.fetchedAt
        ) {
            mask.insert(.fiveHour)
        }
        if isUnexpectedRefill(
            previous: previous,
            oldWindow: previous.weekly,
            newWindow: current.weekly,
            observedAt: current.fetchedAt
        ) {
            mask.insert(.weekly)
        }
        if isUnexpectedRefill(
            previous: previous,
            oldWindow: previous.monthly,
            newWindow: current.monthly,
            observedAt: current.fetchedAt
        ) {
            mask.insert(.monthly)
        }
        return mask
    }

    public static func resetCreditsAdded(previous: Int, current: Int) -> Int {
        guard previous >= 0, current > previous else { return 0 }
        return current - previous
    }

    public static func withoutUserResetRefills(
        _ refills: RefillMask,
        observedAt: Date,
        fiveHourSuppressUntil: Date?,
        weeklySuppressUntil: Date?,
        monthlySuppressUntil: Date? = nil
    ) -> RefillMask {
        var result = refills
        if let fiveHourSuppressUntil, fiveHourSuppressUntil > observedAt {
            result.remove(.fiveHour)
        }
        if let weeklySuppressUntil, weeklySuppressUntil > observedAt {
            result.remove(.weekly)
        }
        if let monthlySuppressUntil, monthlySuppressUntil > observedAt {
            result.remove(.monthly)
        }
        return result
    }

    public static func expectedResetDate(
        snapshot: UsageSnapshot,
        window: UsageWindow?
    ) -> Date? {
        guard let window else { return nil }
        return window.effectiveResetDate(relativeTo: snapshot.fetchedAt)
    }

    public static func userResetSuppressionDeadline(
        snapshot: UsageSnapshot,
        window: UsageWindow?,
        now: Date
    ) -> Date? {
        guard let window, window.usedPercent > 0 else { return nil }
        if let expected = expectedResetDate(snapshot: snapshot, window: window), expected > now {
            return expected
        }
        return now.addingTimeInterval(unknownUserResetSuppression)
    }

    private static func isUnexpectedRefill(
        previous: UsageSnapshot,
        oldWindow: UsageWindow?,
        newWindow: UsageWindow?,
        observedAt: Date
    ) -> Bool {
        guard let oldWindow, let newWindow else { return false }
        guard RefillGuard.refilled(before: oldWindow, after: newWindow) else { return false }
        guard let expectedReset = expectedResetDate(snapshot: previous, window: oldWindow) else {
            return false
        }
        // A reset a few minutes early is the scheduled one, not a surprise.
        return RefillGuard.wellBeforeReset(expectedReset, observedAt: observedAt)
    }
}
