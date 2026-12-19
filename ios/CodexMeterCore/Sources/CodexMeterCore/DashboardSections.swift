import Foundation

public enum DashboardSections {
    public static let fiveHour = "five_hour"
    public static let weekly = "weekly"
    public static let monthly = "monthly"
    public static let usageCredits = "usage_credits"
    public static let spendControl = "spend_control"
    public static let usageHistory = "usage_history"
    public static let resetCredits = "reset_credits"
    public static let valueEstimates = "value_estimates"
    public static let freeLimit = "free_limit"

    private static let limitPrefix = "limit:"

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

    public static func providerSections(
        snapshot: UsageSnapshot?,
        emptyDefaults: [String],
        includeHistory: Bool = true,
        includeValue: Bool = false,
        includeResets: Bool = false,
        includeFreeLimit: Bool = false
    ) -> [String] {
        var result: [String] = []
        if let snapshot {
            if snapshot.fiveHour != nil { result.append(fiveHour) }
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
        if includeResets, !result.contains(resetCredits) {
            result.append(resetCredits)
        }
        if includeHistory, !result.contains(usageHistory) {
            result.append(usageHistory)
        }
        if includeFreeLimit, !result.contains(freeLimit) {
            result.append(freeLimit)
        }
        return result
    }

    public static func visibleProviderSections(
        snapshot: UsageSnapshot,
        savedOrder: [String],
        hidden: [String],
        includeHistory: Bool = false,
        includeValue: Bool = false,
        includeResets: Bool = false,
        includeFreeLimit: Bool = false
    ) -> [String] {
        let available = providerSections(
            snapshot: snapshot,
            emptyDefaults: [],
            includeHistory: includeHistory,
            includeValue: includeValue,
            includeResets: includeResets,
            includeFreeLimit: includeFreeLimit
        )
        let hiddenKeys = Set(hidden)
        return resolveOrder(saved: savedOrder, available: available)
            .filter { !hiddenKeys.contains($0) }
    }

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
