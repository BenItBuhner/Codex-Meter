import CodexMeterCore
import Observation
import SwiftUI

/// State for the Grok Build tab. Independent from the Codex and Claude sessions: its own Keychain
/// item, cache file, and sign-out. Usage is fetched when the tab opens with data older than
/// five minutes or on an explicit refresh.
@MainActor
@Observable
final class GrokBuildUsageModel {
    enum Phase: Equatable {
        case signedOut
        case live
        case demo
    }

    var phase: Phase = .signedOut
    var usage: UsageSnapshot?
    var accountEmail = ""
    var visibleError: String?
    var isUsingCachedData = false
    var isRefreshing = false
    var isShowingSignIn = false

    // Sign-in sheet state.
    var login: GrokBuildLoginRequest?
    var authenticationError: String?
    var isWaitingForBrowser = false

    /// Called after a fresh reading is shown, with the one it replaced, for refill alerts.
    @ObservationIgnored var onUsageSaved: (@MainActor (UsageProvider, UsageSnapshot?, UsageSnapshot) -> Void)?
    /// Called when a live account is signed out, so its alerts and activity are forgotten.
    @ObservationIgnored var onSignedOut: (@MainActor () -> Void)?
    @ObservationIgnored private let refillHold = RefillHoldState()

    private let service: GrokBuildService
    @ObservationIgnored private var loadTask: Task<Void, Never>?
    @ObservationIgnored private var signInTask: Task<Void, Never>?
    @ObservationIgnored private var demoRefreshCount = 0

    init(service: GrokBuildService = GrokBuildService(), preview: Bool = false) {
        self.service = service
        if preview {
            loadTask = Task {}
            showDemo()
        }
    }

    var accountPlan: String {
        usage?.planType ?? ""
    }

    var isSignedIn: Bool {
        phase != .signedOut
    }

    /// Loads Keychain and cache state once, without touching the network.
    func loadIfNeeded() async {
        if let loadTask {
            await loadTask.value
            return
        }
        let task = Task { await self.loadSavedSession() }
        loadTask = task
        await task.value
    }

    private func loadSavedSession() async {
        guard phase != .demo else { return }
        guard let tokens = try? await service.currentTokens(), tokens.isUsable else {
            phase = .signedOut
            return
        }
        phase = .live
        accountEmail = tokens.email
        if let cached = await service.cachedSnapshot() {
            usage = cached.usage
            isUsingCachedData = cached.usage != nil
            if let error = cached.lastError, cached.usage == nil {
                visibleError = error
            }
        }
    }

    /// Another of this provider's accounts was switched in (or the shown one signed out and the
    /// next took its place): forget what's on screen and load that account from storage.
    func reloadAccount() async {
        guard phase != .demo else { return }
        refillHold.reset()
        usage = nil
        visibleError = nil
        isUsingCachedData = false
        accountEmail = ""
        phase = .signedOut
        loadTask = nil
        await loadIfNeeded()
        if phase == .live {
            ProviderWidgetPublisher.publish(.grokBuild, demo: false, usage: usage)
            await tabOpened()
        } else {
            ProviderWidgetPublisher.publishSignedOut(.grokBuild)
        }
    }

    /// Called whenever the Grok Build tab becomes visible.
    func tabOpened() async {
        await loadIfNeeded()
        switch phase {
        case .signedOut:
            return
        case .demo:
            if usage == nil { showDemo() }
        case .live:
            if usage == nil || usage?.isStale(at: .now, maxAge: GrokBuildService.staleAfter) == true {
                await refresh()
            }
        }
    }

    func refresh() async {
        guard !isRefreshing else { return }
        switch phase {
        case .signedOut:
            return
        case .demo:
            demoRefreshCount += 1
            showDemo()
            return
        case .live:
            break
        }
        isRefreshing = true
        defer { isRefreshing = false }
        DiagnosticLog.info("refresh", "cursor_usage_refresh_started")
        do {
            let snapshot = try await service.refreshUsage()
            let previous = usage
            if refillHold.shouldHold(previous: previous, current: snapshot, again: { [weak self] in
                await self?.refresh()
            }) {
                // Looks refilled early: keep the last reading until the second look.
                return
            }
            usage = snapshot
            ProviderWidgetPublisher.publish(.grokBuild, demo: false, usage: snapshot)
            onUsageSaved?(.grokBuild, previous, snapshot)
            visibleError = nil
            isUsingCachedData = false
            if let tokens = try? await service.currentTokens() {
                accountEmail = tokens.email
            }
            DiagnosticLog.info("refresh", "cursor_usage_refresh_succeeded", details: [
                "plan_window": snapshot.weekly != nil ? "weekly"
                    : snapshot.monthly != nil ? "monthly" : "none",
                "additional_limits": String(snapshot.additionalLimits.count)
            ])
        } catch is CancellationError {
            return
        } catch {
            DiagnosticLog.error("refresh", "cursor_usage_refresh_failed", error: error)
            visibleError = error.localizedDescription
            isUsingCachedData = usage != nil
            if (error as? GrokBuildServiceError) == .signedOut {
                clearState()
            }
        }
    }

    // MARK: Sign-in

    /// Starts a fresh login attempt, begins polling for its tokens, and returns the URL to open.
    func beginSignIn() -> URL {
        signInTask?.cancel()
        let request = GrokBuildLoginRequest.make()
        login = request
        authenticationError = nil
        isWaitingForBrowser = true
        DiagnosticLog.info("oauth", "cursor_login_opened")
        signInTask = Task { await self.waitForTokens(request) }
        return request.loginURL
    }

    private func waitForTokens(_ request: GrokBuildLoginRequest) async {
        do {
            let tokens = try await service.signIn(request: request)
            guard login == request else { return }
            DiagnosticLog.info("oauth", "cursor_signed_in")
            phase = .live
            accountEmail = tokens.email
            usage = nil
            visibleError = nil
            isUsingCachedData = false
            login = nil
            isWaitingForBrowser = false
            isShowingSignIn = false
            await refresh()
        } catch is CancellationError {
            return
        } catch {
            guard login == request else { return }
            DiagnosticLog.error("oauth", "cursor_sign_in_failed", error: error)
            authenticationError = error.localizedDescription
            isWaitingForBrowser = false
        }
    }

    func cancelSignIn() {
        signInTask?.cancel()
        signInTask = nil
        login = nil
        authenticationError = nil
        isWaitingForBrowser = false
    }

    func signOut() async {
        DiagnosticLog.info("process", "cursor_sign_out")
        await service.signOut()
        clearState()
        ProviderWidgetPublisher.publishSignedOut(.grokBuild)
    }

    // MARK: Demo

    /// Mirrors the Codex demo: local data only, never contacts Grok Build.
    func enterDemo() {
        demoRefreshCount = 0
        showDemo()
    }

    /// Leaving the Codex demo also leaves the Grok Build demo, then restores any real session.
    func leaveDemo() async {
        guard phase == .demo else { return }
        clearState()
        loadTask = nil
        await loadIfNeeded()
        if phase == .live {
            ProviderWidgetPublisher.publish(.grokBuild, demo: false, usage: usage)
        } else {
            ProviderWidgetPublisher.publishSignedOut(.grokBuild)
        }
    }

    private func showDemo() {
        phase = .demo
        accountEmail = "demo@local"
        visibleError = nil
        isUsingCachedData = false
        usage = Self.demoSnapshot(at: .now, refreshCount: demoRefreshCount)
        ProviderWidgetPublisher.publish(.grokBuild, demo: true, usage: usage)
    }

    private func clearState() {
        cancelSignIn()
        refillHold.reset()
        if phase == .live { onSignedOut?() }
        phase = .signedOut
        usage = nil
        accountEmail = ""
        visibleError = nil
        isUsingCachedData = false
    }

    /// A current Grok Build plan: one included pool that refreshes weekly, plus additional usage.
    static func demoSnapshot(at now: Date, refreshCount: Int = 0) -> UsageSnapshot {
        let cycle: Int64 = 7 * 24 * 60 * 60
        let reset = now.addingTimeInterval(4 * 24 * 60 * 60 + 4 * 60 * 60)
        func window(_ percent: Int) -> UsageWindow {
            UsageWindow(usedPercent: percent, windowSeconds: cycle, resetAt: reset)
        }
        return UsageSnapshot(
            planType: "Pro (Demo)",
            allowed: true,
            limitReached: false,
            fiveHour: nil,
            weekly: window(min(100, 58 + refreshCount)),
            monthly: nil,
            additionalLimits: [
                UsageLimit(
                    id: GrokBuildUsageParser.limitIDPrefix + "on_demand",
                    name: "Additional usage ($4.20 of $20)",
                    primary: window(21),
                    secondary: nil
                )
            ],
            includedValueUsd: 50,
            fetchedAt: now
        )
    }
}
