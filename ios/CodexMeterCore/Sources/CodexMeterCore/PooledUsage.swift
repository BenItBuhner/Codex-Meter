import Foundation

public enum PooledUsage {
    public static let staleAfter: TimeInterval = 3 * 3_600
    public static let notUpdated = "Not updated"
    public static let signInAgain = "Needs sign-in again"

    public struct Member: Sendable, Equatable {
        public let id: String
        public let label: String
        public let kind: String
        public let snapshot: UsageSnapshot?
        public let needsSignIn: Bool

        public init(id: String, label: String, kind: String = "", snapshot: UsageSnapshot?,
                    needsSignIn: Bool = false) {
            self.id = id
            self.label = label
            self.kind = kind
            self.snapshot = snapshot
            self.needsSignIn = needsSignIn
        }

        public var title: String {
            kind.isEmpty ? label : "\(label) · \(kind)"
        }

        public func fresh(at now: Date, staleAfter: TimeInterval = PooledUsage.staleAfter) -> Bool {
            guard let snapshot, snapshot.fetchedAt.timeIntervalSince1970 > 0 else { return false }
            return now.timeIntervalSince(snapshot.fetchedAt) <= staleAfter
        }
    }

    public struct Line: Sendable, Equatable, Identifiable {
        public let member: Member
        public let updated: Bool
        public let remainingPercent: Int
        public let resetAt: Date?
        public let limitReached: Bool

        public var id: String { member.id }
    }

    public struct Meter: Sendable, Equatable, Identifiable {
        public let sectionKey: String
        public let title: String
        public let windowSeconds: Int64
        public let remainingPercent: Int
        public let resetAt: Date?
        public let limitReached: Bool
        public let reporting: Int
        public let lines: [Line]

        public var id: String { "\(sectionKey)@\(windowSeconds)" }

        public var window: UsageWindow {
            UsageWindow(usedPercent: 100 - remainingPercent, windowSeconds: windowSeconds, resetAt: resetAt)
        }
    }

    public struct Pool: Sendable, Equatable {
        public let members: [Member]
        public let meters: [Meter]
        public let fetchedAt: Date?

        public func meter(_ sectionKey: String) -> Meter? {
            meters.first { $0.sectionKey == sectionKey }
        }

        public var snapshot: UsageSnapshot? {
            let fiveHour = meter(DashboardSections.fiveHour)
            let weekly = meter(DashboardSections.weekly)
            let monthly = meter(DashboardSections.monthly)
            guard fiveHour != nil || weekly != nil || monthly != nil else { return nil }
            let reached = [fiveHour, weekly, monthly].contains { $0?.limitReached == true }
            return UsageSnapshot(planType: "", allowed: true, limitReached: reached, fiveHour: fiveHour?.window,
                                 weekly: weekly?.window, monthly: monthly?.window,
                                 fetchedAt: fetchedAt ?? Date(timeIntervalSince1970: 0))
        }
    }

    private struct Group {
        let sectionKey: String
        let title: String
        let windowSeconds: Int64
        var windows: [Int: UsageWindow] = [:]
    }

    public static func pool(_ members: [Member]?, now: Date,
                            staleAfter: TimeInterval = PooledUsage.staleAfter) -> Pool {
        let all = members ?? []
        var order: [String] = []
        var groups: [String: Group] = [:]
        var newest: Date?

        func add(_ sectionKey: String, _ title: String, byCadence: Bool, _ index: Int, _ window: UsageWindow) {
            let id = byCadence ? "\(sectionKey)@\(window.windowSeconds)" : sectionKey
            if groups[id] == nil {
                groups[id] = Group(sectionKey: sectionKey, title: title, windowSeconds: window.windowSeconds)
                order.append(id)
            }
            if groups[id]?.windows[index] == nil {
                groups[id]?.windows[index] = window
            }
        }

        for pass in 0..<4 {
            for (index, member) in all.enumerated() {
                guard member.fresh(at: now, staleAfter: staleAfter), let snapshot = member.snapshot else { continue }
                newest = max(newest ?? snapshot.fetchedAt, snapshot.fetchedAt)
                switch pass {
                case 0:
                    if let window = snapshot.fiveHour {
                        add(DashboardSections.fiveHour, cadenceLabel(window), byCadence: true, index, window)
                    }
                case 1:
                    if let window = snapshot.weekly {
                        add(DashboardSections.weekly, "Weekly", byCadence: false, index, window)
                    }
                case 2:
                    if let window = snapshot.monthly {
                        add(DashboardSections.monthly, "Monthly", byCadence: false, index, window)
                    }
                default:
                    for limit in snapshot.additionalLimits {
                        let key = DashboardSections.limitKey(limit)
                        if let window = limit.primary {
                            add(key, "\(limit.displayName) · \(cadenceLabel(window))", byCadence: true, index, window)
                        }
                        if let window = limit.secondary {
                            add(key, "\(limit.displayName) · \(cadenceLabel(window))", byCadence: true, index, window)
                        }
                    }
                }
            }
        }
        let meters = order.compactMap { groups[$0] }.map { meter($0, all, now: now, staleAfter: staleAfter) }
        return Pool(members: all, meters: meters, fetchedAt: newest)
    }

    private static func meter(_ group: Group, _ all: [Member], now: Date, staleAfter: TimeInterval) -> Meter {
        var lines: [Line] = []
        var total = 0
        var reporting = 0
        var soonest: Date?
        var everyReached = true
        for (index, member) in all.enumerated() {
            guard let window = group.windows[index], let snapshot = member.snapshot else {
                if !member.fresh(at: now, staleAfter: staleAfter) {
                    lines.append(Line(member: member, updated: false, remainingPercent: -1, resetAt: nil,
                                      limitReached: false))
                }
                continue
            }
            var resetAt = window.effectiveResetDate(relativeTo: snapshot.fetchedAt)
            var remaining = window.remainingPercent
            if window.showsResetCountdown, let passed = resetAt, passed <= now {
                remaining = 100
                resetAt = nil
            }
            let reached = remaining <= 0
            total += remaining
            reporting += 1
            everyReached = everyReached && reached
            if let resetAt, resetAt > now, soonest.map({ resetAt < $0 }) ?? true {
                soonest = resetAt
            }
            lines.append(Line(member: member, updated: true, remainingPercent: remaining, resetAt: resetAt,
                              limitReached: reached))
        }
        let average = reporting == 0
            ? 0 : Int((Double(total) / Double(reporting)).rounded(.toNearestOrAwayFromZero))
        return Meter(sectionKey: group.sectionKey, title: group.title, windowSeconds: group.windowSeconds,
                     remainingPercent: average, resetAt: soonest, limitReached: reporting > 0 && everyReached,
                     reporting: reporting, lines: lines)
    }

    public static func idle(_ members: [Member]) -> [Line] {
        members.map { Line(member: $0, updated: false, remainingPercent: -1, resetAt: nil, limitReached: false) }
    }

    public static func lineValue(_ line: Line, now: Date) -> String {
        if line.member.needsSignIn { return signInAgain }
        guard line.updated else { return notUpdated }
        let left = line.limitReached ? "Limit reached" : "\(line.remainingPercent)% left"
        guard let resetAt = line.resetAt else { return left }
        return "\(left) · Resets \(UsageFormat.relative(until: resetAt, from: now))"
    }

    public static func cadenceLabel(_ window: UsageWindow) -> String {
        let seconds = window.windowSeconds
        if (432_000...777_600).contains(seconds) { return "Weekly" }
        if (2_419_200...2_678_400).contains(seconds) { return "Monthly" }
        if (10_800...28_800).contains(seconds) {
            let hours = max(1, Int((Double(seconds) / 3_600).rounded(.toNearestOrAwayFromZero)))
            return "\(hours)-hour"
        }
        if seconds == 86_400 { return "Daily" }
        if seconds > 0, seconds % 86_400 == 0 { return "\(seconds / 86_400)-day" }
        if seconds > 0, seconds % 3_600 == 0 { return "\(seconds / 3_600)-hour" }
        return "Usage"
    }
}
