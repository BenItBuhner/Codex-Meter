import Foundation

public enum OpenCodeFree {
    static let day: TimeInterval = 86_400

    public static let cardTitle = "Daily free limit"

    public static let explanation = "For free models, counted per network. "
        + "OpenCode doesn't share how much is left."

    public static let editSummary = "When OpenCode's free models reset each day"

    public static let howItWorks = "No sign-in needed. OpenCode's free models have a daily limit for "
        + "each network, and Codex Meter shows when it resets. OpenCode doesn't share how much of it "
        + "is used, so there's no percentage."

    public static let privacy = "Codex Meter works out the reset time on this device. Nothing is sent "
        + "to OpenCode or anyone else."

    public static func nextReset(after now: Date) -> Date {
        let seconds = now.timeIntervalSince1970
        return Date(timeIntervalSince1970: ((seconds / day).rounded(.down) + 1) * day)
    }

    public static func snapshot(at now: Date) -> UsageSnapshot {
        UsageSnapshot(planType: "Free", allowed: true, limitReached: false, fiveHour: nil, weekly: nil,
                      fetchedAt: now)
    }
}
