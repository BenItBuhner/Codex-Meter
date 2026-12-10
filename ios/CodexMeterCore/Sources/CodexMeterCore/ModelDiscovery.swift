import Foundation

public struct SeenModel: Codable, Sendable, Equatable {
    public var id: String
    public var name: String
    public var firstSeen: Date
    public var sightings: Int
    public var confirmedAt: Date?

    public init(id: String, name: String, firstSeen: Date, sightings: Int, confirmedAt: Date? = nil) {
        self.id = id
        self.name = name
        self.firstSeen = firstSeen
        self.sightings = sightings
        self.confirmedAt = confirmedAt
    }
}

public struct ModelDiscoveryState: Codable, Sendable, Equatable {
    public var baseline = false
    public var lastFetch: Date?
    public var models: [String: SeenModel] = [:]
    public var dismissed: Set<String> = []

    public init() {}

    private enum CodingKeys: String, CodingKey { case baseline, lastFetch, models, dismissed }

    public init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        baseline = try container.decodeIfPresent(Bool.self, forKey: .baseline) ?? false
        lastFetch = try container.decodeIfPresent(Date.self, forKey: .lastFetch)
        models = try container.decodeIfPresent([String: SeenModel].self, forKey: .models) ?? [:]
        dismissed = try container.decodeIfPresent(Set<String>.self, forKey: .dismissed) ?? []
    }
}

public struct CatalogModel: Sendable, Equatable {
    public let id: String
    public let name: String
    public let created: Date?
}

public enum ModelDiscovery {
    public static let catalogURL = URL(string: "https://openrouter.ai/api/v1/models")!
    public static let maxCatalogBytes = 12 * 1_024 * 1_024
    public static let minCompleteCatalog = 50
    public static let fetchInterval: TimeInterval = 12 * 3_600
    public static let recentlyListed: TimeInterval = 30 * 86_400
    public static let showFor: TimeInterval = 14 * 86_400

    public static let cardNote = "Newly listed in a public catalog, not necessarily newly released. Subscription availability not verified."

    public static func maker(for provider: UsageProvider) -> String? {
        switch provider {
        case .codex: "openai"
        case .claudeCode: "anthropic"
        case .grok: "x-ai"
        case .antigravity: "google"
        case .minimax: "minimax"
        case .kimi: "moonshotai"
        case .zai: "z-ai"
        case .openrouter: "*"
        default: nil
        }
    }

    public static func parseCatalog(_ data: Data) -> [CatalogModel]? {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let list = root["data"] as? [Any] else { return nil }
        var result: [CatalogModel] = []
        for item in list {
            guard let model = item as? [String: Any], let id = model["id"] as? String,
                  !id.isEmpty, id.count <= 200 else { continue }
            let name = (model["name"] as? String) ?? id
            var created: Date?
            if let unix = (model["created"] as? NSNumber)?.doubleValue, unix > 0 {
                created = Date(timeIntervalSince1970: unix)
            }
            result.append(CatalogModel(id: id, name: String(name.prefix(160)), created: created))
        }
        return result
    }

    public static func observe(
        _ state: ModelDiscoveryState,
        catalog: [CatalogModel]?,
        now: Date
    ) -> (state: ModelDiscoveryState, confirmed: [SeenModel]) {
        guard let catalog, catalog.count >= minCompleteCatalog else { return (state, []) }
        var next = state
        var confirmed: [SeenModel] = []
        for entry in catalog {
            guard state.baseline else {
                next.models[entry.id] = SeenModel(id: entry.id, name: entry.name, firstSeen: now, sightings: 2)
                continue
            }
            guard var seen = next.models[entry.id] else {
                next.models[entry.id] = SeenModel(id: entry.id, name: entry.name, firstSeen: now, sightings: 1)
                continue
            }
            guard seen.sightings < 2 else { continue }
            let announce = !isVariant(entry.id) && (entry.created.map { now.timeIntervalSince($0) <= recentlyListed } ?? false)
            seen.name = entry.name
            seen.sightings = 2
            seen.confirmedAt = announce ? now : nil
            next.models[entry.id] = seen
            if announce { confirmed.append(seen) }
        }
        next.baseline = true
        next.lastFetch = now
        return (next, confirmed)
    }

    public static func isVariant(_ id: String) -> Bool {
        id.contains(":")
    }

    public static func matchedBy(_ modelID: String, signedIn: [UsageProvider]) -> UsageProvider? {
        let maker = modelID.split(separator: "/", maxSplits: 1).count == 2
            ? String(modelID.split(separator: "/", maxSplits: 1)[0]) : ""
        var catalog: UsageProvider?
        for provider in signedIn {
            let scope = self.maker(for: provider)
            if scope == maker { return provider }
            if scope == "*", catalog == nil { catalog = provider }
        }
        return catalog
    }

    public static func reason(_ provider: UsageProvider) -> String {
        maker(for: provider) == "*"
            ? "for your \(provider.displayName)"
            : "\(provider.vendorName) model, for your \(provider.displayName)"
    }

    public static func items(_ state: ModelDiscoveryState, signedIn: [UsageProvider], now: Date) -> [PriorityItem] {
        state.models.values
            .filter { model in
                !state.dismissed.contains(model.id)
                    && (model.confirmedAt.map { now.timeIntervalSince($0) <= showFor } ?? false)
            }
            .sorted { ($0.confirmedAt ?? .distantPast) > ($1.confirmedAt ?? .distantPast) }
            .compactMap { model in
                guard let provider = matchedBy(model.id, signedIn: signedIn) else { return nil }
                return PriorityItem(provider: provider, title: model.name, detail: "For \(provider.displayName)",
                                    at: model.confirmedAt, dismissKey: dismissPrefix + model.id)
            }
    }

    public static let dismissPrefix = "model:"

    public static func dismiss(_ state: ModelDiscoveryState, keys: [String]) -> ModelDiscoveryState {
        var next = state
        for key in keys where key.hasPrefix(dismissPrefix) {
            next.dismissed.insert(String(key.dropFirst(dismissPrefix.count)))
        }
        return next
    }

    public static func note(_ items: [PriorityItem]) -> String {
        var names: [String] = []
        for item in items where !names.contains(item.provider.displayName) {
            names.append(item.provider.displayName)
        }
        guard let last = names.last else { return cardNote }
        let shownFor = names.count == 1 ? last : names.dropLast().joined(separator: ", ") + " and " + last
        return "Shown for \(shownFor). Tools that offer many makers' models, like Grok Build or Copilot, add none. " + cardNote
    }

    public static func alerts(_ confirmed: [SeenModel], signedIn: [UsageProvider]) -> [(title: String, body: String, id: String)] {
        confirmed.compactMap { model in
            guard let provider = matchedBy(model.id, signedIn: signedIn) else { return nil }
            return ("New on OpenRouter: \(model.name)",
                    reason(provider) + ". Newly listed, not necessarily newly released.",
                    "model:" + model.id)
        }
    }
}
