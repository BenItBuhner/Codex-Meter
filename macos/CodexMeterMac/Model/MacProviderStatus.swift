import CodexMeterCore
import Foundation

/// One usage window as the menu bar and sidebar show it.
struct MacMeter: Identifiable, Equatable {
    let id: String
    let title: String
    let window: UsageWindow

    var remainingPercent: Int { window.remainingPercent }
}

/// What the Mac-only surfaces (sidebar rows, menu bar label and panel) need to know about one
/// provider. The dashboards themselves are the shared iOS views.
struct MacProviderStatus: Equatable {
    let provider: UsageProvider
    let isSignedIn: Bool
    let isDemo: Bool
    let isRefreshing: Bool
    let plan: String
    let email: String
    let error: String?
    let snapshot: UsageSnapshot?

    /// 5-hour, then weekly or monthly, in the order the dashboards show them.
    var meters: [MacMeter] {
        guard let snapshot else { return [] }
        var meters: [MacMeter] = []
        if let window = snapshot.fiveHour {
            meters.append(MacMeter(id: "five-hour", title: "5-hour", window: window))
        }
        if let window = snapshot.weekly {
            meters.append(MacMeter(id: "weekly", title: "Weekly", window: window))
        }
        if let window = snapshot.monthly {
            meters.append(MacMeter(id: "monthly", title: "Monthly", window: window))
        }
        return meters
    }

    /// The meter closest to running out: what the menu bar shows.
    var tightestMeter: MacMeter? {
        meters.min { $0.remainingPercent < $1.remainingPercent }
    }

    var hasData: Bool { snapshot != nil }

    /// "62% left · 5-hour", "Not signed in", or "Waiting for data".
    var summary: String {
        if let meter = tightestMeter {
            return "\(meter.remainingPercent)% left · \(meter.title)"
        }
        if !isSignedIn && !isDemo {
            return "Not signed in"
        }
        if let error {
            return error
        }
        return isRefreshing ? "Refreshing…" : "Waiting for data"
    }
}

/// Remaining-allowance thresholds shared by the menu bar ring and meter tints.
enum MacMeterLevel: Equatable {
    case healthy
    case low
    case critical

    init(remainingPercent: Int) {
        switch remainingPercent {
        case ..<10: self = .critical
        case ..<25: self = .low
        default: self = .healthy
        }
    }
}

extension AppModel {
    /// Status for any provider. Written without an exhaustive `switch` so providers added to
    /// `UsageProvider` later still compile here; they show as signed out until wired up.
    func macStatus(for provider: UsageProvider) -> MacProviderStatus {
        if provider == .codex {
            return MacProviderStatus(
                provider: provider,
                isSignedIn: mode == .live,
                isDemo: mode == .demo,
                isRefreshing: isRefreshing,
                plan: accountPlan.isEmpty ? (usage.map { UsageFormat.planLabel($0.planType) } ?? "") : accountPlan,
                email: accountEmail,
                error: visibleError,
                snapshot: mode == .signedOut ? nil : usage
            )
        }
        if provider == .claudeCode {
            return MacProviderStatus(
                provider: provider,
                isSignedIn: claude.phase == .live,
                isDemo: claude.phase == .demo,
                isRefreshing: claude.isRefreshing,
                plan: claude.accountPlan,
                email: claude.accountEmail,
                error: claude.visibleError,
                snapshot: claude.phase == .signedOut ? nil : claude.usage
            )
        }
        if provider == .grokBuild {
            return MacProviderStatus(
                provider: provider,
                isSignedIn: grokBuild.phase == .live,
                isDemo: grokBuild.phase == .demo,
                isRefreshing: grokBuild.isRefreshing,
                plan: grokBuild.accountPlan,
                email: grokBuild.accountEmail,
                error: grokBuild.visibleError,
                snapshot: grokBuild.phase == .signedOut ? nil : grokBuild.usage
            )
        }
        if let added = addedProviders[provider] {
            // Copilot, Grok, Kimi and the rest: their tab's own model, as on iOS. Before this the
            // Mac showed them as signed out with no usage in the sidebar and the menu bar.
            return MacProviderStatus(
                provider: provider,
                isSignedIn: added.phase == .live,
                isDemo: added.phase == .demo,
                isRefreshing: added.isRefreshing,
                plan: added.accountPlan,
                email: added.accountEmail,
                error: added.visibleError,
                snapshot: added.phase == .signedOut ? nil : added.usage
            )
        }
        return MacProviderStatus(
            provider: provider,
            isSignedIn: isSignedIn(provider),
            isDemo: false,
            isRefreshing: false,
            plan: accountPlan(for: provider),
            email: accountEmail(for: provider),
            error: nil,
            snapshot: nil
        )
    }

    /// Whether a provider has an account (or demo data) here, so Settings lists it.
    func macIsConnected(_ provider: UsageProvider) -> Bool {
        let status = macStatus(for: provider)
        return status.isSignedIn || status.isDemo
    }

    /// Providers with an account or demo data, for Settings lists and pickers.
    var macConnectedProviders: Set<UsageProvider> {
        Set(UsageProvider.allCases.filter(macIsConnected))
    }

    /// Refreshes one provider the way its dashboard's Refresh button does.
    func macRefresh(_ provider: UsageProvider) async {
        if provider == .codex {
            await refresh()
        } else if provider == .claudeCode {
            await claude.refresh()
        } else if provider == .grokBuild {
            await grokBuild.refresh()
        } else if let added = addedProviders[provider] {
            await added.refresh()
        }
    }

    /// Refreshes every enabled provider that has an account or demo data.
    func macRefreshAll() async {
        for provider in enabledProviders where macStatus(for: provider).isSignedIn || macStatus(for: provider).isDemo {
            await macRefresh(provider)
        }
    }

    /// Opening the menu bar panel counts as opening each tab: every provider but Codex re-checks
    /// only when its data is older than five minutes, as on iOS.
    func macPanelOpened() async {
        await startIfNeeded()
        for provider in enabledProviders {
            if provider == .claudeCode {
                await claude.tabOpened()
            } else if provider == .grokBuild {
                await grokBuild.tabOpened()
            } else if let added = addedProviders[provider] {
                await added.tabOpened()
            }
        }
    }

    /// Starts a provider's sign-in in the main window.
    func macBeginSignIn(_ provider: UsageProvider) {
        select(provider: provider)
        if provider == .codex {
            isShowingSignIn = true
        } else if provider == .claudeCode {
            claude.isShowingSignIn = true
        } else if provider == .grokBuild {
            grokBuild.isShowingSignIn = true
        }
    }

    var macIsRefreshingAny: Bool {
        enabledProviders.contains { macStatus(for: $0).isRefreshing }
    }
}
