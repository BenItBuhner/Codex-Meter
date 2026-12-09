import CodexMeterCore
import Foundation

nonisolated struct ModelInsightsSnapshot: Codable, Sendable, Equatable {
    var discovery = ModelDiscoveryState()
    var choices: [String: [ModelSpeed.Choice]] = [:]
    var choicesAt: [String: Date] = [:]
    var latest: [String: ModelSpeed] = [:]
    var latestAt: [String: Date] = [:]
    var history: [String: [ModelSpeed.Sample]] = [:]
    var speedAttemptAt: [String: Date] = [:]
    var speedFailures: [String: Int] = [:]
}

actor ModelInsightsStore {
    static let shared = ModelInsightsStore()
    static let fileName = "model-insights-v1.json"
    private static let choicesTTL: TimeInterval = 86_400
    private static let maxBackoff: TimeInterval = 2 * 3_600
    private static let maxEndpointBytes = 4 * 1_024 * 1_024

    private let fileURL: URL
    private let session: URLSession
    private var memory: ModelInsightsSnapshot?

    init(fileURL: URL? = nil, session: URLSession? = nil) {
        if let fileURL {
            self.fileURL = fileURL
        } else {
            let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
                ?? FileManager.default.temporaryDirectory
            self.fileURL = base.appendingPathComponent("CodexMeter", isDirectory: true)
                .appendingPathComponent(Self.fileName)
        }
        if let session {
            self.session = session
        } else {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.httpCookieAcceptPolicy = .never
            configuration.httpShouldSetCookies = false
            configuration.urlCache = nil
            configuration.timeoutIntervalForRequest = 15
            self.session = URLSession(configuration: configuration)
        }
    }

    func load() -> ModelInsightsSnapshot {
        if let memory { return memory }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        let loaded = (try? Data(contentsOf: fileURL)).flatMap { try? decoder.decode(ModelInsightsSnapshot.self, from: $0) }
            ?? ModelInsightsSnapshot()
        memory = loaded
        return loaded
    }

    private func save(_ snapshot: ModelInsightsSnapshot) {
        memory = snapshot
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        guard let data = try? encoder.encode(snapshot) else { return }
        try? FileManager.default.createDirectory(at: fileURL.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? data.write(to: fileURL, options: [.atomic])
    }

    func refreshDiscoveryIfDue(now: Date = Date()) async -> [SeenModel] {
        var snapshot = load()
        if let last = snapshot.discovery.lastFetch, now >= last, now.timeIntervalSince(last) < ModelDiscovery.fetchInterval {
            return []
        }
        snapshot.discovery.lastFetch = now
        save(snapshot)
        guard let body = await get(ModelDiscovery.catalogURL, maxBytes: ModelDiscovery.maxCatalogBytes) else {
            DiagnosticLog.warn("models", "catalog_failed")
            return []
        }
        let observed = ModelDiscovery.observe(snapshot.discovery, catalog: ModelDiscovery.parseCatalog(body), now: now)
        let confirmed = observed.confirmed
        var next = observed.state
        snapshot = load()
        next.dismissed.formUnion(snapshot.discovery.dismissed)
        snapshot.discovery = next
        for provider in [UsageProvider.codex, .claudeCode, .grok] {
            guard let author = ModelSpeed.author(for: provider) else { continue }
            let fresh = ModelSpeed.models(by: author, in: body)
            if !fresh.isEmpty {
                snapshot.choices[author] = fresh
                snapshot.choicesAt[author] = now
            }
        }
        save(snapshot)
        return confirmed
    }

    func refreshSpeedIfDue(providers: [UsageProvider], now: Date = Date()) async {
        for provider in providers {
            guard let author = ModelSpeed.author(for: provider) else { continue }
            var snapshot = load()
            let failures = snapshot.speedFailures[provider.rawValue] ?? 0
            let wait = failures == 0 ? ModelSpeed.refreshInterval
                : min(Self.maxBackoff, 15 * 60 * pow(2, Double(min(failures - 1, 4))))
            if let last = snapshot.speedAttemptAt[provider.rawValue], now >= last, now.timeIntervalSince(last) < wait {
                continue
            }
            snapshot.speedAttemptAt[provider.rawValue] = now
            save(snapshot)

            var choices = snapshot.choices[author] ?? []
            let stale = snapshot.choicesAt[author].map { now.timeIntervalSince($0) > Self.choicesTTL } ?? true
            if choices.isEmpty || stale, let body = await get(ModelSpeed.modelsURL, maxBytes: ModelDiscovery.maxCatalogBytes) {
                let fresh = ModelSpeed.models(by: author, in: body)
                if !fresh.isEmpty {
                    choices = fresh
                    snapshot = load()
                    snapshot.choices[author] = fresh
                    snapshot.choicesAt[author] = now
                    save(snapshot)
                }
            }
            var changed = false
            var failed = choices.isEmpty
            for choice in choices.prefix(ModelSpeed.tracked) {
                guard let url = ModelSpeed.endpointsURL(choice.id) else { continue }
                guard let body = await get(url, maxBytes: Self.maxEndpointBytes), let speed = ModelSpeed.parse(body) else {
                    failed = true
                    continue
                }
                snapshot = load()
                let featured = speed.featured
                var history = snapshot.history[choice.id] ?? []
                history.append(ModelSpeed.Sample(at: now, throughput: featured?.throughput, latencyMs: featured?.latencyMs))
                snapshot.history[choice.id] = Array(history.suffix(ModelSpeed.historyLimit))
                snapshot.latest[choice.id] = speed
                snapshot.latestAt[choice.id] = now
                save(snapshot)
                changed = true
            }
            snapshot = load()
            snapshot.speedFailures[provider.rawValue] = failed && !changed ? failures + 1 : 0
            save(snapshot)
        }
    }

    func slowdowns(providers: [UsageProvider], now: Date = Date()) -> [PriorityItem] {
        let snapshot = load()
        var found: [(Double, PriorityItem)] = []
        for provider in providers {
            guard let author = ModelSpeed.author(for: provider) else { continue }
            for choice in (snapshot.choices[author] ?? []).prefix(ModelSpeed.tracked) {
                guard let speed = snapshot.latest[choice.id], let at = snapshot.latestAt[choice.id],
                      now.timeIntervalSince(at) <= 2 * ModelSpeed.refreshInterval else { continue }
                let earlier = Array((snapshot.history[choice.id] ?? []).dropLast())
                if let slow = ModelSpeed.slowdown(speed, earlier: earlier) {
                    found.append((slow.factor, PriorityItem(provider: provider, title: slow.title, detail: slow.detail, at: at)))
                }
            }
        }
        return found.sorted { $0.0 > $1.0 }.map(\.1)
    }

    func discoveryState() -> ModelDiscoveryState {
        load().discovery
    }

    func dismissModels(keys: [String]) -> ModelDiscoveryState {
        var snapshot = load()
        snapshot.discovery = ModelDiscovery.dismiss(snapshot.discovery, keys: keys)
        save(snapshot)
        return snapshot.discovery
    }

    private func get(_ url: URL, maxBytes: Int) async -> Data? {
        var request = URLRequest(url: url)
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
                  http.url?.host == "openrouter.ai", data.count <= maxBytes else { return nil }
            return data
        } catch {
            return nil
        }
    }
}
