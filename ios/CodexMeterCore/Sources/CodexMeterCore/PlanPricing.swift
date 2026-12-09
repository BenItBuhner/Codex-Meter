import Foundation

public struct PlanPricing: Sendable, Equatable {
    private static let fiveHourShareOfWeekly = 1.0 / 6.0

    public static let benchLeaderUrl = "https://www.benchleader.com/coding-plans"
    public static let holterUrl = "https://x.com/AdamHoltererer/status/2115827734223974762"
    public static let openAIPricingUrl = "https://learn.chatgpt.com/docs/pricing"

    static let grokBuildBasis = "Grok Build's own figure for the usage your plan includes at API prices; not a billing statement."

    public struct Estimate: Sendable, Equatable {
        public let model: String
        public let monthlyValueUsd: Double
        public let source: String
        public let sourceUrl: String
        public let dataDate: String
    }

    public struct Row: Sendable, Equatable {
        public let label: String
        public let value: String
    }

    public let planKey: String
    public let planLabel: String
    public let monthlyPriceUsd: Double
    public let monthlyValueUsd: Double
    public let basis: String
    public let reported: Bool
    public let byModel: [Estimate]

    private init(
        planKey: String,
        planLabel: String,
        monthlyPriceUsd: Double,
        monthlyValueUsd: Double,
        basis: String,
        reported: Bool = false,
        byModel: [Estimate] = []
    ) {
        self.planKey = planKey
        self.planLabel = planLabel
        self.monthlyPriceUsd = monthlyPriceUsd
        self.monthlyValueUsd = monthlyValueUsd
        self.basis = basis
        self.reported = reported
        self.byModel = byModel
    }

    private static func benchLeader(_ model: String, _ value: Double, _ date: String) -> Estimate {
        Estimate(model: model, monthlyValueUsd: value, source: "BenchLeader", sourceUrl: benchLeaderUrl, dataDate: date)
    }

    private static func holter(_ model: String, _ perDollar: Double, _ price: Double) -> Estimate {
        Estimate(model: model, monthlyValueUsd: perDollar * price, source: "Adam Holter", sourceUrl: holterUrl,
                 dataDate: "2026-10-29")
    }

    private static func estimated(_ key: String, _ label: String, _ price: Double, _ estimates: [Estimate]) -> PlanPricing {
        let head = estimates[0]
        let basis = "Estimate: \(head.model) at full use, from \(head.source) (data \(displayDate(head.dataDate)))."
            + " Model rows assume all usage on one model. Not a billing statement."
        return PlanPricing(planKey: key, planLabel: label, monthlyPriceUsd: price,
                           monthlyValueUsd: head.monthlyValueUsd, basis: basis, byModel: estimates)
    }

    private static func unknown(_ key: String, _ label: String, _ price: Double, _ why: String) -> PlanPricing {
        PlanPricing(planKey: key, planLabel: label, monthlyPriceUsd: price, monthlyValueUsd: 0,
                    basis: why + " Not a billing statement.")
    }

    public var hasValue: Bool {
        monthlyValueUsd > 0
    }

    public static func forProvider(_ provider: UsageProvider, snapshot: UsageSnapshot?) -> PlanPricing? {
        guard let snapshot else { return nil }
        switch provider {
        case .codex: return forPlan(snapshot.planType)
        case .claudeCode: return forClaudePlan(snapshot.planType)
        case .grokBuild: return forGrokBuild(snapshot)
        default: return nil
        }
    }

    public static func forPlan(_ planType: String?) -> PlanPricing? {
        guard let planType else { return nil }
        let normalized = planType
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: "_", with: "")
            .replacingOccurrences(of: "-", with: "")
            .replacingOccurrences(of: " ", with: "")
        switch normalized {
        case "plus":
            return estimated("plus", "Plus", 20, [
                benchLeader("GPT-6.1 Sol", 299, "2026-11-09"),
                holter("GPT-6 Astra", 32, 20),
                holter("GPT-6 Luna", 19, 20),
                holter("GPT-6.1 Terra", 18, 20),
                benchLeader("GPT-6 Sol", 323, "2026-09-24"),
            ])
        case "prolite", "pro5x", "pro100":
            return unknown("pro100", "Pro 100", 100, "No published estimate for Pro 100 yet (checked Nov 14, 2026).")
        case "pro", "pro20x", "pro200":
            return estimated("pro200", "Pro 200", 200, [benchLeader("GPT-6 Astra", 5_604, "2026-09-21")])
        case "pro500":
            return unknown("pro500", "Pro 500", 500, "No published estimate for Pro 500 yet (checked Nov 14, 2026).")
        default:
            return nil
        }
    }

    public static func forClaudePlan(_ planLabel: String?) -> PlanPricing? {
        guard let planLabel else { return nil }
        let normalized = planLabel
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: "claude", with: "")
            .replacingOccurrences(of: " ", with: "")
            .replacingOccurrences(of: "_", with: "")
            .replacingOccurrences(of: "-", with: "")
        switch normalized {
        case "pro":
            return estimated("claude_pro", "Claude Pro", 20, [
                benchLeader("Opus 5.5", 1_200, "2026-11-07"),
                benchLeader("Sonnet 5.5", 1_203, "2026-09-27"),
                benchLeader("Haiku 5.5", 877, "2026-09-27"),
            ])
        case "max", "max5x":
            return estimated("claude_max", "Claude Max", 100, [
                benchLeader("Opus 5.5", 7_224, "2026-10-03"),
                benchLeader("Sonnet 5.5", 7_224, "2026-10-03"),
                benchLeader("Haiku 5.5", 5_263, "2026-10-03"),
            ])
        case "ultra", "max20x":
            return estimated("claude_ultra", "Claude Ultra", 200, [
                holter("Opus 5.5", 66, 200),
                holter("Sonnet 5.5", 66, 200),
                holter("Haiku 5.5", 47, 200),
                holter("Fable 5.1", 6.4, 200),
            ])
        default:
            return nil
        }
    }

    public static func forGrokBuild(_ snapshot: UsageSnapshot?) -> PlanPricing? {
        guard let snapshot, let included = snapshot.includedValueUsd else { return nil }
        let weekly = snapshot.weekly != nil && snapshot.monthly == nil
        let label = snapshot.planType.trimmingCharacters(in: .whitespacesAndNewlines)
        return PlanPricing(
            planKey: "cursor_" + label.lowercased().replacingOccurrences(of: " ", with: "_"),
            planLabel: label.isEmpty ? "Grok Build" : "Grok Build \(label)",
            monthlyPriceUsd: grokBuildMonthlyPrice(label),
            monthlyValueUsd: weekly ? included * 4 : included,
            basis: grokBuildBasis,
            reported: true
        )
    }

    static func grokBuildMonthlyPrice(_ planLabel: String) -> Double {
        switch planLabel.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "plus": 8
        case "pro": 20
        case "premium": 30
        case "pro+": 60
        case "super": 100
        case "ultra": 200
        default: 0
        }
    }

    static func displayDate(_ iso: String) -> String {
        let months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
        let parts = iso.split(separator: "-")
        guard parts.count == 3, let month = Int(parts[1]), (1...12).contains(month), let day = Int(parts[2]) else {
            return iso
        }
        return "\(months[month - 1]) \(day), \(parts[0])"
    }

    public var weeklyValueUsd: Double {
        monthlyValueUsd / 4
    }

    public var fiveHourValueUsd: Double {
        weeklyValueUsd * Self.fiveHourShareOfWeekly
    }

    public func windowValueUsd(for kind: UsageHistoryKind) -> Double {
        switch kind {
        case .monthly: monthlyValueUsd
        case .weekly: weeklyValueUsd
        case .fiveHour: fiveHourValueUsd
        }
    }

    public func estimatedValueUsd(for kind: UsageHistoryKind, usedPercent: Double) -> Double {
        let clamped = min(100, max(0, usedPercent))
        return windowValueUsd(for: kind) * clamped / 100
    }

    public var valueMultiplier: Double {
        guard monthlyPriceUsd > 0 else { return 0 }
        return monthlyValueUsd / monthlyPriceUsd
    }

    public var title: String {
        monthlyPriceUsd > 0 ? "\(planLabel) · \(Self.formatUsd(monthlyPriceUsd))/month" : planLabel
    }

    public func summaryRows(for snapshot: UsageSnapshot?) -> [Row] {
        guard hasValue else {
            return [Row(label: "Est. included usage", value: "Unknown")]
        }
        var rows: [Row] = []
        let weeklyCycle = snapshot?.weekly != nil && snapshot?.monthly == nil
        if reported && weeklyCycle {
            rows.append(Row(label: "Included usage", value: Self.formatUsd(weeklyValueUsd) + "/week"))
        } else {
            rows.append(Row(label: reported ? "Included usage" : "Est. included usage",
                            value: (reported ? "" : "≈ ") + Self.formatUsd(monthlyValueUsd) + "/month"))
            if snapshot?.weekly != nil {
                rows.append(Row(label: "Weekly allowance", value: "≈ " + Self.formatUsd(weeklyValueUsd)))
            }
        }
        if snapshot?.fiveHour != nil {
            rows.append(Row(label: "5-hour allowance", value: "≈ " + Self.formatUsd(fiveHourValueUsd)))
        }
        if monthlyPriceUsd > 0 {
            rows.append(Row(label: "Vs. subscription price",
                            value: "≈ \(Int(valueMultiplier.rounded()))x the monthly cost"))
        }
        if let snapshot, let longWindow = snapshot.longWindow {
            let monthly = snapshot.longWindowIsMonthly
            let kind: UsageHistoryKind = monthly ? .monthly : .weekly
            rows.append(Row(label: "Value used this \(monthly ? "month" : "week")",
                            value: "≈ " + Self.formatUsd(estimatedValueUsd(for: kind, usedPercent: Double(longWindow.usedPercent)))))
            rows.append(Row(label: "\(monthly ? "Monthly" : "Weekly") value remaining",
                            value: "≈ " + Self.formatUsd(estimatedValueUsd(for: kind, usedPercent: Double(longWindow.remainingPercent)))))
        }
        if byModel.count > 1 {
            for estimate in byModel {
                rows.append(Row(label: "All on \(estimate.model)",
                                value: "≈ " + Self.formatUsd(estimate.monthlyValueUsd) + "/month"))
            }
        }
        return rows
    }

    public static func formatUsd(_ value: Double) -> String {
        let amount = max(0, value)
        if amount >= 10 {
            let formatter = NumberFormatter()
            formatter.numberStyle = .currency
            formatter.currencyCode = "USD"
            formatter.locale = Locale(identifier: "en_US")
            formatter.maximumFractionDigits = 0
            formatter.minimumFractionDigits = 0
            return formatter.string(from: NSNumber(value: amount.rounded())) ?? "$\(Int(amount.rounded()))"
        }
        return String(format: "$%.2f", amount)
    }
}
