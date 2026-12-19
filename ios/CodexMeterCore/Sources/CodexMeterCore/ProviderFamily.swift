import Foundation

public enum ProviderFamily {
    public static let grok = "grok"
    public static let opencode = "opencode"
    public static let logoGrokBuild = "grok_build"
    public static let logoGrok = "grok"

    private static let grokMembers: [UsageProvider] = [.grokBuild, .grok]
    private static let opencodeMembers: [UsageProvider] = [.opencodeGo, .opencodeFree]

    public static func family(_ provider: UsageProvider) -> [UsageProvider] {
        switch provider {
        case .grokBuild, .grok: grokMembers
        case .opencodeGo, .opencodeFree: opencodeMembers
        default: [provider]
        }
    }

    public static func isMerged(_ provider: UsageProvider) -> Bool {
        family(provider).count > 1
    }

    public static func same(_ first: UsageProvider?, _ second: UsageProvider?) -> Bool {
        guard let first, let second else { return false }
        return family(first).contains(second)
    }

    public static func primary(_ provider: UsageProvider) -> UsageProvider {
        family(provider).first ?? provider
    }

    public static func id(_ provider: UsageProvider) -> String {
        switch primary(provider) {
        case .grokBuild: grok
        case .opencodeGo: opencode
        default: provider.rawValue
        }
    }

    public static func name(_ provider: UsageProvider) -> String {
        provider.displayName
    }

    public static func choosesAccountKind(_ provider: UsageProvider) -> Bool {
        primary(provider) == .grokBuild
    }

    public static func shown(
        _ providers: [UsageProvider]?,
        member shownMember: (UsageProvider) -> UsageProvider? = { $0 }
    ) -> [UsageProvider] {
        var result: [UsageProvider] = []
        var seen: [UsageProvider] = []
        for provider in providers ?? [] {
            let first = primary(provider)
            if seen.contains(first) { continue }
            seen.append(first)
            let member = isMerged(provider) ? shownMember(provider) : provider
            if let member, same(member, provider) {
                result.append(member)
            } else {
                result.append(provider)
            }
        }
        return result
    }

    public static func expanded(_ providers: [UsageProvider]?) -> [UsageProvider] {
        var result: [UsageProvider] = []
        for provider in providers ?? [] {
            if !result.contains(provider) { result.append(provider) }
            for member in family(provider) where !result.contains(member) {
                result.append(member)
            }
        }
        return result
    }

    public static func containsFamily(
        _ providers: some Collection<UsageProvider>,
        _ provider: UsageProvider?
    ) -> Bool {
        guard let provider else { return false }
        return family(provider).contains { providers.contains($0) }
    }

    public static func member(
        in providers: some Collection<UsageProvider>,
        of provider: UsageProvider?
    ) -> UsageProvider? {
        guard let provider else { return nil }
        if providers.contains(provider) { return provider }
        return family(provider).first { providers.contains($0) }
    }

    public static func shownMember(
        _ provider: UsageProvider,
        saved savedID: String?,
        signedIn: some Collection<UsageProvider>,
        order: [UsageProvider]?
    ) -> UsageProvider {
        let members = family(provider)
        guard members.count > 1 else { return provider }
        let first = members[0]
        guard choosesAccountKind(provider) else { return first }
        let usable = members.filter { signedIn.contains($0) }
        let trimmed = savedID?.trimmingCharacters(in: .whitespacesAndNewlines)
        let saved = members.last { $0.rawValue == trimmed }
        guard let firstUsable = usable.first else { return saved ?? first }
        if let saved, usable.contains(saved) { return saved }
        if usable.count == 1 { return firstUsable }
        return (order ?? []).first { usable.contains($0) } ?? firstUsable
    }

    public static func enabled(
        _ enabled: [UsageProvider]?,
        setting provider: UsageProvider,
        on: Bool
    ) -> [UsageProvider] {
        UsageProvider.allCases.filter { candidate in
            let wasOn = enabled?.contains(candidate) ?? false
            if same(candidate, provider) {
                return on && (candidate == provider || wasOn)
            }
            return wasOn
        }
    }

    public static func logo(_ saved: String?) -> String {
        saved == logoGrok ? logoGrok : logoGrokBuild
    }

    public static func logoProvider(_ provider: UsageProvider, grokLogo: String?) -> UsageProvider {
        if primary(provider) == .grokBuild {
            return logo(grokLogo) == logoGrok ? .grok : .grokBuild
        }
        return primary(provider)
    }
}
