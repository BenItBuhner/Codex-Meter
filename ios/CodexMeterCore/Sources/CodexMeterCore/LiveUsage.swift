import Foundation
#if os(iOS) && canImport(ActivityKit)
import ActivityKit
#endif

public struct LiveUsageState: Codable, Hashable, Sendable {
    public var provider: String
    public var providerName: String
    public var windowLabel: String
    public var remainingPercent: Int
    public var resetAt: Date?
    public var isFast: Bool
    public var paceNote: String
    public var updatedAt: Date

    public init(provider: String, providerName: String, windowLabel: String, remainingPercent: Int,
                resetAt: Date?, isFast: Bool, paceNote: String, updatedAt: Date) {
        self.provider = provider
        self.providerName = providerName
        self.windowLabel = windowLabel
        self.remainingPercent = min(100, max(0, remainingPercent))
        self.resetAt = resetAt
        self.isFast = isFast
        self.paceNote = paceNote
        self.updatedAt = updatedAt
    }

    public var title: String { "\(providerName) \(windowLabel)" }

    public var windowToken: String {
        "\(provider)|\(windowLabel)|\(Int(resetAt?.timeIntervalSince1970 ?? 0))"
    }
}

public enum LiveUsage {
    public static func pick(_ inputs: [PriorityInput], now: Date = Date(),
                            sensitivity: UsagePaceSensitivity = .balanced) -> LiveUsageState? {
        var best: LiveUsageState?
        for input in inputs {
            guard let usage = input.usage else { continue }
            for (label, window) in PriorityReport.windows(usage) {
                let resetAt = window.effectiveResetDate(relativeTo: usage.fetchedAt)
                if let resetAt, resetAt <= now { continue }
                let pace = UsagePace.assess(window: window, observedAt: usage.fetchedAt, now: now, sensitivity: sensitivity)
                let fast = pace.isAvailable && pace.isAccelerated && window.remainingPercent > 0
                let state = LiveUsageState(
                    provider: input.provider.rawValue, providerName: input.provider.displayName, windowLabel: label,
                    remainingPercent: window.remainingPercent, resetAt: resetAt, isFast: fast,
                    paceNote: fast ? "At this pace, runs out in " + PriorityReport.duration(pace.estimatedRemaining) : "",
                    updatedAt: usage.fetchedAt
                )
                if best.map({ rank(state) < rank($0) }) ?? true { best = state }
            }
        }
        return best
    }

    private static func rank(_ state: LiveUsageState) -> Double {
        Double(state.remainingPercent) * (state.isFast ? 0.5 : 1)
    }

    public static func shouldAutoStart(_ state: LiveUsageState, threshold: Int, whenLow: Bool, whenFast: Bool,
                                       dismissedToken: String?) -> Bool {
        guard state.windowToken != dismissedToken, state.remainingPercent > 0 else { return false }
        return (whenLow && state.remainingPercent <= threshold) || (whenFast && state.isFast)
    }

    public static func staleDate(for state: LiveUsageState, now: Date = Date()) -> Date {
        min(state.resetAt ?? .distantFuture, now.addingTimeInterval(2 * 60 * 60))
    }
}

#if os(iOS) && canImport(ActivityKit)
public struct LiveUsageAttributes: ActivityAttributes, Sendable {
    public typealias ContentState = LiveUsageState

    public init() {}
}
#endif
