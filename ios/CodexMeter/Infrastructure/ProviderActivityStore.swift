import CodexMeterCore
import Foundation

enum UsageBackAction: Equatable {
    case schedule(id: String, title: String, body: String, at: Date)
    case postNow(id: String, title: String, body: String)
    case cancel(id: String)
}

@MainActor
final class ProviderActivityStore {
    static let shared = ProviderActivityStore()

    private static let prefix = "codexMeter.providerActivity."
    private static let eventsKey = prefix + "events"
    private static let codexCreditsKey = prefix + "codex.creditsSeen"
    static let userResetQuiet: TimeInterval = 15 * 60
    private static let windows = ["five_hour", "weekly", "monthly"]

    private let defaults: UserDefaults
    private let encoder = JSONEncoder()
    private let decoder = JSONDecoder()

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    // MARK: Events

    func recent(now: Date = Date()) -> [ProviderEvents.Event] {
        ProviderEvents.recent(loadEvents(), now: now)
    }

    private func loadEvents() -> [ProviderEvents.Event] {
        guard let data = defaults.data(forKey: Self.eventsKey) else { return [] }
        return (try? decoder.decode([ProviderEvents.Event].self, from: data)) ?? []
    }

    private func saveEvents(_ events: [ProviderEvents.Event]) {
        guard let data = try? encoder.encode(events) else { return }
        defaults.set(data, forKey: Self.eventsKey)
    }

    private func remember(_ event: ProviderEvents.Event?, now: Date) {
        guard let event else { return }
        saveEvents(ProviderEvents.remember(loadEvents(), event, now: now))
        DiagnosticLog.info("notifications", "provider_event", details: ["kind": event.kind, "provider": event.provider])
    }

    @discardableResult
    func usageSaved(_ provider: UsageProvider, previous: UsageSnapshot?, current: UsageSnapshot) -> ProviderEvents.Event? {
        guard let previous else { return nil }
        if let quietUntil = date(provider, "userResetUntil"), current.fetchedAt < quietUntil { return nil }
        let short = ProviderEvents.shortLabel(provider, current)
        let labels = ProviderEvents.refilledEarly(previous: previous, current: current, shortLabel: short)
        guard !labels.isEmpty else { return nil }
        let split = ProviderEvents.explainedByUses(labels, shortLabel: short, uses: uses(provider), now: current.fetchedAt)
        if !split.explained.isEmpty {
            saveEvents(ProviderEvents.attachRefills(loadEvents(), provider: provider, by: split.by,
                                                    refilled: split.explained, at: current.fetchedAt))
        }
        let event = ProviderEvents.surpriseRefill(provider, labels: split.rest, at: current.fetchedAt)
        if event != nil {
            DiagnosticLog.decision("surprise_refill_alerted", details: [
                "provider": provider.rawValue, "labels": split.rest.joined(separator: ","),
                "before": RefillGuard.describe(previous), "after": RefillGuard.describe(current)])
        }
        remember(event, now: current.fetchedAt)
        return event
    }

    func codexCreditCount(_ count: Int, now: Date = Date()) {
        guard count >= 0 else { return }
        if defaults.object(forKey: Self.codexCreditsKey) != nil {
            remember(ProviderEvents.newResetCredits(.codex, previous: defaults.integer(forKey: Self.codexCreditsKey),
                                                    current: count, at: now), now: now)
        }
        defaults.set(count, forKey: Self.codexCreditsKey)
    }

    @discardableResult
    func savedResetsChanging(_ provider: UsageProvider, stored: ClaudeSavedResets?, current: ClaudeSavedResets,
                             now: Date = Date()) -> ProviderEvents.Event? {
        let lastKey = key(provider, "resetsLast")
        let seenKey = key(provider, "resetsSeen")
        let previous = defaults.data(forKey: lastKey).flatMap { try? decoder.decode(ClaudeSavedResets.self, from: $0) }
            ?? stored
        let known = previous != nil || defaults.bool(forKey: seenKey)
        defaults.set(true, forKey: seenKey)
        if let data = try? encoder.encode(current) { defaults.set(data, forKey: lastKey) }
        guard known else { return nil }
        let used = ProviderEvents.usedSavedResets(previous: previous, current: current, now: now)
        if !used.isEmpty { resetsUsed(provider, used, now: now) }
        let added = ProviderEvents.addedSavedResets(previous: previous, current: current, now: now)
        guard !added.isEmpty else { return nil }
        let expiry = current.nextExpiry(at: now).map { UsageFormat.absolute($0, relativeTo: now) } ?? ""
        let event = ProviderEvents.newSavedResets(provider, added: added, availableNow: current.availableCount(at: now),
                                                  expiryText: expiry, at: now)
        remember(event, now: now)
        return event
    }

    private func resetsUsed(_ provider: UsageProvider, _ used: [ProviderEvents.Use], now: Date) {
        let kept = (used + uses(provider)).filter { now.timeIntervalSince($0.at) <= ProviderEvents.useExplains }
        if let data = try? encoder.encode(kept) { defaults.set(data, forKey: key(provider, "uses")) }
        let event = ProviderEvents.resetUsed(provider, uses: used, refilled: [], at: now)
        saveEvents(ProviderEvents.recent(ProviderEvents.explainEarlierRefills(loadEvents(), useEvent: event,
                                                                            uses: used, now: now), now: now))
        DiagnosticLog.info("notifications", "provider_reset_used", details: ["provider": provider.rawValue,
                                                                             "count": String(used.count)])
    }

    func uses(_ provider: UsageProvider) -> [ProviderEvents.Use] {
        defaults.data(forKey: key(provider, "uses")).flatMap { try? decoder.decode([ProviderEvents.Use].self, from: $0) } ?? []
    }

    func markUserReset(_ provider: UsageProvider, now: Date = Date()) {
        defaults.set(now.addingTimeInterval(Self.userResetQuiet).timeIntervalSince1970, forKey: key(provider, "userResetUntil"))
    }

    func dismiss(keys: [String]) {
        let drop = Set(keys)
        saveEvents(loadEvents().filter { !drop.contains($0.key) })
        DiagnosticLog.info("user", "priority_event_dismissed", details: ["count": String(drop.count)])
    }

    func clear(_ provider: UsageProvider) -> [String] {
        saveEvents(loadEvents().filter { $0.provider != provider.rawValue })
        for suffix in ["resetsSeen", "resetsLast", "userResetUntil", "uses"] {
            defaults.removeObject(forKey: key(provider, suffix))
        }
        if provider == .codex { defaults.removeObject(forKey: Self.codexCreditsKey) }
        var ids: [String] = []
        for index in Self.windows.indices {
            defaults.removeObject(forKey: backKey(provider, index))
            defaults.removeObject(forKey: backKey(provider, index) + ".label")
            ids.append(Self.backIdentifier(provider, index))
        }
        return ids
    }

    // MARK: Usage is back

    static func backIdentifiers(_ provider: UsageProvider) -> [String] {
        windows.indices.map { backIdentifier(provider, $0) }
    }

    static func backIdentifier(_ provider: UsageProvider, _ index: Int) -> String {
        "\(NotificationDeduplication.identifierPrefix)back.\(provider.rawValue).\(windows[index])"
    }

    func usageBack(_ provider: UsageProvider, snapshot: UsageSnapshot, now: Date = Date()) -> [UsageBackAction] {
        var actions: [UsageBackAction] = []
        let limits = [snapshot.fiveHour, snapshot.weekly, snapshot.monthly]
        let labels = [ProviderEvents.shortLabel(provider, snapshot), "Weekly", "Monthly"]
        for index in Self.windows.indices {
            let storeKey = backKey(provider, index)
            let armed = defaults.data(forKey: storeKey).flatMap { try? decoder.decode(UsageRefill.Armed.self, from: $0) }
            let id = Self.backIdentifier(provider, index)
            let window = limits[index]
            if let window, RefillGuard.blockedByLonger(snapshot, window) {
                if armed != nil {
                    defaults.removeObject(forKey: storeKey)
                    defaults.removeObject(forKey: storeKey + ".label")
                    actions.append(.cancel(id: id))
                    DiagnosticLog.decision("usage_back_ignored", details: [
                        "provider": provider.rawValue, "window": Self.windows[index],
                        "reason": "longer_limit_used_up", "left": String(window.remainingPercent)])
                }
                continue
            }
            let decision = UsageRefill.decide(armed: armed, window: window, observedAt: snapshot.fetchedAt, now: now)
            if decision != .none {
                var armedNow = false
                if case .arm = decision { armedNow = true }
                DiagnosticLog.decision(armedNow ? "usage_back_armed" : "usage_back_posted", details: [
                    "provider": provider.rawValue, "window": Self.windows[index],
                    "left": String(window?.remainingPercent ?? -1),
                    "weekly_left": String(snapshot.weekly?.remainingPercent ?? -1)])
            }
            switch decision {
            case .none:
                continue
            case .arm(let target):
                if let data = try? encoder.encode(target) { defaults.set(data, forKey: storeKey) }
                defaults.set(labels[index], forKey: storeKey + ".label")
                if case .at(let resetAt) = target {
                    actions.append(.schedule(id: id, title: UsageRefill.title(provider.displayName),
                                             body: UsageRefill.text(provider.displayName, label: labels[index], left: nil),
                                             at: resetAt))
                } else {
                    actions.append(.cancel(id: id))
                }
            case .back(let left):
                let label = defaults.string(forKey: storeKey + ".label") ?? labels[index]
                defaults.removeObject(forKey: storeKey)
                defaults.removeObject(forKey: storeKey + ".label")
                if case .at(let resetAt)? = armed, resetAt <= now {
                    actions.append(.cancel(id: id))
                } else {
                    actions.append(.postNow(id: id, title: UsageRefill.title(provider.displayName),
                                            body: UsageRefill.text(provider.displayName, label: label, left: left)))
                }
            }
        }
        return actions
    }

    // MARK: Keys

    private func key(_ provider: UsageProvider, _ suffix: String) -> String {
        Self.prefix + provider.rawValue + "." + suffix
    }

    private func backKey(_ provider: UsageProvider, _ index: Int) -> String {
        key(provider, "back." + Self.windows[index])
    }

    private func date(_ provider: UsageProvider, _ suffix: String) -> Date? {
        let value = defaults.double(forKey: key(provider, suffix))
        return value > 0 ? Date(timeIntervalSince1970: value) : nil
    }
}
