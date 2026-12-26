import CodexMeterCore
import SwiftUI

struct PriorityView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.openURL) private var openURL
    @State private var isEditing = false
    @State private var isPickingMeters = false

    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { context in
            let report = model.priorityReport(now: context.date)
            ScrollView {
                LazyVStack(alignment: .leading, spacing: AppChrome.sectionSpacing) {
                    if model.mode == .demo {
                        StatusBanner(message: "Demo data — no network requests", systemImage: "sparkles", tint: .blue)
                    }
                    #if os(macOS)
                    MacPriorityUpdateCard()
                    #endif
                    ForEach(report.sections) { section in
                        if section.key == .meters {
                            if model.settings.priorityPinnedCarousel && section.items.count > 1 {
                                PinnedShelf(items: section.items) { isPickingMeters = true }
                            } else {
                                PriorityMeterCards(runs: PriorityMeters.runs(section.items))
                            }
                        } else {
                            PrioritySectionCard(section: section, note: note(for: section)) { item in
                                open(item)
                            } dismiss: { items in
                                withAnimation(.snappy) { model.dismissPriorityItems(items) }
                            }
                        }
                    }
                    if report.isEmpty {
                        emptyCard(report)
                    }
                }
                .frame(maxWidth: AppChrome.readingMaxWidth)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, horizontalSizeClass == .regular ? 28 : 16)
                .padding(.vertical, 18)
                .animation(.snappy, value: report.sections.map(\.id))
            }
            .dashboardColumnsFromWidth()
            .sheet(isPresented: $isEditing) {
                PriorityEditSheet(sizes: report.sizes)
            }
            .sheet(isPresented: $isPickingMeters) {
                NavigationStack {
                    PriorityMetersPicker()
                        .toolbar {
                            ToolbarItem(placement: .confirmationAction) {
                                Button("Done") { isPickingMeters = false }
                            }
                        }
                }
                #if os(macOS)
                .frame(minWidth: 460, idealWidth: 520, minHeight: 540, idealHeight: 620)
                #endif
            }
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Priority")
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button("Edit") {
                    isEditing = true
                }
                .accessibilityIdentifier("priority-edit")
                Button {
                    Task { await model.refreshAllForPriority() }
                } label: {
                    Label("Refresh", systemImage: "arrow.clockwise")
                }
                Button {
                    model.isShowingSettings = true
                } label: {
                    Label("Settings", systemImage: "gearshape")
                }
            }
        }
        .refreshable {
            await model.refreshAllForPriority()
        }
        .task {
            await model.startIfNeeded()
            await model.refreshProviderStatus()
        }
        #if os(macOS)
        .onAppear { MacUpdater.shared.priorityOnScreen = true }
        .onDisappear { MacUpdater.shared.priorityOnScreen = false }
        #endif
    }

    private func note(for section: PrioritySection) -> String? {
        switch section.key {
        case .models: ModelDiscovery.note(section.items)
        case .alerts where model.settings.slowdownWarningsEnabled && section.items.contains { $0.link == nil }:
            "Slowdowns use public OpenRouter figures for each maker's newest models, not the speed of your own subscription."
        default: nil
        }
    }

    private func open(_ item: PriorityItem) {
        if let link = item.link {
            openURL(link)
        } else {
            model.select(provider: item.provider)
        }
    }

    private func emptyCard(_ report: PriorityReport) -> some View {
        Label(report.emptyLine, systemImage: report.filtered ? "eye.slash" : "checkmark.seal")
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .padding(AppChrome.cardPadding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .cardSurface()
            .accessibilityIdentifier("priority-empty")
    }
}

extension PrioritySectionKey {
    var systemImage: String {
        switch self {
        case .meters: "pin"
        case .burn: "flame.fill"
        case .alerts: "exclamationmark.triangle"
        case .news: "bell.badge"
        case .watch: "gauge.with.dots.needle.33percent"
        case .usedUp: "hourglass.bottomhalf.filled"
        case .ready: "arrow.counterclockwise.circle"
        case .comingUp: "calendar.badge.clock"
        case .models: "sparkles"
        }
    }

    var tint: Color {
        switch self {
        case .meters: .accentColor
        case .burn: .green
        case .alerts, .watch: .orange
        case .usedUp: .red
        case .news, .comingUp: .blue
        case .ready: .green
        case .models: .purple
        }
    }

    var accessibilityID: String {
        switch self {
        case .meters: "priority-meters"
        case .burn: "priority-burn"
        case .alerts: "priority-alerts"
        case .news: "priority-news"
        case .watch: "priority-watch"
        case .usedUp: "priority-used-up"
        case .ready: "priority-ready"
        case .comingUp: "priority-coming-up"
        case .models: "priority-new-models"
        }
    }
}

private struct PrioritySectionCard: View {
    let section: PrioritySection
    let note: String?
    let open: (PriorityItem) -> Void
    let dismiss: ([PriorityItem]) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                Label(section.title, systemImage: section.key.systemImage)
                    .font(.headline.bold())
                    .foregroundStyle(section.key.tint)
                    .textCase(nil)
                    .accessibilityAddTraits(.isHeader)
                Spacer(minLength: 8)
                if section.offersDismissAll {
                    Button("Dismiss all") {
                        dismiss(section.items.filter(\.isDismissible))
                    }
                    .font(.subheadline)
                    .buttonStyle(.borderless)
                    .accessibilityIdentifier(section.key.accessibilityID + "-dismiss-all")
                }
            }
            ForEach(section.items) { item in
                PriorityRow(item: item, open: { open(item) }, dismiss: item.isDismissible ? { dismiss([item]) } : nil)
                    .transition(.asymmetric(insertion: .opacity, removal: .move(edge: .leading).combined(with: .opacity)))
            }
            if let note {
                Text(note)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(AppChrome.cardPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardSurface()
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(section.key.accessibilityID)
    }
}

/// Pinned meters as full cards down the page: one Pinned header, then the cards each provider's own page draws.
private struct PriorityMeterCards: View {
    @Environment(AppModel.self) private var model
    let runs: [PriorityMeters.Run]

    private struct Cell: Identifiable {
        let id: String
        let key: String
        var limitWindow: AdditionalLimitWindow?
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(PriorityMeters.title)
                .font(.headline.bold())
                .foregroundStyle(.primary)
                .padding(.horizontal, 4)
                .accessibilityAddTraits(.isHeader)
            ForEach(runs) { run in
                if let usage = model.usageSnapshot(for: run.provider) {
                    DashboardCardGrid(items: cells(run, usage)) { cell in
                        Button {
                            model.select(provider: run.provider)
                        } label: {
                            card(cell, provider: run.provider, usage: usage)
                        }
                        .buttonStyle(.plain)
                        .accessibilityHint("Opens \(run.provider.displayName)")
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(PrioritySectionKey.meters.accessibilityID)
    }

    /// A limit with two windows is two cards, as on the provider's page.
    private func cells(_ run: PriorityMeters.Run, _ usage: UsageSnapshot) -> [Cell] {
        run.keys.flatMap { key -> [Cell] in
            guard run.provider != .grokBuild, let limit = PriorityMeters.limit(usage, key: key) else {
                return [Cell(id: key, key: key)]
            }
            return AdditionalLimitWindow.windows(of: limit, keyPrefix: key).map {
                Cell(id: $0.id, key: key, limitWindow: $0)
            }
        }
    }

    @ViewBuilder
    private func card(_ cell: Cell, provider: UsageProvider, usage: UsageSnapshot) -> some View {
        if let window = cell.limitWindow {
            AdditionalLimitCard(window: window, fetchedAt: usage.fetchedAt)
        } else if provider == .codex, let window = PriorityMeters.windows(usage, key: cell.key).first {
            CodexMeterCard(key: cell.key, window: window)
        } else {
            ProviderMeterCard(provider: provider, usage: usage, key: cell.key)
        }
    }
}

/// Pinned meters as Apple Music's shelf: a bold header with a chevron, then narrow tiles in a row that
/// scrolls sideways past the page's edges and settles on a tile.
private struct PinnedShelf: View {
    @Environment(AppModel.self) private var model
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    let items: [PriorityItem]
    let openPicker: () -> Void

    private var edge: CGFloat { horizontalSizeClass == .regular ? 28 : 16 }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Button(action: openPicker) {
                HStack(spacing: 4) {
                    Text(PriorityMeters.title)
                        .font(.title2.bold())
                    Image(systemName: "chevron.forward")
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
                .foregroundStyle(.primary)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(.isHeader)
            .accessibilityHint("Choose pinned meters")
            .accessibilityIdentifier("priority-pinned-header")
            ScrollView(.horizontal) {
                HStack(alignment: .top, spacing: 12) {
                    ForEach(items) { item in
                        Button {
                            model.select(provider: item.provider)
                        } label: {
                            PinnedTile(item: item)
                        }
                        .buttonStyle(.plain)
                        .containerRelativeFrame(.horizontal) { width, _ in
                            min(200, max(150, (width - 2 * edge - 12) / 2.3))
                        }
                    }
                }
                .scrollTargetLayout()
                #if os(macOS)
                .padding(.bottom, 14)
                #endif
            }
            .scrollIndicators(.hidden)
            .scrollTargetBehavior(.viewAligned)
            .contentMargins(.horizontal, edge, for: .scrollContent)
            .padding(.horizontal, -edge)
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(PrioritySectionKey.meters.accessibilityID)
    }
}

/// One shelf tile: the provider, the limit, what is left, a bar, and when it resets or that it is in surplus.
private struct PinnedTile: View {
    let item: PriorityItem

    private var parts: (provider: String, meter: String) {
        guard let range = item.title.range(of: " · ") else { return (item.title, "") }
        return (String(item.title[..<range.lowerBound]), String(item.title[range.upperBound...]))
    }

    private var left: Int { item.remainingPercent ?? 0 }

    private var note: String {
        if let surplus = item.surplus { return BurnAll.label + " · " + BurnAll.unusedText(surplus) }
        guard let dot = item.detail.range(of: " · ") else { return item.detail }
        return String(item.detail[dot.upperBound...])
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                ProviderMark(provider: item.provider)
                    .frame(width: 20, height: 20)
                Text(parts.provider)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)
            }
            Text(parts.meter)
                .font(.footnote)
                .foregroundStyle(.secondary)
                .lineLimit(1)
            Spacer(minLength: 4)
            HStack(alignment: .firstTextBaseline, spacing: 3) {
                Text("\(left)%")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                    .monospacedDigit()
                Text("left")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            ProgressView(value: Double(left), total: 100)
                .tint(item.surplus != nil ? .green : left <= 10 ? .red : left <= 25 ? .orange : .accentColor)
            Label {
                Text(note).lineLimit(1)
            } icon: {
                if item.surplus != nil { Image(systemName: "flame.fill") }
            }
            .labelStyle(.titleAndIcon)
            .font(.caption.weight(item.surplus != nil ? .semibold : .regular))
            .foregroundStyle(item.surplus != nil ? AnyShapeStyle(.green) : AnyShapeStyle(.secondary))
        }
        .padding(14)
        .frame(maxWidth: .infinity, minHeight: 168, alignment: .leading)
        .cardSurface()
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint("Opens \(item.provider.displayName)")
    }
}

private struct PriorityRow: View {
    let item: PriorityItem
    let open: () -> Void
    let dismiss: (() -> Void)?
    @State private var dragOffset: CGFloat = 0

    var body: some View {
        Button(action: open) {
            HStack(alignment: .top, spacing: 12) {
                ProviderMark(provider: item.provider)
                    .frame(width: 22, height: 22)
                    .foregroundStyle(.primary)
                    .padding(.top, 1)
                VStack(alignment: .leading, spacing: 4) {
                    if let eyebrow = item.eyebrow {
                        Text(eyebrow)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                    }
                    Text(item.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                    if !item.detail.isEmpty {
                        Text(item.detail)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                    if let left = item.remainingPercent, left > 0 {
                        ProgressView(value: Double(left), total: 100)
                            .tint(item.surplus != nil ? .green
                                  : left <= 10 ? .red : left <= 25 ? .orange : .accentColor)
                            .accessibilityHidden(true)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if item.link != nil {
                    Image(systemName: "arrow.up.right.square")
                        .font(.footnote)
                        .foregroundStyle(.tertiary)
                        .accessibilityHidden(true)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .offset(x: dragOffset)
        .simultaneousGesture(swipeToDismiss, including: dismiss == nil ? .none : .all)
        .contextMenu {
            if let dismiss {
                Button("Dismiss", systemImage: "xmark", action: dismiss)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityHint(item.link != nil ? "Opens the official status page" : "Opens \(item.provider.displayName)")
        .accessibilityActions {
            if let dismiss {
                Button("Dismiss", action: dismiss)
            }
        }
    }

    private var swipeToDismiss: some Gesture {
        DragGesture(minimumDistance: 24)
            .onChanged { value in
                guard abs(value.translation.width) > abs(value.translation.height) else { return }
                dragOffset = min(0, value.translation.width)
            }
            .onEnded { value in
                if value.translation.width < -120 || value.predictedEndTranslation.width < -220 {
                    withAnimation(.snappy) { dragOffset = -600 }
                    dismiss?()
                } else {
                    withAnimation(.snappy) { dragOffset = 0 }
                }
            }
    }
}

struct PriorityEditSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let sizes: [PrioritySectionKey: Int]
    @State private var order: [PrioritySectionKey] = []
    @State private var hidden: Set<PrioritySectionKey> = []

    static let header = "Choose what Priority shows, and drag the handles to change the order."
    static let footer = "A section shows only while it has something in it."

    static func countLine(_ count: Int) -> String {
        switch count {
        case 0: "Nothing right now"
        case 1: "1 item now"
        default: "\(count) items now"
        }
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(order) { key in
                        Toggle(isOn: binding(key)) {
                            Label {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(key.label)
                                    Text(Self.countLine(sizes[key] ?? 0))
                                        .font(.footnote)
                                        .foregroundStyle(.secondary)
                                }
                            } icon: {
                                Image(systemName: key.systemImage)
                                    .foregroundStyle(key.tint)
                            }
                        }
                        .accessibilityIdentifier("priority-edit-" + key.rawValue)
                    }
                    .onMove { from, to in
                        order.move(fromOffsets: from, toOffset: to)
                        save()
                    }
                } header: {
                    Text(Self.header).textCase(nil)
                } footer: {
                    Text(Self.footer)
                }
                Section {
                    NavigationLink {
                        PriorityMetersPicker()
                    } label: {
                        Label(PriorityMeters.addLabel, systemImage: "plus.circle")
                    }
                    .accessibilityIdentifier("priority-add-meter")
                }
                Section {
                    Button("Reset to default order") {
                        order = PrioritySectionKey.allCases
                        hidden = []
                        save()
                    }
                    .disabled(order == PrioritySectionKey.allCases && hidden.isEmpty)
                }
            }
            #if os(iOS)
            .environment(\.editMode, .constant(.active))
            #endif
            .navigationTitle("Edit Priority")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                        .accessibilityIdentifier("priority-edit-done")
                }
            }
        }
        .onAppear {
            order = model.settings.prioritySectionOrder
            hidden = model.settings.priorityHidden
        }
    }

    private func binding(_ key: PrioritySectionKey) -> Binding<Bool> {
        Binding {
            !hidden.contains(key)
        } set: { shown in
            if shown { hidden.remove(key) } else { hidden.insert(key) }
            save()
        }
    }

    private func save() {
        model.setPriorityLayout(order: order, hidden: hidden)
    }
}

/// The meters Priority can show: a switch pins one, and pinned meters drag into order.
struct PriorityMetersPicker: View {
    @Environment(AppModel.self) private var model
    @State private var choices: [PriorityMeters.Choice] = []

    var body: some View {
        List {
            Section {
                Toggle(PriorityMeters.carouselLabel, isOn: Binding {
                    model.settings.priorityPinnedCarousel
                } set: {
                    model.setPriorityPinnedCarousel($0)
                })
                .accessibilityIdentifier("priority-pinned-carousel")
            } footer: {
                Text(PriorityMeters.carouselFooter)
            }
            Section {
                ForEach(choices) { choice in
                    Toggle(isOn: binding(choice.id)) {
                        Label {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(choice.title)
                                Text(choice.summary)
                                    .font(.footnote)
                                    .foregroundStyle(.secondary)
                            }
                        } icon: {
                            ProviderMark(provider: choice.provider)
                                .frame(width: 22, height: 22)
                        }
                    }
                    .accessibilityIdentifier("priority-meter-" + choice.id)
                }
                .onMove { from, to in
                    choices.move(fromOffsets: from, toOffset: to)
                    model.setPriorityMeters(PriorityMeters.reorder(model.settings.priorityMeters,
                                                                   shownOrder: choices.map(\.id)))
                }
            } header: {
                Text(PriorityMeters.pickerIntro).textCase(nil)
            } footer: {
                if choices.isEmpty {
                    Text(PriorityMeters.noMetersLine)
                }
            }
        }
        #if os(iOS)
        .environment(\.editMode, .constant(.active))
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .navigationTitle(PriorityMeters.title)
        .onAppear {
            choices = model.priorityMeterChoices()
        }
    }

    private func binding(_ id: String) -> Binding<Bool> {
        Binding {
            model.settings.priorityMeters.contains(id)
        } set: { pinned in
            let saved = PriorityMeters.setPinned(model.settings.priorityMeters, id: id, pinned: pinned)
            model.setPriorityMeters(PriorityMeters.reorder(saved, shownOrder: choices.map(\.id)))
        }
    }
}
