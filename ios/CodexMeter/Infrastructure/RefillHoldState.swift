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
        let wasHeld = heldSince
        let verdict = RefillGuard.check(previous: previous, current: current, heldSince: heldSince, now: now)
        heldSince = verdict.heldSince
        let summary = ["before": RefillGuard.describe(previous), "after": RefillGuard.describe(current)]
        guard verdict.hold else {
            if let wasHeld, RefillGuard.confirms(heldSince: wasHeld, now: now),
               RefillGuard.suspect(previous: previous, current: current) {
                DiagnosticLog.decision("refill_confirmed", details: summary.merging(
                    ["held_ms": String(Int64(now.timeIntervalSince(wasHeld) * 1000))]) { a, _ in a })
            }
            return false
        }
        DiagnosticLog.decision("refill_held", details: summary)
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
