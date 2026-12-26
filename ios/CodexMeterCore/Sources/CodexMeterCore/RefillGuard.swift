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

    public static func noise(previous: UsageSnapshot?, current: UsageSnapshot?,
                             before: UsageWindow?, after: UsageWindow?) -> String {
        guard let previous, let current, let before, let after else { return "" }
        if routeChanged(previous: previous, current: current) { return "route_changed" }
        if blockedByLonger(current, after) || blockedByLonger(previous, before) { return "longer_limit_used_up" }
        return ""
    }

    public static func routeChanged(previous: UsageSnapshot?, current: UsageSnapshot?) -> Bool {
        guard let previous, let current else { return false }
        return (previous.weekly == nil) != (current.weekly == nil)
            || (previous.fiveHour == nil) != (current.fiveHour == nil)
    }

    public static func blockedByLonger(_ snapshot: UsageSnapshot?, _ window: UsageWindow?) -> Bool {
        guard let snapshot, let window, window.windowSeconds > 0 else { return false }
        let main = [snapshot.fiveHour, snapshot.weekly, snapshot.monthly]
        if main.contains(where: { $0 == window }) {
            return main.contains { usedUpLonger($0, than: window) }
        }
        return snapshot.additionalLimits.contains { usedUpLonger($0.primary, than: window) }
    }

    private static func usedUpLonger(_ other: UsageWindow?, than window: UsageWindow) -> Bool {
        guard let other else { return false }
        return other.windowSeconds > window.windowSeconds && other.remainingPercent <= 0
    }

    public static func describe(_ snapshot: UsageSnapshot?) -> String {
        guard let s = snapshot else { return "none" }
        var parts: [String] = []
        func part(_ name: String, _ w: UsageWindow?) {
            guard let w else { return }
            var text = "\(name)=\(w.usedPercent)%used"
            if let reset = w.effectiveResetDate(relativeTo: s.fetchedAt) {
                text += "/reset+\(Int(reset.timeIntervalSince(s.fetchedAt) / 60))m"
            }
            parts.append(text)
        }
        part("5h", s.fiveHour)
        part("wk", s.weekly)
        part("mo", s.monthly)
        for limit in s.additionalLimits { part(limit.id, limit.primary) }
        parts.append("at=\(Int64(s.fetchedAt.timeIntervalSince1970 * 1000))")
        return parts.joined(separator: " ")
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
        if routeChanged(previous: previous, current: current) { return true }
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
