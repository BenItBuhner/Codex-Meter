import Foundation

public struct DesktopAppMapping: Codable, Equatable, Sendable {
    public var app: String
    public var providerID: String

    public init(app: String, providerID: String) {
        self.app = app
        self.providerID = providerID
    }
}

public struct DesktopAppRule: Equatable, Identifiable, Sendable {
    public let app: String
    public let provider: UsageProvider
    public let isOn: Bool
    public let isBuiltIn: Bool
    public let originalProvider: UsageProvider?

    public var id: String { key }
    public var key: String { DesktopAppList.key(app) }
}

public struct DesktopAppList: Codable, Equatable, Sendable {
    public var added: [DesktopAppMapping] = []
    public var off: [String] = []
    public var removed: [String] = []

    public init() {}

    public static let defaults: [DesktopAppMapping] = [
        .init(app: "ChatGPT", providerID: UsageProvider.codex.rawValue),
        .init(app: "Codex", providerID: UsageProvider.codex.rawValue),
        .init(app: "Claude", providerID: UsageProvider.claudeCode.rawValue),
        .init(app: "Grok Build", providerID: UsageProvider.grokBuild.rawValue),
        .init(app: "Cursor", providerID: UsageProvider.grokBuild.rawValue),
        .init(app: "Windsurf", providerID: UsageProvider.windsurf.rawValue),
        .init(app: "Kiro", providerID: UsageProvider.kiro.rawValue),
        .init(app: "Antigravity", providerID: UsageProvider.antigravity.rawValue),
        .init(app: "Warp", providerID: UsageProvider.warp.rawValue),
        .init(app: "Grok", providerID: UsageProvider.grok.rawValue),
        .init(app: "Grok Bot", providerID: UsageProvider.grok.rawValue),
        .init(app: "Kimi", providerID: UsageProvider.kimi.rawValue),
    ]

    public static func key(_ app: String) -> String {
        var name = app.trimmingCharacters(in: .whitespacesAndNewlines)
        if name.lowercased().hasSuffix(".app") { name = String(name.dropLast(4)) }
        return String(name.lowercased().unicodeScalars.filter { CharacterSet.alphanumerics.contains($0) }.map(Character.init))
    }

    private static let defaultKeys = Set(defaults.map { key($0.app) })

    public var isCustomized: Bool { !added.isEmpty || !off.isEmpty || !removed.isEmpty }

    public var rules: [DesktopAppRule] {
        var edits: [String: DesktopAppMapping] = [:]
        var addedOrder: [String] = []
        for mapping in added {
            let key = Self.key(mapping.app)
            guard !key.isEmpty else { continue }
            if edits[key] == nil { addedOrder.append(key) }
            edits[key] = mapping
        }
        let offKeys = Set(off.map(Self.key))
        let removedKeys = Set(removed.map(Self.key))
        var rules: [DesktopAppRule] = []
        for builtIn in Self.defaults {
            let key = Self.key(builtIn.app)
            guard !removedKeys.contains(key),
                  let original = UsageProvider(rawValue: builtIn.providerID) else { continue }
            let edit = edits[key]
            guard let provider = UsageProvider(rawValue: edit?.providerID ?? builtIn.providerID) else { continue }
            rules.append(DesktopAppRule(
                app: edit?.app ?? builtIn.app,
                provider: provider,
                isOn: !offKeys.contains(key),
                isBuiltIn: true,
                originalProvider: provider == original ? nil : original
            ))
        }
        for key in addedOrder where !Self.defaultKeys.contains(key) {
            guard let mapping = edits[key], let provider = UsageProvider(rawValue: mapping.providerID) else { continue }
            rules.append(DesktopAppRule(
                app: mapping.app.trimmingCharacters(in: .whitespacesAndNewlines),
                provider: provider,
                isOn: !offKeys.contains(key),
                isBuiltIn: false,
                originalProvider: nil
            ))
        }
        return rules
    }

    public mutating func set(_ app: String, to provider: UsageProvider, replacing: String? = nil) {
        let name = app.trimmingCharacters(in: .whitespacesAndNewlines)
        let key = Self.key(name)
        guard !key.isEmpty else { return }
        if let replacing, Self.key(replacing) != key { remove(replacing) }
        added.removeAll { Self.key($0.app) == key }
        let builtIn = Self.defaults.first { Self.key($0.app) == key }
        if builtIn?.providerID != provider.rawValue {
            added.append(DesktopAppMapping(app: name, providerID: provider.rawValue))
        }
        off.removeAll { Self.key($0) == key }
        removed.removeAll { Self.key($0) == key }
    }

    public mutating func remove(_ app: String) {
        let key = Self.key(app)
        added.removeAll { Self.key($0.app) == key }
        off.removeAll { Self.key($0) == key }
        removed.removeAll { Self.key($0) == key }
        if Self.defaultKeys.contains(key) { removed.append(key) }
    }

    public mutating func setOn(_ app: String, _ isOn: Bool) {
        let key = Self.key(app)
        off.removeAll { Self.key($0) == key }
        if !isOn { off.append(key) }
    }

    public mutating func restoreDefaults() {
        self = DesktopAppList()
    }

    public var json: String {
        guard let data = try? JSONEncoder().encode(self) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    public init(json: String) {
        guard !json.isEmpty,
              let list = try? JSONDecoder().decode(DesktopAppList.self, from: Data(json.utf8)) else {
            self.init()
            return
        }
        self = list
    }

    public var matcher: DesktopAppMatcher { DesktopAppMatcher(rules: rules) }

    public func shownRules(signedIn: Set<UsageProvider>) -> [DesktopAppRule] {
        rules.filter { !$0.isBuiltIn || $0.originalProvider != nil || signedIn.contains($0.provider) }
    }
}

public struct DesktopAppMatcher: Sendable {
    private let rules: [String: UsageProvider?]

    public init(rules: [DesktopAppRule]) {
        var map: [String: UsageProvider?] = [:]
        for rule in rules where !rule.key.isEmpty {
            map[rule.key] = rule.isOn ? rule.provider : nil
        }
        self.rules = map
    }

    public func match(_ appName: String?) -> UsageProvider?? {
        guard var name = appName?.trimmingCharacters(in: .whitespacesAndNewlines), !name.isEmpty else { return nil }
        if name.lowercased().hasSuffix(".app") { name = String(name.dropLast(4)) }
        let words = name.lowercased()
            .components(separatedBy: CharacterSet.alphanumerics.inverted)
            .filter { !$0.isEmpty }
        guard !words.isEmpty else { return nil }
        for count in stride(from: words.count, through: 1, by: -1) {
            if let provider = rules[words.prefix(count).joined()] { return .some(provider) }
        }
        return nil
    }

    public func provider(names: [String?]) -> UsageProvider? {
        for name in names {
            if let decided = match(name) { return decided }
        }
        return nil
    }
}
