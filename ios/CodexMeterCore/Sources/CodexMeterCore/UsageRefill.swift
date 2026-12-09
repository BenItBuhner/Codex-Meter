import Foundation

public enum UsageRefill {
    public enum Armed: Codable, Sendable, Equatable {
        case at(Date)
        case unknownReset
    }

    public static let tolerance: TimeInterval = 60

    public enum Decision: Sendable, Equatable {
        case none
        case arm(Armed)
        case back(left: Int)
    }

    public static func usedUp(_ window: UsageWindow?) -> Bool {
        guard let window else { return false }
        return window.windowSeconds > 0 && window.remainingPercent <= 0
    }

    public static func decide(armed: Armed?, window: UsageWindow?, observedAt: Date, now: Date) -> Decision {
        guard let window, window.windowSeconds > 0 else { return .none }
        if usedUp(window) {
            let target: Armed
            if let resetAt = window.effectiveResetDate(relativeTo: observedAt) {
                guard resetAt > now else { return .none }
                target = .at(resetAt)
            } else {
                target = .unknownReset
            }
            if target == armed { return .none }
            if case .at(let new) = target, case .at(let old)? = armed, abs(new.timeIntervalSince(old)) < tolerance {
                return .none
            }
            return .arm(target)
        }
        return armed == nil ? .none : .back(left: window.remainingPercent)
    }

    public static func title(_ provider: String) -> String {
        "\(provider) usage is back"
    }

    public static func text(_ provider: String, label: String, left: Int?) -> String {
        let limit = "Your " + (label.isEmpty ? "usage" : label.lowercased()) + " limit"
        if let left { return limit + " refilled to \(left)% left. You can use \(provider) again." }
        return limit + " has reset. You can use \(provider) again."
    }
}
