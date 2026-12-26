import CodexMeterCore
import Foundation
import Observation
import WidgetKit

@MainActor
@Observable
final class ProviderLogoStore {
    static let shared = ProviderLogoStore()
    var grokLogo = ProviderFamily.logoGrokBuild
}

extension Notification.Name {
    nonisolated static let providerAccountUsageChanged = Notification.Name("codex-meter.provider-account-usage-changed")
}

extension AppModel {
    nonisolated static let familyShownKeyPrefix = "codex-meter.family-shown-v1."
    nonisolated static let familyViewKeyPrefix = "codex-meter.family-view-v1."
    nonisolated static let grokLogoKey = "codex-meter.grok-logo-v1"
    nonisolated static let familyViewAllValue = "all"
    static let allAccountsTitle = "All"
    static let allAccountsHeading = "All accounts"
    static let allAccountsEmpty = "Refresh to load usage for your accounts."

    private static var mergedFamilyIDs: [String] {
        var ids: [String] = []
        for provider in UsageProvider.allCases where !ids.contains(ProviderFamily.id(provider)) {
            ids.append(ProviderFamily.id(provider))
        }
        return ids
    }

    static func loadFamilyPreferences(_ defaults: UserDefaults) -> (shown: [String: String], all: Set<String>, grokLogo: String) {
        var shown: [String: String] = [:]
        var all: Set<String> = []
        for id in mergedFamilyIDs {
            if let saved = defaults.string(forKey: familyShownKeyPrefix + id) { shown[id] = saved }
            if defaults.string(forKey: familyViewKeyPrefix + id) == familyViewAllValue { all.insert(id) }
        }
        return (shown, all, ProviderFamily.logo(defaults.string(forKey: grokLogoKey)))
    }

    func resetFamilyPreferences() {
        for id in Self.mergedFamilyIDs {
            defaults.removeObject(forKey: Self.familyShownKeyPrefix + id)
            defaults.removeObject(forKey: Self.familyViewKeyPrefix + id)
        }
        defaults.removeObject(forKey: Self.grokLogoKey)
        familyShown = [:]
        familyViewAll = []
        grokLogo = ProviderFamily.logoGrokBuild
        ProviderLogoStore.shared.grokLogo = grokLogo
    }

    // MARK: One row per family

    var enabledProviders: [UsageProvider] {
        ProviderFamily.shown(storedEnabledProviders, member: shownMember(of:))
    }

    var providerOrder: [UsageProvider] {
        ProviderFamily.shown(storedProviderOrder, member: shownMember(of:))
    }

    var selectedProvider: UsageProvider {
        shownMember(of: selectedBackend)
    }

    func isEnabled(_ provider: UsageProvider) -> Bool {
        ProviderFamily.containsFamily(storedEnabledProviders, provider)
    }

    func isOnlyEnabled(_ provider: UsageProvider) -> Bool {
        enabledProviders.count == 1 && isEnabled(provider)
    }

    func isFamilySignedIn(_ provider: UsageProvider) -> Bool {
        ProviderFamily.family(provider).contains { isSignedIn($0) }
    }

    func isConnected(_ provider: UsageProvider) -> Bool {
        isSignedIn(provider) || isDemo(provider)
    }

    func shownMember(of provider: UsageProvider) -> UsageProvider {
        guard ProviderFamily.isMerged(provider) else { return provider }
        return ProviderFamily.shownMember(
            provider,
            saved: familyShown[ProviderFamily.id(provider)],
            signedIn: ProviderFamily.family(provider).filter { isConnected($0) },
            order: storedProviderOrder
        )
    }

    func setShownMember(_ member: UsageProvider) {
        guard ProviderFamily.isMerged(member) else { return }
        let id = ProviderFamily.id(member)
        familyShown[id] = member.rawValue
        defaults.set(member.rawValue, forKey: Self.familyShownKeyPrefix + id)
        if ProviderFamily.same(member, selectedBackend), selectedBackend != member {
            selectedBackend = member
            defaults.set(member.rawValue, forKey: Self.providerDefaultsKey)
        }
        accountsRevision += 1
    }

    func setGrokLogo(_ logo: String) {
        let value = ProviderFamily.logo(logo)
        guard value != grokLogo else { return }
        grokLogo = value
        ProviderLogoStore.shared.grokLogo = value
        defaults.set(value, forKey: Self.grokLogoKey)
        publishWidgetAccounts()
    }

    // MARK: Accounts of a family

    func accountBackends(_ provider: UsageProvider) -> [UsageProvider] {
        let kinds = ProviderCatalog.signInKinds(provider)
        return kinds.isEmpty ? [provider] : kinds
    }

    func familyAccountList(for provider: UsageProvider) async -> [ProviderAccountInfo] {
        let backends = accountBackends(provider)
        let shown = backends.count > 1 ? shownMember(of: provider) : provider
        var result: [ProviderAccountInfo] = []
        for backend in backends {
            for account in await accounts(for: backend) {
                result.append(account.shown(as: backend, kind: backends.count > 1 ? backend.backendName : "",
                                            active: account.active && backend == shown))
            }
        }
        return result
    }

    func cachedFamilyAccounts(_ provider: UsageProvider) -> [ProviderAccountInfo] {
        familyAccounts[ProviderFamily.id(provider)] ?? []
    }

    @discardableResult
    func reloadFamilyAccounts(_ provider: UsageProvider) async -> [ProviderAccountInfo] {
        let list = await familyAccountList(for: provider)
        let id = ProviderFamily.id(provider)
        if familyAccounts[id] != list { familyAccounts[id] = list }
        return list
    }

    func reloadFamilyAccounts() async {
        for provider in ProviderFamily.shown(UsageProvider.allCases, member: ProviderFamily.primary)
        where provider.hasMeters {
            await reloadFamilyAccounts(provider)
        }
        publishWidgetAccounts()
    }

    func offersAllAccounts(_ provider: UsageProvider) -> Bool {
        cachedFamilyAccounts(provider).count >= 2
    }

    func showsAllAccounts(_ provider: UsageProvider) -> Bool {
        familyViewAll.contains(ProviderFamily.id(provider)) && offersAllAccounts(provider)
    }

    func setAllAccounts(_ provider: UsageProvider, all: Bool) {
        let id = ProviderFamily.id(provider)
        guard familyViewAll.contains(id) != all else { return }
        if all {
            familyViewAll.insert(id)
            defaults.set(Self.familyViewAllValue, forKey: Self.familyViewKeyPrefix + id)
            DiagnosticLog.info("user", "account_all_picked", details: ["provider": provider.rawValue])
        } else {
            familyViewAll.remove(id)
            defaults.removeObject(forKey: Self.familyViewKeyPrefix + id)
        }
        publishWidgetAccounts()
    }

    func pooledUsage(for provider: UsageProvider, now: Date = .now) -> PooledUsage.Pool {
        PooledUsage.pool(cachedFamilyAccounts(provider).map(\.pooledMember), now: now)
    }

    func visiblePooledMeters(_ provider: UsageProvider, pool: PooledUsage.Pool) -> [PooledUsage.Meter] {
        var available: [String] = []
        for meter in pool.meters where !available.contains(meter.sectionKey)
            && settings.isDashboardSectionVisible(meter.sectionKey, for: provider) {
            available.append(meter.sectionKey)
        }
        return DashboardSections.resolveOrder(saved: settings.savedDashboardOrder(for: provider), available: available)
            .flatMap { key in pool.meters.filter { $0.sectionKey == key } }
    }

    func showAccount(_ account: ProviderAccountInfo, in provider: UsageProvider) async {
        setAllAccounts(provider, all: false)
        let backend = account.provider
        if isDemo(backend) {
            if !account.active { await switchAccount(backend, to: account.key) }
        } else if account.parked {
            await switchAccount(backend, to: account.key)
        }
        if ProviderFamily.isMerged(backend) {
            setShownMember(backend)
        }
        await reloadFamilyAccounts(provider)
        publishWidgetAccounts()
    }

    func showPooledAccount(_ memberID: String, in provider: UsageProvider) async {
        guard let account = cachedFamilyAccounts(provider).first(where: { $0.id == memberID }) else { return }
        await showAccount(account, in: provider)
    }

    // MARK: Keeping every account fresh

    func observeAccountUsageChanges() {
        guard accountUsageObserver == nil else { return }
        accountUsageObserver = NotificationCenter.default.addObserver(
            forName: .providerAccountUsageChanged, object: nil, queue: .main
        ) { [weak self] note in
            let id = note.object as? String
            MainActor.assumeIsolated { self?.accountUsageChanged(id) }
        }
    }

    private func accountUsageChanged(_ id: String?) {
        accountUsageRevision += 1
        reloadFamilyAccountsSoon(id)
    }

    func reloadFamilyAccountsSoon(_ id: String?) {
        Task { [weak self] in
            guard let self else { return }
            if let provider = id.flatMap(UsageProvider.init(rawValue:)) {
                await self.reloadFamilyAccounts(ProviderFamily.primary(provider))
                self.publishWidgetAccounts()
            } else {
                await self.reloadFamilyAccounts()
            }
        }
    }

    func requestParkedRefresh(_ provider: UsageProvider) {
        guard !isUITestingOrPreview, !isDemo(provider) else { return }
        Task { await ProviderAccountSlots.shared.refreshParked(provider) }
    }

    // MARK: Widgets

    func widgetAccountsPayload() -> SharedWidgetAccounts {
        var families: [SharedWidgetAccounts.Family] = []
        for provider in ProviderFamily.shown(UsageProvider.allCases, member: ProviderFamily.primary) {
            let accounts = cachedFamilyAccounts(provider)
            guard accounts.count >= 2 || ProviderFamily.isMerged(provider) else { continue }
            families.append(SharedWidgetAccounts.Family(
                id: ProviderFamily.id(provider),
                name: provider.displayName,
                shown: shownMember(of: provider).rawValue,
                appShowsAll: showsAllAccounts(provider),
                accounts: accounts.count >= 2 ? accounts.map {
                    SharedWidgetAccounts.Account(id: $0.id, backend: $0.provider.rawValue, label: $0.label,
                                                 kind: $0.kind, active: $0.active, needsSignIn: $0.needsSignIn,
                                                 usage: $0.usage)
                } : []
            ))
        }
        return SharedWidgetAccounts(grokLogo: grokLogo, families: families)
    }

    func publishWidgetAccounts() {
        guard !isPreview else { return }
        let payload = widgetAccountsPayload()
        Task {
            if await WidgetAccountsCache.shared.save(payload) {
                WidgetCenter.shared.reloadAllTimelines()
            }
        }
    }
}

actor WidgetAccountsCache {
    static let shared = WidgetAccountsCache()

    private let fileURL: URL?
    private var last: SharedWidgetAccounts?

    init(fileURL: URL? = FileManager.default
        .containerURL(forSecurityApplicationGroupIdentifier: WidgetSnapshotCache.appGroupIdentifier)?
        .appendingPathComponent(SharedWidgetAccounts.fileName)) {
        self.fileURL = fileURL
    }

    func save(_ payload: SharedWidgetAccounts) -> Bool {
        guard let fileURL, payload != last else { return false }
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.sortedKeys]
        guard let data = try? encoder.encode(payload),
              (try? data.write(to: fileURL, options: [.atomic])) != nil else { return false }
        last = payload
        return true
    }

    func load() -> SharedWidgetAccounts? {
        guard let fileURL, let data = try? Data(contentsOf: fileURL) else { return nil }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try? decoder.decode(SharedWidgetAccounts.self, from: data)
    }
}
