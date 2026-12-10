import CodexMeterCore
import SwiftUI

extension AppModel {
    var canRefreshSelectedProvider: Bool {
        switch selectedProvider {
        case .codex: mode != .signedOut
        case .claudeCode: claude.phase != .signedOut
        case .grokBuild: grokBuild.phase != .signedOut
        default: addedProviders[selectedProvider].map { $0.phase != .signedOut } ?? false
        }
    }

    var isRefreshingSelectedProvider: Bool {
        switch selectedProvider {
        case .codex: isRefreshing
        case .claudeCode: claude.isRefreshing
        case .grokBuild: grokBuild.isRefreshing
        default: addedProviders[selectedProvider]?.isRefreshing ?? false
        }
    }

    func refreshSelectedProvider() async {
        guard canRefreshSelectedProvider else { return }
        switch selectedProvider {
        case .codex: await refresh()
        case .claudeCode: await claude.refresh()
        case .grokBuild: await grokBuild.refresh()
        default: await addedProviders[selectedProvider]?.refresh()
        }
    }

    func selectAdjacentProvider(offset: Int) {
        let providers = enabledProviders
        guard providers.count > 1,
              let index = providers.firstIndex(of: selectedProvider) else { return }
        let next = (index + offset % providers.count + providers.count) % providers.count
        select(provider: providers[next])
    }
}

struct CodexMeterCommands: Commands {
    let model: AppModel

    var body: some Commands {
        CommandGroup(replacing: .appSettings) {
            Button("Settings…") {
                model.isShowingSettings = true
            }
            .keyboardShortcut(",", modifiers: .command)
        }

        CommandMenu("Usage") {
            UsageMenuItems(model: model)
        }
    }
}

private struct UsageMenuItems: View {
    let model: AppModel

    var body: some View {
        Button("Refresh") {
            Task { await model.refreshSelectedProvider() }
        }
        .keyboardShortcut("r", modifiers: .command)
        .disabled(!model.canRefreshSelectedProvider || model.isRefreshingSelectedProvider)

        Divider()

        ForEach(Array(model.enabledProviders.prefix(9).enumerated()), id: \.element) { index, provider in
            Button(provider.displayName) {
                model.select(provider: provider)
            }
            .keyboardShortcut(KeyEquivalent(Character(String(index + 1))), modifiers: .command)
        }

        if model.enabledProviders.count > 1 {
            Divider()
            Button("Next Provider") {
                model.selectAdjacentProvider(offset: 1)
            }
            .keyboardShortcut("]", modifiers: [.command, .shift])
            Button("Previous Provider") {
                model.selectAdjacentProvider(offset: -1)
            }
            .keyboardShortcut("[", modifiers: [.command, .shift])
        }
    }
}
