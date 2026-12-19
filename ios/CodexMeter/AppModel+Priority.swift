import CodexMeterCore
import Foundation

extension AppModel {
    static let priorityTag = "priority"

    func usageSnapshot(for provider: UsageProvider) -> UsageSnapshot? {
        switch provider {
        case .codex: mode == .signedOut ? nil : usage
        case .claudeCode: claude.phase == .signedOut ? nil : claude.usage
        case .grokBuild: grokBuild.phase == .signedOut ? nil : grokBuild.usage
        default: addedProviders[provider].flatMap { $0.phase == .signedOut ? nil : $0.usage }
        }
    }

    var priorityProviders: [UsageProvider] {
        providerOrder.filter { enabledProviders.contains($0) || isSignedIn($0) }
    }

    var hasPriorityContent: Bool {
        mode == .demo || priorityProviders.contains { isSignedIn($0) || usageSnapshot(for: $0) != nil }
    }

    private var modelInsightProviders: [UsageProvider] {
        priorityProviders.filter { isSignedIn($0) }
    }

    func priorityReport(now: Date = .now) -> PriorityReport {
        let inputs = priorityProviders.map { provider in
            PriorityInput(provider: provider, usage: usageSnapshot(for: provider),
                          credits: priorityCredits(for: provider),
                          savedResets: provider == .claudeCode && claude.phase != .signedOut ? claude.savedResets : nil,
                          status: providerStatuses[provider])
        }
        let demo = mode == .demo
        let newModels = demo
            ? Self.demoNewModels(now: now)
            : ModelDiscovery.items(modelDiscoveryState, signedIn: modelInsightProviders, now: now)
        let events = demo ? Self.demoEvents(now: now) : providerEvents
        let report = PriorityReport.build(
            inputs,
            events: events,
            slowdowns: settings.slowdownWarningsEnabled ? modelSlowdowns : [],
            newModels: newModels.filter { !dismissedDemoKeys.contains($0.dismissKey ?? "") },
            meters: settings.priorityMeters,
            order: settings.prioritySectionOrder,
            hidden: settings.priorityHidden,
            now: now,
            sensitivity: settings.usagePaceEnabled ? settings.usagePaceSensitivity : .off
        )
        guard !dismissedDemoKeys.isEmpty else { return report }
        return report.without(dismissedDemoKeys)
    }

    func setPriorityLayout(order: [PrioritySectionKey], hidden: Set<PrioritySectionKey>) {
        var next = settings
        next.priorityOrder = order.map(\.rawValue)
        next.priorityHiddenSections = PrioritySectionKey.allCases.filter { hidden.contains($0) }.map(\.rawValue)
        save(settings: next)
    }

    /// The meters Priority can pin: what each signed-in provider reports, pinned ones first.
    func priorityMeterChoices() -> [PriorityMeters.Choice] {
        let inputs = priorityProviders.filter { isSignedIn($0) || mode == .demo }
            .map { PriorityInput(provider: $0, usage: usageSnapshot(for: $0)) }
        return PriorityMeters.choices(inputs, saved: settings.priorityMeters)
    }

    func setPriorityPinnedCarousel(_ on: Bool) {
        var next = settings
        next.priorityPinnedCarousel = on
        save(settings: next)
    }

    func setPriorityMeters(_ ids: [String]) {
        var next = settings
        next.priorityMeters = PriorityMeters.sanitized(ids)
        save(settings: next)
    }

    func refreshModelInsights() async {
        if mode == .demo {
            modelSlowdowns = Self.demoSlowdowns()
            return
        }
        guard !isUITestingOrPreview else { return }
        let providers = modelInsightProviders
        let store = ModelInsightsStore.shared
        modelDiscoveryState = await store.discoveryState()
        if settings.slowdownWarningsEnabled {
            modelSlowdowns = await store.slowdowns(providers: providers)
        }
        guard providers.contains(where: { ModelDiscovery.maker(for: $0) != nil }) else { return }
        let confirmed = await store.refreshDiscoveryIfDue()
        modelDiscoveryState = await store.discoveryState()
        if settings.notificationsEnabled, settings.notifyNewModels {
            for alert in ModelDiscovery.alerts(confirmed, signedIn: providers) {
                await notificationCoordinator.notifyNewModel(title: alert.title, body: alert.body, identifier: alert.id)
            }
        }
        if settings.slowdownWarningsEnabled {
            await store.refreshSpeedIfDue(providers: providers)
            modelSlowdowns = await store.slowdowns(providers: providers)
        } else {
            modelSlowdowns = []
        }
    }

    func refreshAllForPriority() async {
        await refreshForWatch(includingDisabled: true)
        await refreshProviderStatus()
        await refreshModelInsights()
    }

    var isUITestingOrPreview: Bool {
        ProcessInfo.processInfo.arguments.contains { $0.hasPrefix("-ui-testing") } || isPreview
    }

    static func demoNewModels(now: Date) -> [PriorityItem] {
        [PriorityItem(provider: .claudeCode, title: "Claude Sonnet 6 (Demo)", detail: "For Claude",
                      at: now.addingTimeInterval(-6 * 3_600), dismissKey: ModelDiscovery.dismissPrefix + "demo-sonnet-6")]
    }

    static func demoEvents(now: Date) -> [ProviderEvents.Event] {
        [ProviderEvents.Event(kind: ProviderEvents.surpriseRefillKind, provider: UsageProvider.grokBuild.rawValue, line: "Monthly refilled early",
                              title: "Grok Build: Monthly refilled early",
                              detail: "Your monthly limit is full again before its reset.",
                              at: now.addingTimeInterval(-32 * 60)),
         ProviderEvents.Event(kind: ProviderEvents.newResetsKind, provider: UsageProvider.claudeCode.rawValue,
                              line: "1 Full reset added", title: "Claude: 1 Full reset added",
                              detail: "You now have 2 saved resets.", at: now.addingTimeInterval(-3 * 3_600))]
    }

    static func demoSlowdowns() -> [PriorityItem] {
        [PriorityItem(provider: .codex, title: "GPT-6.1 Sol is running slower than usual",
                      detail: "31 tokens/s, usually 74 (OpenRouter, via OpenAI, last 30 minutes; public figures, not your subscription)")]
    }

    private func priorityCredits(for provider: UsageProvider) -> ResetCreditsSnapshot? {
        switch provider {
        case .codex: mode != .signedOut ? credits : nil
        case .claudeCode: claude.savedResets?.resetCreditsSnapshot(at: .now)
        default: nil
        }
    }

    func liveUsageState(now: Date = .now) -> LiveUsageState? {
        LiveUsage.pick(priorityProviders.map { PriorityInput(provider: $0, usage: usageSnapshot(for: $0)) },
                       now: now, sensitivity: settings.usagePaceSensitivity)
    }

    func syncLiveActivity() async {
        #if os(iOS)
        guard !isUITestingOrPreview else { return }
        await LiveActivityController.shared.sync(liveUsageState(), settings: settings)
        #endif
    }
}
