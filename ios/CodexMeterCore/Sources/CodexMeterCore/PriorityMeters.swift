import Foundation

/// The meters a user pinned to the Priority page, stored as ordered `<providerId>:<meterKey>` ids.
public enum PriorityMeters {
    public static let title = "Pinned"
    public static let addLabel = "Add meter"
    public static let pickerIntro = "Pin the meters Priority should always show, and drag them into order."
    public static let carouselLabel = "Show as carousel"
    public static let carouselFooter = "Pinned meters sit side by side in one row you swipe through."
    public static let noMetersLine = "No meters yet. Refresh a provider to load its limits."

    /// A meter the picker offers: its id, its name, and what it reads right now.
    public struct Choice: Sendable, Equatable, Identifiable {
        public let id: String
        public let provider: UsageProvider
        public let title: String
        public let summary: String
        public let pinned: Bool
    }

    public static func id(provider: UsageProvider, key: String) -> String {
        "\(provider.rawValue):\(key)"
    }

    public static func providerID(_ id: String) -> String {
        guard let colon = id.firstIndex(of: ":"), colon != id.startIndex else { return "" }
        return String(id[..<colon])
    }

    public static func meterKey(_ id: String) -> String {
        guard let colon = id.firstIndex(of: ":"), colon != id.startIndex else { return "" }
        return String(id[id.index(after: colon)...])
    }

    public static func isMeterKey(_ key: String) -> Bool {
        key == DashboardSections.fiveHour || key == DashboardSections.weekly || key == DashboardSections.monthly
            || (DashboardSections.isLimitKey(key) && key.count > "limit:".count)
    }

    public static func isValid(_ id: String) -> Bool {
        !providerID(id).isEmpty && isMeterKey(meterKey(id))
    }

    /// The meter keys a provider reports right now, in the order its own page lists them.
    public static func keys(_ usage: UsageSnapshot?) -> [String] {
        guard let usage else { return [] }
        return DashboardSections.providerSections(snapshot: usage, emptyDefaults: [], includeHistory: false)
            .filter(isMeterKey)
    }

    public static func limit(_ usage: UsageSnapshot?, key: String) -> UsageLimit? {
        guard let usage, DashboardSections.isLimitKey(key) else { return nil }
        return usage.additionalLimits.first { DashboardSections.limitKey($0) == key }
    }

    /// The windows behind one meter key: one for a plain limit, up to two for a model-specific limit.
    public static func windows(_ usage: UsageSnapshot?, key: String) -> [UsageWindow] {
        guard let usage else { return [] }
        switch key {
        case DashboardSections.fiveHour: return [usage.fiveHour].compactMap { $0 }
        case DashboardSections.weekly: return [usage.weekly].compactMap { $0 }
        case DashboardSections.monthly: return [usage.monthly].compactMap { $0 }
        default:
            guard let additional = limit(usage, key: key) else { return [] }
            return [additional.primary, additional.secondary].compactMap { $0 }
        }
    }

    /// Valid ids in their saved order, without repeats.
    public static func sanitized(_ ids: [String]) -> [String] {
        var seen = Set<String>()
        return ids.map { $0.trimmingCharacters(in: .whitespaces) }.filter { isValid($0) && seen.insert($0).inserted }
    }

    public static func setPinned(_ saved: [String], id: String, pinned: Bool) -> [String] {
        var ids = sanitized(saved)
        guard isValid(id) else { return ids }
        if !pinned {
            ids.removeAll { $0 == id }
        } else if !ids.contains(id) {
            ids.append(id)
        }
        return ids
    }

    /// Applies a new order for the pinned meters that are on screen, leaving the rest (signed-out
    /// providers, meters not reported right now) in the places they had.
    public static func reorder(_ saved: [String], shownOrder: [String]) -> [String] {
        var ids = sanitized(saved)
        var shown: [String] = []
        for id in shownOrder where ids.contains(id) && !shown.contains(id) { shown.append(id) }
        var next = 0
        for index in ids.indices where shown.contains(ids[index]) {
            ids[index] = shown[next]
            next += 1
        }
        return ids
    }

    /// What the picker lists: pinned meters first in their saved order, then the rest that can be added.
    public static func choiceOrder(saved: [String], available: [String]) -> [String] {
        var out: [String] = []
        for id in saved where available.contains(id) && !out.contains(id) { out.append(id) }
        for id in available where !out.contains(id) { out.append(id) }
        return out
    }

    /// Every meter the given signed-in providers report, pinned ones first in their saved order.
    public static func choices(_ providers: [PriorityInput], saved: [String]) -> [Choice] {
        var rows: [String: Choice] = [:]
        var available: [String] = []
        for input in providers {
            for key in keys(input.usage) {
                guard let first = windows(input.usage, key: key).first else { continue }
                let meterID = Self.id(provider: input.provider, key: key)
                guard rows[meterID] == nil else { continue }
                available.append(meterID)
                rows[meterID] = Choice(id: meterID, provider: input.provider,
                                  title: "\(input.provider.displayName) · \(keyLabel(input.provider, input.usage, key: key))",
                                  summary: "\(first.remainingPercent)% left", pinned: saved.contains(meterID))
            }
        }
        return choiceOrder(saved: saved, available: available).compactMap { rows[$0] }
    }

    /// One pinned meter as Priority rows: the provider's name, the limit, what is left and when it resets.
    static func items(_ provider: UsageProvider, _ usage: UsageSnapshot, key: String, now: Date, calendar: Calendar,
                      locale: Locale, uses24HourClock: Bool) -> [PriorityItem] {
        let additional = Self.limit(usage, key: key)
        return windows(usage, key: key).map { window in
            let label: String
            if let additional {
                label = provider == .grokBuild ? additional.displayName
                    : "\(limitTitle(additional)) · \(ProviderEvents.cadenceLabel(window))"
            } else {
                label = keyLabel(provider, usage, key: key)
            }
            var left = max(0, min(100, window.remainingPercent))
            var detail: String
            var surplus: Int?
            let resetAt = window.effectiveResetDate(relativeTo: usage.fetchedAt)
            if window.showsResetCountdown, let resetAt, resetAt <= now {
                left = 100
                detail = "Reset passed · refresh to update"
            } else {
                detail = "\(left)% left"
                let pace = UsagePace.assess(window: window, observedAt: usage.fetchedAt, now: now, sensitivity: .balanced)
                if !(pace.isAvailable && pace.isAccelerated) {
                    surplus = BurnAll.surplus(window, fetchedAt: usage.fetchedAt, now: now)
                }
                if let resetAt {
                    detail += " · " + PriorityReport.resetClock(resetAt, now: now, calendar: calendar, locale: locale,
                                                               uses24HourClock: uses24HourClock)
                }
            }
            return PriorityItem(provider: provider, title: "\(provider.displayName) · \(label)", detail: detail,
                                remainingPercent: left, at: resetAt, meterKey: key, surplus: surplus)
        }
    }

    /// Pinned meters that sit together and belong to one provider: the page draws the provider's
    /// name once above them, then that provider's own card for each key.
    public struct Run: Sendable, Equatable, Identifiable {
        public let provider: UsageProvider
        public let keys: [String]

        public var id: String { PriorityMeters.id(provider: provider, key: keys.first ?? "") }
    }

    /// The Meters section's rows as runs, in pinned order. A provider pinned on both sides of
    /// another gets a run on each side.
    public static func runs(_ items: [PriorityItem]) -> [Run] {
        var runs: [Run] = []
        for item in items {
            guard let key = item.meterKey else { continue }
            if let last = runs.last, last.provider == item.provider {
                if !last.keys.contains(key) {
                    runs[runs.count - 1] = Run(provider: last.provider, keys: last.keys + [key])
                }
            } else {
                runs.append(Run(provider: item.provider, keys: [key]))
            }
        }
        return runs
    }

    static func keyLabel(_ provider: UsageProvider, _ usage: UsageSnapshot?, key: String) -> String {
        switch key {
        case DashboardSections.fiveHour: return ProviderEvents.shortLabel(provider, usage)
        case DashboardSections.weekly: return "Weekly"
        case DashboardSections.monthly: return "Monthly"
        default:
            guard let additional = Self.limit(usage, key: key) else { return key }
            guard let primary = additional.primary, additional.secondary == nil else { return additional.displayName }
            let cadence = ProviderEvents.cadenceLabel(primary)
            return additional.displayName.lowercased().contains(cadence.lowercased()) ? additional.displayName
                : "\(additional.displayName) · \(cadence)"
        }
    }

    private static func limitTitle(_ limit: UsageLimit) -> String {
        if limit.limitReached { return limit.displayName + " (limit reached)" }
        if !limit.allowed { return limit.displayName + " (unavailable)" }
        return limit.displayName
    }
}
