import CodexMeterCore
import Foundation

nonisolated enum ParkedAccountFetch {
    private static let session = HTTPClientSupport.session()
    private static let claudeSession = ClaudeCodeService.makeSession()
    static let scratchWidgetFileName = "parked-widget-scratch.json"

    static let live: ProviderAccountSlots.ParkedFetch = { provider, tokenStore, cacheURL in
        let cache = AppCacheStore(fileURL: cacheURL)
        switch provider {
        case .codex:
            let scratch = WidgetSnapshotCache(
                fileURL: cacheURL.deletingLastPathComponent().appendingPathComponent(scratchWidgetFileName))
            _ = try await LiveCodexService(tokenStore: tokenStore, session: session, appCache: cache,
                                           widgetCache: scratch).refresh()
        case .claudeCode:
            _ = try await ClaudeCodeService(tokenStore: tokenStore, session: claudeSession, cache: cache)
                .refreshUsage()
        case .grokBuild:
            _ = try await GrokBuildService(tokenStore: tokenStore, session: session, cache: cache).refreshUsage()
        default:
            guard let service = ProviderUsageService(provider: provider, tokenStore: tokenStore, session: session,
                                                     cache: cache) else { return }
            _ = try await service.refreshUsage()
        }
    }

    static func needsSignIn(_ error: any Error) -> Bool {
        if let error = error as? ProviderClientError {
            switch error {
            case .signedOut, .unauthorized: return true
            case .message: return false
            }
        }
        if let error = error as? CodexServiceError {
            switch error {
            case .signedOut: return true
            case let .http(status, _): return status == 401
            default: return false
            }
        }
        if let error = error as? ClaudeServiceError {
            return error == .signedOut || error == .message(ClaudeCodeService.rejectedSignInMessage)
        }
        if let error = error as? GrokBuildServiceError {
            return error == .signedOut || error == .message(GrokBuildService.rejectedSignInMessage)
                || error == .message(GrokBuildService.expiredSignInMessage)
        }
        return false
    }
}
