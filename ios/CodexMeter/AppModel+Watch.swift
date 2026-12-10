import CodexMeterCore
import Foundation

extension AppModel {
    var watchProviders: [WatchProviderSummary] {
        let hiddenButSignedIn = providerOrder.filter {
            !enabledProviders.contains($0) && isSignedIn($0)
        }
        return (enabledProviders + hiddenButSignedIn).map { provider in
            switch provider {
            case .codex:
                WatchProviderSummary(id: provider.rawValue, name: provider.displayName,
                                     signedIn: mode != .signedOut, usage: usage,
                                     lastError: visibleError)
            case .claudeCode:
                WatchProviderSummary(id: provider.rawValue, name: provider.displayName,
                                     signedIn: claude.phase != .signedOut, usage: claude.usage,
                                     lastError: claude.visibleError)
            case .grokBuild:
                WatchProviderSummary(id: provider.rawValue, name: provider.displayName,
                                     signedIn: grokBuild.phase != .signedOut, usage: grokBuild.usage,
                                     lastError: grokBuild.visibleError)
            default:
                WatchProviderSummary(id: provider.rawValue, name: provider.displayName,
                                     signedIn: (addedProviders[provider]?.phase ?? .signedOut) != .signedOut,
                                     usage: addedProviders[provider]?.usage,
                                     lastError: addedProviders[provider]?.visibleError)
            }
        }
    }

    func refreshForWatch() async {
        await refresh()
        if isSignedIn(.claudeCode) { await claude.tabOpened() }
        if isSignedIn(.grokBuild) { await grokBuild.tabOpened() }
        for (provider, model) in addedProviders where isSignedIn(provider) {
            await model.tabOpened()
        }
    }
}
