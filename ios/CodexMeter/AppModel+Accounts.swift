import CodexMeterCore
import Foundation

extension AppModel {
    func observeAccountChanges() {
        guard accountsObserver == nil else { return }
        accountsObserver = NotificationCenter.default.addObserver(
            forName: .providerAccountsChanged, object: nil, queue: .main
        ) { [weak self] note in
            let id = note.object as? String
            MainActor.assumeIsolated {
                self?.accountsRevision += 1
                self?.reloadFamilyAccountsSoon(id)
            }
        }
    }

    func isDemo(_ provider: UsageProvider) -> Bool {
        switch provider {
        case .codex: mode == .demo
        case .claudeCode: claude.phase == .demo
        case .grokBuild: grokBuild.phase == .demo
        default: addedProviders[provider]?.phase == .demo
        }
    }

    func demoSupportsAccounts(_ provider: UsageProvider) -> Bool { provider == .claudeCode }

    func accounts(for provider: UsageProvider) async -> [ProviderAccountInfo] {
        if isDemo(provider) { return demoAccountList(provider) }
        return await ProviderAccountSlots.shared.accounts(provider)
    }

    func switchAccount(_ provider: UsageProvider, to key: String) async {
        DiagnosticLog.info("user", "account_switched", details: ["provider": provider.rawValue])
        if isDemo(provider) {
            demoActiveAccount[provider] = key
            if provider == .claudeCode { claude.demoShowsWork = key == "work" }
            accountsRevision += 1
            await reloadFamilyAccounts(provider)
            return
        }
        guard await ProviderAccountSlots.shared.switchTo(provider, key: key) else { return }
        await reloadAccount(provider)
    }

    func signOut(provider: UsageProvider, account: ProviderAccountInfo) async {
        if isDemo(provider) {
            var keys = demoAccountList(provider).map(\.key)
            keys.removeAll { $0 == account.key }
            if keys.isEmpty {
                await signOut(provider: provider)
            } else {
                demoAccounts[provider] = keys
                if account.active { await switchAccount(provider, to: keys[0]) }
            }
            accountsRevision += 1
            return
        }
        let slots = ProviderAccountSlots.shared
        guard !account.parked else {
            await slots.removeParked(provider, key: account.key)
            return
        }
        await signOut(provider: provider)
        if await slots.promoteNext(provider, removing: account.key) {
            await reloadAccount(provider)
            setProvider(provider, enabled: true)
        }
        accountsRevision += 1
    }

    @discardableResult
    func addAccount(to provider: UsageProvider) -> Bool {
        DiagnosticLog.info("user", "add_another_account_opened", details: ["provider": provider.rawValue])
        guard isDemo(provider) else { return true }
        guard demoSupportsAccounts(provider) else { return false }
        var keys = demoAccountList(provider).map(\.key)
        if !keys.contains("work") { keys.append("work") }
        demoAccounts[provider] = keys
        Task { await switchAccount(provider, to: "work") }
        return false
    }

    func reloadAccount(_ provider: UsageProvider) async {
        switch provider {
        case .codex: await reloadCodexAccount()
        case .claudeCode: await claude.reloadAccount()
        case .grokBuild: await grokBuild.reloadAccount()
        default: await addedProviders[provider]?.reloadAccount()
        }
        accountsRevision += 1
    }

    private func demoAccountList(_ provider: UsageProvider) -> [ProviderAccountInfo] {
        let keys = demoAccounts[provider] ?? ["personal"]
        let active = demoActiveAccount[provider].flatMap { keys.contains($0) ? $0 : nil } ?? keys[0]
        return keys.map { key in
            if key == "work" {
                return ProviderAccountInfo(key: key, label: ClaudeUsageModel.demoWorkEmail, plan: "Team (Demo)",
                                           active: key == active, provider: provider,
                                           usage: provider == .claudeCode ? ClaudeUsageModel.demoWorkSnapshot(at: .now) : nil)
            }
            let plan = provider == .claudeCode ? "Max (Demo)" : accountPlan(for: provider)
            let usage = provider == .claudeCode ? ClaudeUsageModel.demoSnapshot(at: .now) : usageSnapshot(for: provider)
            return ProviderAccountInfo(key: key, label: "demo@local", plan: plan, active: key == active,
                                       provider: provider, usage: usage)
        }
    }
}
