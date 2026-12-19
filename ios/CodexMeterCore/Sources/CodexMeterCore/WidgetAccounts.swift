import Foundation

public enum WidgetAccounts {
    public static let sameAsApp = ""
    public static let all = "all"
    public static let active = "active"

    public static func memberID(backend: String, accountKey: String) -> String {
        "\(backend)|\(accountKey)"
    }

    public static func choice(_ stored: String?, family: String?) -> String {
        guard let family, let map = decode(stored) else { return sameAsApp }
        return map[family] ?? sameAsApp
    }

    public static func with(_ stored: String?, family: String, choice: String?) -> String {
        var map = decode(stored) ?? [:]
        if let choice, !choice.isEmpty {
            map[family] = choice
        } else {
            map[family] = nil
        }
        guard !map.isEmpty,
              let data = try? JSONSerialization.data(withJSONObject: map, options: [.sortedKeys]) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    public static func resolve(_ choice: String?, memberIDs: [String]?, appShowsAll: Bool) -> String {
        guard let memberIDs, memberIDs.count >= 2 else { return active }
        if choice == all { return all }
        if let choice, !choice.isEmpty, memberIDs.contains(choice) { return choice }
        return appShowsAll ? all : active
    }

    public static func offersChoice(_ memberIDs: [String]?) -> Bool {
        (memberIDs?.count ?? 0) >= 2
    }

    private static func decode(_ stored: String?) -> [String: String]? {
        guard let stored, !stored.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let object = try? JSONSerialization.jsonObject(with: Data(stored.utf8)) as? [String: Any] else {
            return nil
        }
        return object.compactMapValues { $0 as? String }
    }
}

public struct SharedWidgetAccounts: Codable, Sendable, Equatable {
    public static let currentVersion = 1
    public static let fileName = "widget-accounts.json"

    public struct Account: Codable, Sendable, Equatable {
        public let id: String
        public let backend: String
        public let label: String
        public let kind: String
        public let active: Bool
        public let needsSignIn: Bool
        public let usage: UsageSnapshot?

        public init(id: String, backend: String, label: String, kind: String, active: Bool,
                    needsSignIn: Bool, usage: UsageSnapshot?) {
            self.id = id
            self.backend = backend
            self.label = label
            self.kind = kind
            self.active = active
            self.needsSignIn = needsSignIn
            self.usage = usage
        }

        public var title: String {
            kind.isEmpty ? label : "\(label) · \(kind)"
        }
    }

    public struct Family: Codable, Sendable, Equatable {
        public let id: String
        public let name: String
        public let shown: String
        public let appShowsAll: Bool
        public let accounts: [Account]

        public init(id: String, name: String, shown: String, appShowsAll: Bool, accounts: [Account]) {
            self.id = id
            self.name = name
            self.shown = shown
            self.appShowsAll = appShowsAll
            self.accounts = accounts
        }
    }

    public let version: Int
    public let grokLogo: String
    public let families: [Family]

    public init(grokLogo: String = ProviderFamily.logoGrokBuild, families: [Family] = []) {
        self.version = Self.currentVersion
        self.grokLogo = ProviderFamily.logo(grokLogo)
        self.families = families
    }

    public func family(of provider: UsageProvider) -> Family? {
        let id = ProviderFamily.id(provider)
        return families.first { $0.id == id }
    }

    public func shownMember(of provider: UsageProvider) -> UsageProvider {
        guard let shown = family(of: provider).flatMap({ UsageProvider(rawValue: $0.shown) }),
              ProviderFamily.same(shown, provider) else { return provider }
        return shown
    }

    public func offersChoice(_ provider: UsageProvider) -> Bool {
        (family(of: provider)?.accounts.count ?? 0) >= 2
    }

    public func usage(for provider: UsageProvider, choice: String?, now: Date) -> UsageSnapshot? {
        guard let family = family(of: provider), family.accounts.count >= 2 else { return nil }
        let resolved = WidgetAccounts.resolve(choice, memberIDs: family.accounts.map(\.id),
                                              appShowsAll: family.appShowsAll)
        let followsApp = choice != WidgetAccounts.all && (resolved == WidgetAccounts.all || resolved == WidgetAccounts.active)
        if followsApp, family.shown != provider.rawValue { return nil }
        if resolved == WidgetAccounts.all {
            let members = family.accounts.map {
                PooledUsage.Member(id: $0.id, label: $0.label, kind: $0.kind, snapshot: $0.usage,
                                   needsSignIn: $0.needsSignIn)
            }
            return PooledUsage.pool(members, now: now).snapshot
        }
        if resolved == WidgetAccounts.active { return nil }
        return family.accounts.first { $0.id == resolved }?.usage
    }
}
