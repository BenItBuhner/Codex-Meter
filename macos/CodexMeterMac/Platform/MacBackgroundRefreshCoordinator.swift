import CodexMeterCore
import Foundation

@MainActor
public final class BackgroundRefreshCoordinator {
    public static let taskIdentifier = "com.bukovinafilip.CodexMeter.refresh"
    public typealias RefreshHandler = @Sendable () async throws -> BackgroundRefreshOutcome

    nonisolated static let minimumDelay: TimeInterval = 60

    private let refreshHandler: RefreshHandler
    private var pending: Task<Void, Never>?
    private var runGate = BackgroundRefreshRunGate()
    private(set) var nextRunDate: Date?

    public init(refreshHandler: @escaping RefreshHandler) {
        self.refreshHandler = refreshHandler
    }

    @discardableResult
    public func register() -> Bool {
        true
    }

    public func schedule(
        preferredMinutes: Int,
        nextReset: Date?,
        now: Date = Date()
    ) throws {
        let minutes = AppSettings.allowedRefreshMinutes.contains(preferredMinutes)
            ? preferredMinutes
            : 30
        let fireDate = Self.fireDate(preferredMinutes: minutes, nextReset: nextReset, now: now)
        let futureReset = nextReset.flatMap { $0 > now ? $0 : nil }

        pending?.cancel()
        let generation = runGate.begin()
        nextRunDate = fireDate
        let delay = fireDate.timeIntervalSince(now)
        pending = Task { @MainActor [weak self] in
            try? await Task.sleep(for: .seconds(delay))
            guard !Task.isCancelled, let self, self.runGate.isCurrent(generation) else { return }
            await self.run(generation: generation, fallbackMinutes: minutes, fallbackReset: futureReset)
        }
    }

    public func cancel() {
        runGate.invalidate()
        pending?.cancel()
        pending = nil
        nextRunDate = nil
    }

    nonisolated static func fireDate(preferredMinutes: Int, nextReset: Date?, now: Date) -> Date {
        let intervalDate = now.addingTimeInterval(TimeInterval(preferredMinutes * 60))
        let futureReset = nextReset.flatMap { $0 > now ? $0 : nil }
        let earliest = min(intervalDate, futureReset ?? intervalDate)
        return max(earliest, now.addingTimeInterval(minimumDelay))
    }

    private func run(generation: UInt64, fallbackMinutes: Int, fallbackReset: Date?) async {
        do {
            let outcome = try await refreshHandler()
            guard runGate.isCurrent(generation) else { return }
            try? schedule(preferredMinutes: outcome.preferredMinutes, nextReset: outcome.nextReset)
        } catch {
            guard runGate.isCurrent(generation) else { return }
            try? schedule(preferredMinutes: fallbackMinutes, nextReset: fallbackReset)
        }
    }
}
