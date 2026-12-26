import Foundation

/// "Burn all": a weekly or longer limit that resets soon with a lot left over. At the pace used so far this
/// window, part of the allowance would go unused, so it is worth spending now.
///
/// The rule (same as Android's BurnAll): the window is a day or longer, at most a quarter of it is left, and the
/// pace so far would still leave at least `minUnused`% unused at the reset. A weekly limit at 50% used after six
/// days spends about 8% a day, so with one day left about 42% would go unused.
public enum BurnAll {
    public static let title = "Burn all"
    /// The card line on every meter in surplus, on Priority and on the provider's own page.
    public static let label = "Surplus to burn"

    static let minWindowSeconds: Int64 = 86_400
    static let maxTimeLeft = 0.25
    static let minUnused = 25

    /// The percent of the allowance that would go unused at the reset at the pace so far, or nil when not in surplus.
    public static func surplus(_ window: UsageWindow?, fetchedAt: Date, now: Date) -> Int? {
        guard let window, window.windowSeconds >= minWindowSeconds,
              let resetAt = window.effectiveResetDate(relativeTo: fetchedAt) else { return nil }
        let windowLength = TimeInterval(window.windowSeconds)
        let left = resetAt.timeIntervalSince(now)
        guard left > 0, left <= windowLength * maxTimeLeft else { return nil }
        let elapsed = max(1, windowLength - left)
        let projected = Double(window.usedPercent) * left / elapsed
        let unused = Int((Double(window.remainingPercent) - projected).rounded(.down))
        return unused >= minUnused ? unused : nil
    }

    /// The value beside `label`: how much would go unused at the pace so far.
    public static func unusedText(_ surplus: Int) -> String {
        "~\(surplus)% unused"
    }

    public static func line(_ surplus: Int) -> String {
        "\(label) · \(unusedText(surplus))"
    }
}
