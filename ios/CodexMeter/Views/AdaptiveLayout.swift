import CodexMeterCore
import SwiftUI

private struct DashboardColumnsKey: EnvironmentKey {
    static let defaultValue = 1
}

extension EnvironmentValues {
    var dashboardColumns: Int {
        get { self[DashboardColumnsKey.self] }
        set { self[DashboardColumnsKey.self] = newValue }
    }
}

extension View {
    func dashboardColumnsFromWidth() -> some View {
        modifier(DashboardColumnsReader())
    }
}

private struct DashboardColumnsReader: ViewModifier {
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @State private var width: CGFloat = 0

    func body(content: Content) -> some View {
        content
            .environment(
                \.dashboardColumns,
                DashboardGrid.columns(
                    forWidth: Double(width),
                    accessibilityText: dynamicTypeSize.isAccessibilitySize
                )
            )
            .onGeometryChange(for: CGFloat.self) { proxy in
                proxy.size.width
            } action: { newWidth in
                width = newWidth
            }
    }
}

struct DashboardCardGrid<Item: Identifiable, Cell: View>: View {
    @Environment(\.dashboardColumns) private var columns

    let items: [Item]
    var isWide: (Item) -> Bool = { _ in false }
    @ViewBuilder let cell: (Item) -> Cell

    private struct Row: Identifiable {
        let indexes: [Int]
        let id: [Item.ID]
    }

    private var rows: [Row] {
        DashboardGrid.rows(isWide: items.map(isWide), columns: columns).map { indexes in
            Row(indexes: indexes, id: indexes.map { items[$0].id })
        }
    }

    var body: some View {
        let rows = self.rows
        let hasFullRow = rows.contains { $0.indexes.count == columns }
        VStack(spacing: AppChrome.sectionSpacing) {
            ForEach(rows) { row in
                HStack(alignment: .top, spacing: AppChrome.sectionSpacing) {
                    ForEach(row.indexes, id: \.self) { index in
                        cell(items[index])
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                    }
                    if hasFullRow, columns > 1, row.indexes.count < columns,
                       let first = row.indexes.first, !isWide(items[first]) {
                        ForEach(row.indexes.count..<columns, id: \.self) { _ in
                            Color.clear
                                .frame(maxWidth: .infinity, maxHeight: 0)
                                .accessibilityHidden(true)
                        }
                    }
                }
                .fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}

struct AdditionalLimitWindow: Identifiable {
    let limit: UsageLimit
    let window: UsageWindow
    let accent: Color
    let id: String

    static func windows(of limit: UsageLimit, keyPrefix: String? = nil) -> [AdditionalLimitWindow] {
        let key = keyPrefix ?? DashboardSections.limitKey(limit)
        var result: [AdditionalLimitWindow] = []
        if let primary = limit.primary {
            result.append(AdditionalLimitWindow(limit: limit, window: primary, accent: .teal, id: key + "#primary"))
        }
        if let secondary = limit.secondary {
            result.append(AdditionalLimitWindow(limit: limit, window: secondary, accent: .purple, id: key + "#secondary"))
        }
        return result
    }
}

extension View {
    func pointerHighlight(cornerRadius: CGFloat = 10) -> some View {
#if os(iOS)
        contentShape(.hoverEffect, RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .hoverEffect(.highlight)
#else
        self
#endif
    }
}
