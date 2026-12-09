import Foundation

public enum HistorySections {
    public static let guide = "guide"
    public static let windowList = "window_list"
    public static let insightPace = "insight_pace"
    public static let insightExhaustion = "insight_exhaustion"
    public static let insightAverage = "insight_average"
    public static let insightPeak = "insight_peak"
    public static let valueEstimates = "value_estimates"

    public static let all = [
        guide,
        windowList,
        insightPace,
        insightExhaustion,
        insightAverage,
        insightPeak,
        valueEstimates
    ]

    public static func defaultVisible(_ key: String) -> Bool {
        key != guide
    }

    public static func label(_ key: String) -> String {
        switch key {
        case guide: "How to read the charts"
        case windowList: "Previous window list"
        case insightPace: "Pace vs. typical"
        case insightExhaustion: "Projected exhaustion"
        case insightAverage: "Average completed window"
        case insightPeak: "Peak burn rate"
        case valueEstimates: "Value estimates ($)"
        default: key
        }
    }

    public static func isVisible(_ overridesCSV: String?, key: String) -> Bool {
        defaultVisible(key) != parseCSV(overridesCSV).contains(key)
    }

    public static func setVisible(_ overridesCSV: String?, key: String, visible: Bool) -> String {
        let key = key.trimmingCharacters(in: .whitespacesAndNewlines)
        var keys = deduplicating(parseCSV(overridesCSV))
        guard !key.isEmpty else {
            return serialize(keys)
        }
        if visible == defaultVisible(key) {
            keys.removeAll { $0 == key }
        } else if !keys.contains(key) {
            keys.append(key)
        }
        return serialize(keys)
    }

    public static func parseCSV(_ csv: String?) -> [String] {
        guard let csv else { return [] }
        return csv.split(separator: ",")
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
