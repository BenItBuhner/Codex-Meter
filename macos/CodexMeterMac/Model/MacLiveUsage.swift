import AppKit
import CodexMeterCore
import Foundation
import Observation

enum MacLiveWindow: String, CaseIterable, Identifiable {
    case auto
    case fiveHour = "five_hour"
    case weekly

    var id: String { rawValue }

    var title: String {
        switch self {
        case .auto: "Auto"
        case .fiveHour: "5-hour usage"
        case .weekly: "Weekly usage"
        }
    }
}

enum MacMenuBarStyle: String, CaseIterable, Identifiable {
    case ringAndText = "ring_text"
    case ring
    case text

    var id: String { rawValue }

    var title: String {
        switch self {
        case .ringAndText: "Ring and percentage"
        case .ring: "Ring only"
        case .text: "Percentage only"
        }
    }

    var showsRing: Bool { self != .text }
    var showsText: Bool { self != .ring }
}

struct MacLiveReading: Equatable {
    let provider: UsageProvider
    let meter: MacMeter
    let fetchedAt: Date

    var remainingPercent: Int { meter.remainingPercent }
    var isExhausted: Bool { meter.remainingPercent == 0 }
    var fraction: Double { Double(meter.remainingPercent) / 100 }

    func untilReset(now: Date) -> TimeInterval? {
        guard let reset = meter.window.effectiveResetDate(relativeTo: fetchedAt), reset > now else { return nil }
        return reset.timeIntervalSince(now)
    }

    func compactText(now: Date) -> String {
        if isExhausted, let left = untilReset(now: now) {
            return MacLiveUsage.shortDuration(left)
        }
        return "\(meter.remainingPercent)%"
    }

    func headline(now: Date) -> String {
        if isExhausted {
            if let left = untilReset(now: now) {
                return "\(provider.displayName) · \(meter.title) resets in \(MacLiveUsage.shortDuration(left))"
            }
            return "\(provider.displayName) · \(meter.title) used up"
        }
        return "\(provider.displayName) · \(meter.title) \(meter.remainingPercent)% left"
    }
}

enum MacLiveUsage {
    static func chooseProvider(
        chosen: UsageProvider?,
        frontApp: UsageProvider?,
        candidates: [UsageProvider]
    ) -> UsageProvider? {
        if let match = ProviderFamily.member(in: candidates, of: frontApp) { return match }
        if let match = ProviderFamily.member(in: candidates, of: chosen) { return match }
        return candidates.first
    }

    static func shownChoice(_ storedID: String, in providers: [UsageProvider]) -> String {
        ProviderFamily.member(in: providers, of: UsageProvider(rawValue: storedID))?.rawValue ?? storedID
    }

    static func chooseMeter(_ snapshot: UsageSnapshot?, window choice: MacLiveWindow) -> MacMeter? {
        guard let snapshot else { return nil }
        let five = snapshot.fiveHour.map { MacMeter(id: "five-hour", title: "5-hour", window: $0) }
        let long = snapshot.weekly.map { MacMeter(id: "weekly", title: "Weekly", window: $0) }
            ?? snapshot.monthly.map { MacMeter(id: "monthly", title: "Monthly", window: $0) }
        switch choice {
        case .fiveHour:
            return five ?? long
        case .weekly:
            return long ?? five
        case .auto:
            guard let five else { return long }
            guard let long else { return five }
            return long.remainingPercent < five.remainingPercent ? long : five
        }
    }

    static func shortDuration(_ interval: TimeInterval) -> String {
        let minutes = Int((max(0, interval) / 60).rounded(.up))
        let days = minutes / 1_440
        let hours = minutes % 1_440 / 60
        if days > 0 { return hours > 0 ? "\(days)d \(hours)h" : "\(days)d" }
        if hours > 0 { return minutes % 60 > 0 ? "\(hours)h \(minutes % 60)m" : "\(hours)h" }
        return "\(max(1, minutes))m"
    }
}

@MainActor
@Observable
final class MacFrontmostApp {
    static let shared = MacFrontmostApp()

    private(set) var name: String?
    private(set) var executable: String?

    @ObservationIgnored private var observer: NSObjectProtocol?

    private init() {
        let front = NSWorkspace.shared.frontmostApplication
        if front?.bundleIdentifier != Bundle.main.bundleIdentifier {
            name = front?.localizedName
            executable = front?.executableURL?.lastPathComponent
        }
        observer = NSWorkspace.shared.notificationCenter.addObserver(
            forName: NSWorkspace.didActivateApplicationNotification,
            object: nil,
            queue: .main
        ) { note in
            let app = note.userInfo?[NSWorkspace.applicationUserInfoKey] as? NSRunningApplication
            let bundleID = app?.bundleIdentifier
            let name = app?.localizedName
            let executable = app?.executableURL?.lastPathComponent
            MainActor.assumeIsolated {
                MacFrontmostApp.shared.activated(bundleID: bundleID, name: name, executable: executable)
            }
        }
    }

    private func activated(bundleID: String?, name: String?, executable: String?) {
        guard name != nil, bundleID != Bundle.main.bundleIdentifier else { return }
        if name != self.name { self.name = name }
        if executable != self.executable { self.executable = executable }
    }

    func provider(using matcher: DesktopAppMatcher) -> UsageProvider? {
        matcher.provider(names: [name, executable])
    }
}

enum MacMenuBarRing {
    static func image(fraction: Double?, level: MacMeterLevel?, exhausted: Bool, size: CGFloat = 16) -> NSImage {
        let image = NSImage(size: NSSize(width: size, height: size), flipped: false) { rect in
            let stroke = max(2.2, size * 0.16)
            let inset = stroke / 2 + 0.5
            let bounds = rect.insetBy(dx: inset, dy: inset)
            let colored = level != nil && level != .healthy
            let label = NSColor.labelColor
            let track = NSBezierPath(ovalIn: bounds)
            track.lineWidth = stroke
            (exhausted ? NSColor.systemRed.withAlphaComponent(0.45) : label.withAlphaComponent(colored ? 0.25 : 0.3)).setStroke()
            track.stroke()
            if let fraction, fraction > 0 {
                let arc = NSBezierPath()
                let center = NSPoint(x: bounds.midX, y: bounds.midY)
                let sweep = max(8, min(360, fraction * 360))
                arc.appendArc(withCenter: center, radius: bounds.width / 2, startAngle: 90, endAngle: 90 - sweep, clockwise: true)
                arc.lineWidth = stroke
                arc.lineCapStyle = .round
                let color: NSColor = switch level ?? .healthy {
                case .critical: .systemRed
                case .low: .systemOrange
                default: label
                }
                color.setStroke()
                arc.stroke()
            }
            return true
        }
        image.isTemplate = !(level == .low || level == .critical || exhausted)
        return image
    }
}
