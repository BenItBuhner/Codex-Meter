import Foundation

public enum RefillGuard {
    public static let onTimeTolerance: TimeInterval = 5 * 60
    public static let confirmDelay: TimeInterval = 120
    public static let minConfirmGap: TimeInterval = 90
    public static let holdExpires: TimeInterval = 30 * 60
    public static let minRefillUsedPercent = 3

    public static func refilled(before: UsageWindow?, after: UsageWindow?) -> Bool {
        guard let before, let after else { return false }
        return before.usedPercent >= minRefillUsedPercent && after.usedPercent == 0
    }

    public struct Verdict: Equatable, Sendable {
        public let hold: Bool
        public let heldSince: Date?
    }

    public static func check(
        previous: UsageSnapshot?,
        current: UsageSnapshot,
        heldSince: Date?,
        now: Date
    ) -> Verdict {
        guard suspect(previous: previous, current: current) else { return Verdict(hold: false, heldSince: nil) }
        if confirms(heldSince: heldSince, now: now) { return Verdict(hold: false, heldSince: nil) }
        if let heldSince, heldSince <= now, now.timeIntervalSince(heldSince) <= holdExpires {
            return Verdict(hold: true, heldSince: heldSince)
        }
        return Verdict(hold: true, heldSince: now)
    }

    public static func confirms(heldSince: Date?, now: Date) -> Bool {
        guard let heldSince, heldSince <= now else { return false }
        let age = now.timeIntervalSince(heldSince)
        return age >= minConfirmGap && age <= holdExpires
    }

    public static func suspect(previous: UsageSnapshot?, current: UsageSnapshot) -> Bool {
        guard let previous else { return false }
        let at = current.fetchedAt
        if suspect(previous: previous, before: previous.fiveHour, after: current.fiveHour, observedAt: at)
            || suspect(previous: previous, before: previous.weekly, after: current.weekly, observedAt: at)
            || suspect(previous: previous, before: previous.monthly, after: current.monthly, observedAt: at) {
            return true
        }
        for limit in current.additionalLimits where !limit.id.isEmpty {
            guard let before = previous.additionalLimits.first(where: { $0.id == limit.id }) else { continue }
            if suspect(previous: previous, before: before.primary, after: limit.primary, observedAt: at) {
                return true
            }
        }
        return false
    }

    public static func suspect(
        previous: UsageSnapshot,
        before: UsageWindow?,
        after: UsageWindow?,
        observedAt: Date
    ) -> Bool {
        guard let before, let after else { return false }
        let refilled = refilled(before: before, after: after)
        let back = before.windowSeconds > 0 && before.remainingPercent <= 0 && after.remainingPercent > 0
        guard refilled || back else { return false }
        guard let due = before.effectiveResetDate(relativeTo: previous.fetchedAt) else { return back }
        return wellBeforeReset(due, observedAt: observedAt)
    }

    public static func wellBeforeReset(_ due: Date, observedAt: Date) -> Bool {
        due.addingTimeInterval(-onTimeTolerance) > observedAt
    }
}
