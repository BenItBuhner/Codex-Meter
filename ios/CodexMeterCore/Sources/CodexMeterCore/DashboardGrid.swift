import Foundation

public enum DashboardGrid {
    public static let twoColumnMinWidth: Double = 600
    public static let threeColumnMinWidth: Double = 980
    public static let contentMaxWidth: Double = 1_240

    public static func columns(forWidth width: Double, accessibilityText: Bool = false) -> Int {
        guard width.isFinite, width >= twoColumnMinWidth else { return 1 }
        if accessibilityText { return width >= threeColumnMinWidth ? 2 : 1 }
        return width >= threeColumnMinWidth ? 3 : 2
    }

    public static func rows(isWide: [Bool], columns: Int) -> [[Int]] {
        let columns = max(1, columns)
        var result: [[Int]] = []
        var current: [Int] = []
        for (index, wide) in isWide.enumerated() {
            if wide || columns == 1 {
                if !current.isEmpty {
                    result.append(current)
                    current = []
                }
                result.append([index])
                continue
            }
            current.append(index)
            if current.count == columns {
                result.append(current)
                current = []
            }
        }
        if !current.isEmpty {
            result.append(current)
        }
        return result
    }
}
