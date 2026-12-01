import Foundation

/// Stable keys and merge rules for movable dashboard sections.
public enum DashboardSections {
    public static let fiveHour = "five_hour"
    public static let weekly = "weekly"
    public static let monthly = "monthly"
    public static let usageCredits = "usage_credits"
    /// Monthly credit limit from workspace spend controls (`spend_control.individual_limit`).
    public static let spendControl = "spend_control"
    public static let usageHistory = "usage_history"
    public static let resetCredits = "reset_credits"
    /// The Estimated value card on Claude Code and Cursor dashboards (Codex shows it in history).
    public static let valueEstimates = "value_estimates"

    private static let limitPrefix = "limit:"

    /// A stable key for an additional limit, preferring the API id over display names.
    public static func limitKey(_ limit: UsageLimit) -> String {
        let identity = [limit.id, limit.name, limit.meteredFeature, "additional"]
            .first { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }!
        let normalized = identity
            .lowercased(with: Locale(identifier: "en_US_POSIX"))
            .replacingOccurrences(of: ",", with: "_")
        return limitPrefix + normalized
    }

    public static func isLimitKey(_ key: String) -> Bool {
        key.hasPrefix(limitPrefix)
    }

    /// The short window to draw for `section` while the provider has paused it until the weekly
    /// limit resets (`UsageSnapshot.pausedShortWindows`), or nil when it isn't paused. It reads as
    /// used up and comes back with the weekly window of the same section. Mirrors Android.
    public static func pausedShortWindow(_ snapshot: UsageSnapshot?, _ section: String) -> UsageWindow? {
        guard let snapshot, snapshot.pausedShortWindows.contains(section) else { return nil }
        let weekly: UsageWindow?
        if section == fiveHour {
            weekly = snapshot.weekly
        } else {
            let limit = snapshot.additionalLimits.last { limitKey($0) == section }
            weekly = [limit?.primary, limit?.secondary].compactMap { $0 }.first { isWeekly($0) }
        }
        guard let weekly else { return nil }
        return UsageWindow(
            usedPercent: 100,
            windowSeconds: 5 * 3600,
            resetAfterSeconds: weekly.resetAfterSeconds,
            resetAt: weekly.resetAt
        )
    }

    private static func isWeekly(_ window: UsageWindow) -> Bool {
        (432_000...777_600).contains(window.windowSeconds)
    }

    /// Default order: standard windows, monthly, the monthly credit limit, detected additional
    /// limits, credits, history, resets.
    public static func defaultOrder(additionalLimits: [UsageLimit]) -> [String] {
        var result = [fiveHour, weekly, monthly, spendControl]
        for limit in additionalLimits {
            let key = limitKey(limit)
            if !result.contains(key) {
                result.append(key)
            }
        }
        result.append(contentsOf: [usageCredits, usageHistory, resetCredits])
        return result
    }

    /// Sections a provider other than Codex can show, in default order: its 5-hour, weekly, and
    /// monthly windows, its additional limits, then usage history when that provider keeps one.
    /// Without data yet, `emptyDefaults` stands in for the windows so Edit dashboard still lists
    /// that provider's usual cards. Mirrors Android's `DashboardSections.providerSections`.
    public static func providerSections(
        snapshot: UsageSnapshot?,
        emptyDefaults: [String],
        includeHistory: Bool = true,
        includeValue: Bool = false,
        includeResets: Bool = false
    ) -> [String] {
        var result: [String] = []
        if let snapshot {
            if snapshot.fiveHour != nil || snapshot.pausedShortWindows.contains(fiveHour) {
                result.append(fiveHour)
            }
            if snapshot.weekly != nil { result.append(weekly) }
            if snapshot.monthly != nil { result.append(monthly) }
            for limit in snapshot.additionalLimits {
                let key = limitKey(limit)
                if !result.contains(key) {
                    result.append(key)
                }
            }
        } else {
            result = deduplicating(emptyDefaults)
        }
        if includeValue, !result.contains(valueEstimates) {
            result.append(valueEstimates)
        }
        // Claude Code's saved resets, last like Codex's reset credits card.
        if includeResets, !result.contains(resetCredits) {
            result.append(resetCredits)
        }
        if includeHistory, !result.contains(usageHistory) {
            result.append(usageHistory)
        }
        return result
    }

    /// The cards a provider dashboard shows, in the user's order, without hidden ones.
    public static func visibleProviderSections(
        snapshot: UsageSnapshot,
        savedOrder: [String],
        hidden: [String],
        includeHistory: Bool = false,
        includeValue: Bool = false,
        includeResets: Bool = false
    ) -> [String] {
        let available = providerSections(
            snapshot: snapshot,
            emptyDefaults: [],
            includeHistory: includeHistory,
            includeValue: includeValue,
            includeResets: includeResets
        )
        let hiddenKeys = Set(hidden)
        return resolveOrder(saved: savedOrder, available: available)
            .filter { !hiddenKeys.contains($0) }
    }

    /// Applies a saved order to the currently available section keys.
    ///
    /// Unavailable saved keys are removed. Newly available keys are inserted after the nearest
    /// preceding key in the natural `available` order instead of being dumped at the end.
    public static func resolveOrder(saved: [String], available: [String]) -> [String] {
        let availableKeys = deduplicating(available)
        var result = deduplicating(saved).filter(availableKeys.contains)

        for (index, key) in availableKeys.enumerated() where !result.contains(key) {
            var insertionIndex = 0
            for precedingKey in availableKeys.prefix(index) {
                if let position = result.firstIndex(of: precedingKey) {
                    insertionIndex = max(insertionIndex, result.index(after: position))
                }
            }
            result.insert(key, at: insertionIndex)
        }
        return result
    }

    public static func resolveOrder(savedCSV: String, available: [String]) -> [String] {
        resolveOrder(saved: parseCSV(savedCSV), available: available)
    }

    public static func isHidden(_ hiddenCSV: String, key: String) -> Bool {
        parseCSV(hiddenCSV).contains(key)
    }

    /// Adds or removes a key from a comma-separated hidden-section setting.
    public static func settingHidden(_ hiddenCSV: String, key: String, hidden: Bool) -> String {
        let key = key.trimmingCharacters(in: .whitespacesAndNewlines)
        var keys = deduplicating(parseCSV(hiddenCSV))
        guard !key.isEmpty else {
            return serialize(keys)
        }
        if hidden {
            if !keys.contains(key) {
                keys.append(key)
            }
        } else {
            keys.removeAll { $0 == key }
        }
        return serialize(keys)
    }

    public static func parseCSV(_ csv: String) -> [String] {
        csv.split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
    }

    public static func serialize(_ keys: [String]) -> String {
        keys
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: ",")
    }

    private static func deduplicating(_ keys: [String]) -> [String] {
        var seen = Set<String>()
        return keys.filter { seen.insert($0).inserted }
    }
}
