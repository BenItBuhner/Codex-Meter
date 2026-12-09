import CodexMeterCore
import Foundation
import WidgetKit

/// Writes only `SharedWidgetSnapshot`, the deliberately sanitized schema from
/// CodexMeterCore. This API cannot persist tokens or arbitrary app cache data.
public actor WidgetSnapshotCache {
    public nonisolated static let appGroupIdentifier = "group.com.bukovinafilip.CodexMeter"
    public nonisolated static let shared = WidgetSnapshotCache()

    private let fileURL: URL?
    private let fileManager: FileManager

    public init(
        appGroupIdentifier: String = WidgetSnapshotCache.appGroupIdentifier,
        provider: UsageProvider = .codex,
        fileManager: FileManager = .default
    ) {
        self.fileManager = fileManager
        self.fileURL = fileManager
            .containerURL(forSecurityApplicationGroupIdentifier: appGroupIdentifier)?
            .appendingPathComponent(SharedWidgetSnapshot.fileName(for: provider))
    }

    public init(fileURL: URL, fileManager: FileManager = .default) {
        self.fileManager = fileManager
        self.fileURL = fileURL
    }

    public func save(_ snapshot: SharedWidgetSnapshot) async throws {
        guard let fileURL else {
            throw CodexServiceError.storage("The App Group container is unavailable.")
        }
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.sortedKeys]
        let data = try encoder.encode(snapshot)
        try data.write(to: fileURL, options: [.atomic])
    }

    public func publish(
        mode: WidgetSnapshotMode,
        usage: UsageSnapshot?,
        credits: ResetCreditsSnapshot?,
        now: Date = Date(),
        staleAfter: TimeInterval = 2 * 60 * 60
    ) async throws {
        let freshness = WidgetSnapshotFreshness.evaluate(
            fetchedAt: usage?.fetchedAt,
            now: now,
            staleAfter: staleAfter
        )
        let snapshot = SharedWidgetSnapshot(
            mode: mode,
            fetchedAt: usage?.fetchedAt,
            planType: usage?.planType ?? "",
            fiveHour: usage?.fiveHour,
            weekly: usage?.weekly,
            monthly: usage?.monthly,
            resetCreditsAvailable: credits?.availableCount ?? usage?.resetCreditsAvailable,
            freshness: freshness
        )
        try await save(snapshot)
        DiagnosticLog.info("widgets", "snapshot_published", details: [
            "mode": mode.rawValue,
            "freshness": freshness.rawValue,
            "monthly": usage?.monthly != nil ? "true" : "false"
        ])
    }

    public func publishSignedOut() async throws {
        try await save(.signedOut)
    }

    public func load() async throws -> SharedWidgetSnapshot? {
        guard let fileURL, fileManager.fileExists(atPath: fileURL.path) else {
            return nil
        }
        let data = try Data(contentsOf: fileURL, options: [.mappedIfSafe, .uncached])
        guard data.count <= 256 * 1_024 else {
            throw CodexServiceError.storage("The widget snapshot was unexpectedly large.")
        }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try decoder.decode(SharedWidgetSnapshot.self, from: data)
    }

    public func clear() async throws {
        guard let fileURL, fileManager.fileExists(atPath: fileURL.path) else { return }
        try fileManager.removeItem(at: fileURL)
    }
}

/// Publishes the Claude Code, Grok Build and added providers' usage for widgets set to show them.
/// Codex publishes from its own services. Only the sanitized widget schema is written.
@MainActor
enum ProviderWidgetPublisher {
    private static var caches: [UsageProvider: WidgetSnapshotCache] = [:]

    private static func cache(for provider: UsageProvider) -> WidgetSnapshotCache {
        if let cache = caches[provider] { return cache }
        let cache = WidgetSnapshotCache(provider: provider)
        caches[provider] = cache
        return cache
    }

    static func publish(_ provider: UsageProvider, demo: Bool, usage: UsageSnapshot?) {
        let cache = cache(for: provider)
        Task {
            try? await cache.publish(mode: demo ? .demo : .live, usage: usage, credits: nil)
            WidgetCenter.shared.reloadAllTimelines()
        }
    }

    static func publishSignedOut(_ provider: UsageProvider) {
        let cache = cache(for: provider)
        Task {
            try? await cache.publishSignedOut()
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
}
