import CodexMeterCore
import Foundation

@MainActor
final class RefillHoldState {
    private(set) var heldSince: Date?
    private var skipUntil: Date?
    private var recheck: Task<Void, Never>?

    func shouldHold(previous: UsageSnapshot?, current: UsageSnapshot, now: Date = Date(),
                    again: @escaping @MainActor () async -> Void) -> Bool {
        if let skipUntil, skipUntil > now {
            heldSince = nil
            return false
        }
        let verdict = RefillGuard.check(previous: previous, current: current, heldSince: heldSince, now: now)
        heldSince = verdict.heldSince
        guard verdict.hold else { return false }
        DiagnosticLog.info("refresh", "refill_held")
        if recheck == nil {
            recheck = Task { [weak self] in
                try? await Task.sleep(for: .seconds(RefillGuard.confirmDelay))
                guard let self, !Task.isCancelled else { return }
                self.recheck = nil
                guard self.heldSince != nil else { return }
                await again()
            }
        }
        return true
    }

    func skipForUserReset(now: Date = Date()) {
        skipUntil = now.addingTimeInterval(ProviderActivityStore.userResetQuiet)
        heldSince = nil
    }

    func reset() {
        recheck?.cancel()
        recheck = nil
        heldSince = nil
        skipUntil = nil
    }
}
