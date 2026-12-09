import Foundation

public enum ProviderCatalog {
    public enum SignIn: Sendable, Equatable {
        case browser
        case loopback
        case deviceCode
        case codePaste
        case apiKey
        case noAccount
    }

    public struct Entry: Sendable, Equatable {
        public let provider: UsageProvider
        public let signIn: SignIn
        public let meters: String
        public let signInSummary: String
        public let keyURL: String
        public let acceptsAPIKey: Bool
        public let inferred: Bool

        public var pickerSummary: String {
            "\(meters) · \(signInSummary)"
        }

        public var usesSignInScreen: Bool {
            signIn != .browser
        }
    }

    private static let entries: [Entry] = [
        Entry(provider: .codex, signIn: .browser, meters: "5-hour and weekly limits, reset credits",
              signInSummary: "ChatGPT sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .claudeCode, signIn: .browser, meters: "5-hour and weekly limits",
              signInSummary: "Claude sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .grokBuild, signIn: .browser, meters: "Included usage and extra spend",
              signInSummary: "Grok Build sign-in (formerly Cursor)", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .copilot, signIn: .deviceCode, meters: "Monthly premium requests and chat",
              signInSummary: "GitHub sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .kimi, signIn: .deviceCode, meters: "5-hour and weekly limits",
              signInSummary: "Kimi sign-in", keyURL: "https://www.kimi.com/code/console", acceptsAPIKey: true, inferred: false),
        Entry(provider: .factory, signIn: .deviceCode, meters: "5-hour, weekly and monthly limits",
              signInSummary: "Factory sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .grok, signIn: .deviceCode, meters: "SuperGrok credits for the billing period",
              signInSummary: "xAI sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .antigravity, signIn: .loopback, meters: "Gemini and Claude model limits, 5-hour and weekly",
              signInSummary: "Google sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .devin, signIn: .codePaste, meters: "Daily and weekly quota",
              signInSummary: "Devin session", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .windsurf, signIn: .codePaste, meters: "Daily and weekly quota",
              signInSummary: "Windsurf token", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .augment, signIn: .codePaste, meters: "Monthly credits",
              signInSummary: "Augment sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .cline, signIn: .deviceCode, meters: "5-hour, weekly and monthly limits",
              signInSummary: "Cline sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .opencodeGo, signIn: .deviceCode, meters: "5-hour, weekly and monthly limits",
              signInSummary: "OpenCode sign-in", keyURL: "https://opencode.ai/auth", acceptsAPIKey: true, inferred: false),
        Entry(provider: .opencodeFree, signIn: .noAccount, meters: "Daily free limit reset",
              signInSummary: "No sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .minimax, signIn: .deviceCode, meters: "Coding plan prompts per window",
              signInSummary: "MiniMax sign-in",
              keyURL: "https://platform.minimax.io/user-center/basic-information/interface-key",
              acceptsAPIKey: true, inferred: false),
        Entry(provider: .zai, signIn: .apiKey, meters: "5-hour and weekly limits",
              signInSummary: "API key", keyURL: "https://z.ai/manage-apikey/apikey-list", acceptsAPIKey: true, inferred: false),
        Entry(provider: .kiro, signIn: .deviceCode, meters: "Monthly credits",
              signInSummary: "AWS Builder ID", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .amp, signIn: .apiKey, meters: "Free daily usage, plan usage and credits",
              signInSummary: "Access token", keyURL: "https://ampcode.com/settings", acceptsAPIKey: true, inferred: false),
        Entry(provider: .openrouter, signIn: .loopback, meters: "Key limit and credit balance",
              signInSummary: "OpenRouter sign-in", keyURL: "https://openrouter.ai/settings/keys", acceptsAPIKey: true, inferred: false),
        Entry(provider: .kilo, signIn: .deviceCode, meters: "Credit balance",
              signInSummary: "Kilo sign-in", keyURL: "https://app.kilo.ai/profile", acceptsAPIKey: true, inferred: false),
        Entry(provider: .codebuff, signIn: .deviceCode, meters: "Subscription credits",
              signInSummary: "Codebuff sign-in", keyURL: "", acceptsAPIKey: false, inferred: false),
        Entry(provider: .synthetic, signIn: .apiKey, meters: "Weekly credits and hourly search",
              signInSummary: "API key", keyURL: "https://synthetic.new/billing", acceptsAPIKey: true, inferred: false),
        Entry(provider: .chutes, signIn: .apiKey, meters: "4-hour and monthly subscription caps",
              signInSummary: "API key", keyURL: "https://chutes.ai/app/settings/api-keys", acceptsAPIKey: true, inferred: false),
        Entry(provider: .v0, signIn: .apiKey, meters: "Monthly credits and rate limits",
              signInSummary: "API key", keyURL: "https://v0.app/settings/keys", acceptsAPIKey: true, inferred: false),
        Entry(provider: .warp, signIn: .apiKey, meters: "Monthly credits and add-on credits",
              signInSummary: "API key", keyURL: "https://oz.warp.dev/settings", acceptsAPIKey: true, inferred: false),
    ]

    public static func entry(for provider: UsageProvider) -> Entry {
        entries.first { $0.provider == provider }
            ?? Entry(provider: provider, signIn: .browser, meters: "Usage limits",
                     signInSummary: "\(provider.accountName) sign-in", keyURL: "",
                     acceptsAPIKey: false, inferred: false)
    }

    public static func iOSEntry(for provider: UsageProvider) -> Entry {
        let base = entry(for: provider)
        guard base.signIn == .loopback, base.acceptsAPIKey else { return base }
        return Entry(provider: base.provider, signIn: .apiKey, meters: base.meters,
                     signInSummary: "API key", keyURL: base.keyURL, acceptsAPIKey: true,
                     inferred: base.inferred)
    }

    public static func isAvailableOnIOS(_ provider: UsageProvider) -> Bool {
        iOSEntry(for: provider).signIn != .loopback
    }

    public static func platformEntry(for provider: UsageProvider) -> Entry {
        #if os(macOS)
        entry(for: provider)
        #else
        iOSEntry(for: provider)
        #endif
    }

    public static func isAvailableHere(_ provider: UsageProvider) -> Bool {
        #if os(macOS)
        provider != .antigravity || AntigravityOAuth.isConfigured
        #else
        isAvailableOnIOS(provider)
        #endif
    }

    public static func meterTitle(_ provider: UsageProvider, _ cadence: String) -> String {
        provider == .grokBuild ? "Included usage · \(cadence)" : cadence
    }

    public static var recommendedOrder: [UsageProvider] {
        let listed = entries.map(\.provider)
        return listed + UsageProvider.allCases.filter { !listed.contains($0) }
    }

    public static let tested: Set<UsageProvider> = [
        .codex, .claudeCode, .grokBuild, .grok, .antigravity, .opencodeFree,
    ]

    public static let untestedHeader = "Untested"
    public static let untestedFooter = "These haven't been checked against a real account yet, so their numbers may be off."

    public static func isTested(_ provider: UsageProvider) -> Bool {
        tested.contains(provider)
    }

    public static func splitByTesting(_ providers: [UsageProvider]) -> (tested: [UsageProvider], untested: [UsageProvider]) {
        (providers.filter(isTested), providers.filter { !isTested($0) })
    }

    public static func pickerProviders(connected: some Collection<UsageProvider>, query: String) -> [UsageProvider] {
        let needle = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return recommendedOrder.filter { provider in
            isAvailableHere(provider)
                && !connected.contains(provider)
                && (needle.isEmpty || matches(provider, needle))
        }
    }

    static func matches(_ provider: UsageProvider, _ needle: String) -> Bool {
        let entry = platformEntry(for: provider)
        let haystack = [provider.displayName, provider.accountName, provider.vendorName, entry.meters, entry.signInSummary]
            .joined(separator: " ")
            .lowercased()
        return haystack.contains(needle)
    }
}

public extension UsageProvider {
    var isBuiltIn: Bool {
        self == .codex || self == .claudeCode || self == .grokBuild
    }

    static let builtIns: [UsageProvider] = [.codex, .claudeCode, .grokBuild]
}
