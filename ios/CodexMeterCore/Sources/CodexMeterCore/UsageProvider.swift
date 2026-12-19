import Foundation

public enum UsageProvider: String, CaseIterable, Codable, Sendable, Identifiable {
    case codex = "codex"
    case claudeCode = "claude_code"
    case grokBuild = "cursor"
    case copilot = "copilot"
    case kimi = "kimi"
    case factory = "factory"
    case grok = "grok"
    case antigravity = "antigravity"
    case devin = "devin"
    case windsurf = "windsurf"
    case augment = "augment"
    case cline = "cline"
    case opencodeGo = "opencode_go"
    case opencodeFree = "opencode_free"
    case minimax = "minimax"
    case zai = "zai"
    case kiro = "kiro"
    case amp = "amp"
    case openrouter = "openrouter"
    case kilo = "kilo"
    case codebuff = "codebuff"
    case synthetic = "synthetic"
    case chutes = "chutes"
    case v0 = "v0"
    case warp = "warp"

    public static let defaultProvider: UsageProvider = .codex

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .codex: "ChatGPT"
        case .claudeCode: "Claude"
        case .grokBuild, .grok: "Grok"
        case .copilot: "Copilot"
        case .kimi: "Kimi Code"
        case .factory: "Factory"
        case .antigravity: "Antigravity"
        case .devin: "Devin"
        case .windsurf: "Windsurf"
        case .augment: "Augment"
        case .cline: "Cline"
        case .opencodeGo, .opencodeFree: "OpenCode"
        case .minimax: "MiniMax"
        case .zai: "Z.ai"
        case .kiro: "Kiro"
        case .amp: "Amp"
        case .openrouter: "OpenRouter"
        case .kilo: "Kilo Code"
        case .codebuff: "Codebuff"
        case .synthetic: "Synthetic"
        case .chutes: "Chutes"
        case .v0: "v0"
        case .warp: "Warp"
        }
    }

    public var backendName: String {
        switch self {
        case .grokBuild: "Grok Build"
        case .grok: "Grok"
        case .opencodeGo: "OpenCode Go"
        case .opencodeFree: "OpenCode Free"
        default: displayName
        }
    }

    public var accountName: String {
        switch self {
        case .codex: "ChatGPT"
        case .claudeCode: "Claude"
        case .grokBuild: "Grok Build"
        case .copilot: "GitHub"
        case .kimi: "Kimi"
        case .factory: "Factory"
        case .grok: "xAI"
        case .antigravity: "Google"
        case .devin: "Devin"
        case .windsurf: "Windsurf"
        case .augment: "Augment"
        case .cline: "Cline"
        case .opencodeGo, .opencodeFree: "OpenCode"
        case .minimax: "MiniMax"
        case .zai: "Z.ai"
        case .kiro: "AWS Builder ID"
        case .amp: "Amp"
        case .openrouter: "OpenRouter"
        case .kilo: "Kilo"
        case .codebuff: "Codebuff"
        case .synthetic: "Synthetic"
        case .chutes: "Chutes"
        case .v0: "v0"
        case .warp: "Warp"
        }
    }

    public var vendorName: String {
        switch self {
        case .codex: "OpenAI"
        case .claudeCode: "Anthropic"
        case .grokBuild: "Grok Build"
        case .copilot: "GitHub"
        case .kimi: "Moonshot AI"
        case .factory: "Factory"
        case .grok: "xAI"
        case .antigravity: "Google"
        case .devin: "Cognition"
        case .windsurf: "Cognition"
        case .augment: "Augment Code"
        case .cline: "Cline"
        case .opencodeGo, .opencodeFree: "OpenCode"
        case .minimax: "MiniMax"
        case .zai: "Z.ai"
        case .kiro: "AWS"
        case .amp: "Amp"
        case .openrouter: "OpenRouter"
        case .kilo: "Kilo"
        case .codebuff: "Codebuff"
        case .synthetic: "Synthetic"
        case .chutes: "Chutes"
        case .v0: "Vercel"
        case .warp: "Warp"
        }
    }

    public var usualDashboardSections: [String] {
        switch self {
        case .grokBuild: [DashboardSections.weekly]
        case .opencodeFree: []
        default: [DashboardSections.fiveHour, DashboardSections.weekly]
        }
    }

    public var hasMeters: Bool {
        self != .opencodeFree
    }

    public var hasFreeLimit: Bool {
        self == .opencodeGo
    }

    public var signInLabel: String {
        "Sign in with \(accountName)"
    }

    public var signInAccount: String {
        backendName.hasPrefix(accountName)
            ? "your \(accountName) account"
            : "the \(accountName) account you use in \(backendName)"
    }

    public static func enabled(
        from ids: [String]?,
        signedIn: Set<UsageProvider> = []
    ) -> [UsageProvider] {
        let normalized = Set((ids ?? []).map {
            $0.trimmingCharacters(in: .whitespacesAndNewlines)
                .lowercased(with: Locale(identifier: "en_US_POSIX"))
        })
        let enabled = allCases.filter { normalized.contains($0.rawValue) }
        return enabled.isEmpty ? migrationDefault(signedIn: signedIn) : enabled
    }

    public static func migrationDefault(signedIn: Set<UsageProvider>) -> [UsageProvider] {
        allCases.filter { $0 == defaultProvider || signedIn.contains($0) }
    }

    public static func chosen(_ selection: Set<UsageProvider>) -> [UsageProvider] {
        allCases.filter { selection.contains($0) }
    }

    public static func order(from ids: [String]?) -> [UsageProvider] {
        var order: [UsageProvider] = []
        for id in ids ?? [] {
            let normalized = id.trimmingCharacters(in: .whitespacesAndNewlines)
                .lowercased(with: Locale(identifier: "en_US_POSIX"))
            if let provider = UsageProvider(rawValue: normalized), !order.contains(provider) {
                order.append(provider)
            }
        }
        return order + allCases.filter { !order.contains($0) }
    }

    public static func inOrder(_ enabled: [UsageProvider], order: [UsageProvider]) -> [UsageProvider] {
        order.filter { enabled.contains($0) }
    }

    public static func enabled(
        _ enabled: [UsageProvider],
        setting provider: UsageProvider,
        on: Bool
    ) -> [UsageProvider] {
        let result = allCases.filter { $0 == provider ? on : enabled.contains($0) }
        return result.isEmpty ? enabled : result
    }

    public static func runsInBackground(_ provider: UsageProvider, enabled: [UsageProvider]) -> Bool {
        enabled.contains(provider)
    }

    public static func backgroundProviders(
        _ candidates: [UsageProvider],
        enabled: [UsageProvider]
    ) -> [UsageProvider] {
        candidates.filter { runsInBackground($0, enabled: enabled) }
    }

    public static func visibleSelection(
        _ selected: UsageProvider,
        enabled: [UsageProvider]
    ) -> UsageProvider {
        guard let first = enabled.first, !enabled.contains(selected) else { return selected }
        return ProviderFamily.member(in: enabled, of: selected) ?? first
    }

    public static func resolve(_ id: String?) -> UsageProvider {
        guard let id else { return defaultProvider }
        let normalized = id
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased(with: Locale(identifier: "en_US_POSIX"))
        return UsageProvider(rawValue: normalized) ?? defaultProvider
    }
}
