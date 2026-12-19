import CodexMeterCore
import SwiftUI

struct DashboardEditView: View {
    var provider: UsageProvider = .codex
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var items: [DashboardEditItem] = []
    @State private var editMode: EditMode = .active

    var body: some View {
        List {
            Section {
                ForEach(items) { item in
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(item.title)
                                .foregroundStyle(
                                    model.settings.isDashboardSectionVisible(item.key, for: provider)
                                        ? .primary : .secondary
                                )
                            Text(item.summary)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer(minLength: 8)
                        Toggle(
                            "Show \(item.title)",
                            isOn: visibilityBinding(for: item.key)
                        )
                        .labelsHidden()
                    }
                    .accessibilityElement(children: .contain)
                }
                .onMove(perform: move)
            } header: {
                Text("\(provider.displayName) cards")
            } footer: {
                #if !os(macOS)
                Text(arrangeNote)
                #endif
            }

            Section {
                #if os(macOS)
                Label(arrangeNote, systemImage: "hand.draw")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                #endif
                Label(infoNote, systemImage: "info.circle")
                .font(.footnote)
                .foregroundStyle(.secondary)
            }
        }
        .environment(\.editMode, $editMode)
        .navigationTitle("Edit dashboard")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button("Done") { dismiss() }
            }
        }
        .task {
            rebuildItems()
        }
    }

    private var arrangeNote: String {
        if provider == .codex {
            return "Drag the handles to arrange cards and use the switches to hide cards you do not need. Model-specific limits appear automatically when OpenAI reports them."
        }
        return "Drag the handles to arrange your \(provider.displayName) cards and use the switches to hide cards you do not need. Each provider keeps its own layout."
    }

    private var infoNote: String {
        if provider == .codex {
            return "Changes save immediately. Usage-credit and reset-credit cards still hide automatically when their inventory is empty or unknown, and the monthly credit limit appears only for accounts under workspace spend controls. Usage history stays off the dashboard until OpenAI reports a usage window."
        }
        return "Changes save immediately. Cards appear only while \(provider.vendorName) reports data for them, and new ones show up here automatically."
    }

    private func visibilityBinding(for key: String) -> Binding<Bool> {
        Binding(
            get: { model.settings.isDashboardSectionVisible(key, for: provider) },
            set: { visible in
                var settings = model.settings
                settings.setDashboardSectionVisible(key, visible: visible, for: provider)
                model.save(settings: settings)
            }
        )
    }

    private func move(from source: IndexSet, to destination: Int) {
        items.move(fromOffsets: source, toOffset: destination)
        var settings = model.settings
        settings.setDashboardOrder(items.map(\.key), for: provider)
        model.save(settings: settings)
    }

    private func rebuildItems() {
        guard provider == .codex else {
            rebuildProviderItems()
            return
        }
        let limits = model.usage?.additionalLimits ?? []
        var availableItems: [String: DashboardEditItem] = [
            DashboardSections.fiveHour: DashboardEditItem(
                key: DashboardSections.fiveHour,
                title: "5-hour limit",
                summary: "Rolling 5-hour ChatGPT window"
            ),
            DashboardSections.weekly: DashboardEditItem(
                key: DashboardSections.weekly,
                title: "Weekly limit",
                summary: "Rolling 7-day ChatGPT window"
            ),
            DashboardSections.monthly: DashboardEditItem(
                key: DashboardSections.monthly,
                title: "Monthly limit",
                summary: "Free-tier ~30-day ChatGPT window"
            ),
            DashboardSections.usageCredits: DashboardEditItem(
                key: DashboardSections.usageCredits,
                title: "Usage-credit balance",
                summary: "Hidden automatically at a zero or negative balance"
            ),
            DashboardSections.spendControl: DashboardEditItem(
                key: DashboardSections.spendControl,
                title: "Monthly credit limit",
                summary: "Workspace spend limit · shown only when OpenAI reports one"
            ),
            DashboardSections.usageHistory: DashboardEditItem(
                key: DashboardSections.usageHistory,
                title: "Usage history",
                summary: "Local burn charts for your usage windows"
            ),
            DashboardSections.resetCredits: DashboardEditItem(
                key: DashboardSections.resetCredits,
                title: "Reset credits",
                summary: "Hidden automatically when none are available"
            )
        ]
        for limit in limits {
            let key = DashboardSections.limitKey(limit)
            availableItems[key] = DashboardEditItem(
                key: key,
                title: limit.displayName,
                summary: "Model-specific limit · detected automatically"
            )
        }
        let defaults = DashboardSections.defaultOrder(additionalLimits: limits)
        items = DashboardSections.resolveOrder(
            saved: model.settings.dashboardOrder,
            available: defaults
        ).compactMap { availableItems[$0] }
    }
}

extension DashboardEditView {
    private func rebuildProviderItems() {
        let usage: UsageSnapshot? = switch provider {
        case .codex: model.usage
        case .claudeCode: model.claude.usage
        case .grokBuild: model.grokBuild.usage
        default: model.addedProviders[provider]?.usage
        }
        let available = DashboardSections.providerSections(
            snapshot: usage,
            emptyDefaults: provider.usualDashboardSections,
            includeHistory: false,
            includeValue: provider == .claudeCode || provider == .grokBuild,
            includeResets: provider == .claudeCode,
            includeFreeLimit: provider.hasFreeLimit
        )
        let limits = usage?.additionalLimits ?? []
        let isGrokBuild = provider == .grokBuild
        let name = provider.displayName
        items = DashboardSections.resolveOrder(
            saved: model.settings.savedDashboardOrder(for: provider),
            available: available
        ).map { (key: String) -> DashboardEditItem in
            switch key {
            case DashboardSections.fiveHour:
                DashboardEditItem(key: key, title: "5-hour limit", summary: "Rolling 5-hour \(name) window")
            case DashboardSections.weekly:
                if isGrokBuild {
                    DashboardEditItem(key: key, title: "Weekly limit", summary: "Your plan's included usage, refreshed weekly")
                } else {
                    DashboardEditItem(key: key, title: "Weekly limit", summary: "Rolling 7-day \(name) window")
                }
            case DashboardSections.monthly:
                if isGrokBuild {
                    DashboardEditItem(key: key, title: "Monthly limit", summary: "Your plan's included usage for the billing month")
                } else {
                    DashboardEditItem(key: key, title: "Monthly limit", summary: "Monthly \(name) window")
                }
            case DashboardSections.valueEstimates:
                DashboardEditItem(key: key, title: "Estimated value",
                                  summary: isGrokBuild ? "Grok Build's figure for the usage your plan includes"
                                      : "What your plan's usage would cost at API prices")
            case DashboardSections.resetCredits:
                DashboardEditItem(key: key, title: "Reset credits",
                                  summary: "Saved resets, shown only when Anthropic reports them")
            case DashboardSections.freeLimit:
                DashboardEditItem(key: key, title: OpenCodeFree.cardTitle, summary: OpenCodeFree.editSummary)
            default:
                DashboardEditItem(
                    key: key,
                    title: limits.first(where: { DashboardSections.limitKey($0) == key }).map(Self.limitTitle)
                        ?? "Additional limit",
                    summary: "Reported by \(provider.vendorName) for your plan"
                )
            }
        }
    }
}

extension DashboardEditView {
    static func limitTitle(_ limit: UsageLimit) -> String {
        guard let window = limit.primary, limit.secondary == nil else { return limit.displayName }
        let cadence = ProviderEvents.cadenceLabel(window)
        return limit.displayName.localizedCaseInsensitiveContains(cadence)
            ? limit.displayName : "\(limit.displayName) · \(cadence)"
    }
}

private struct DashboardEditItem: Identifiable {
    let key: String
    let title: String
    let summary: String

    var id: String { key }
}
