import Observation
import AppKit
import CodexMeterCore
import Foundation
import ServiceManagement

enum MacPreferences {
    static let showsMenuBarExtraKey = "codex-meter.mac.shows-menu-bar-extra-v1"
    static let menuBarShowsPercentKey = "codex-meter.mac.menu-bar-shows-percent-v1"
    static let menuBarProviderKey = "codex-meter.mac.menu-bar-provider-v1"
    static let menuBarFollowsAppsKey = "codex-meter.mac.menu-bar-follows-apps-v1"
    static let menuBarAppsKey = "codex-meter.mac.menu-bar-apps-v1"
    static let menuBarWindowKey = "codex-meter.mac.menu-bar-window-v1"
    static let menuBarStyleKey = "codex-meter.mac.menu-bar-style-v1"

    static var showsMenuBarExtra: Bool {
        UserDefaults.standard.object(forKey: showsMenuBarExtraKey) as? Bool ?? true
    }

    static var defaultMenuBarStyle: String {
        let showedPercent = UserDefaults.standard.object(forKey: menuBarShowsPercentKey) as? Bool ?? true
        return (showedPercent ? MacMenuBarStyle.ringAndText : .ring).rawValue
    }

    @MainActor
    static func menuBarReading(
        storedID: String,
        followsApps: Bool,
        apps: String,
        window: MacLiveWindow,
        model: AppModel
    ) -> MacLiveReading? {
        let candidates = model.enabledProviders.filter { model.macStatus(for: $0).snapshot != nil }
        guard let provider = MacLiveUsage.chooseProvider(
            chosen: UsageProvider(rawValue: storedID),
            frontApp: followsApps ? MacFrontmostApp.shared.provider(using: appMatcher(apps)) : nil,
            candidates: candidates
        ) else { return nil }
        let status = model.macStatus(for: provider)
        guard let snapshot = status.snapshot,
              let meter = MacLiveUsage.chooseMeter(snapshot, window: window) else { return nil }
        return MacLiveReading(provider: provider, meter: meter, fetchedAt: snapshot.fetchedAt)
    }
}

extension MacPreferences {
    @MainActor private static var cachedMatcher: (json: String, matcher: DesktopAppMatcher)?

    @MainActor
    static func appMatcher(_ json: String) -> DesktopAppMatcher {
        if let cachedMatcher, cachedMatcher.json == json { return cachedMatcher.matcher }
        let matcher = DesktopAppList(json: json).matcher
        cachedMatcher = (json, matcher)
        return matcher
    }
}

enum LaunchAtLogin {
    static var isEnabled: Bool {
        SMAppService.mainApp.status == .enabled
    }

    static var requiresApproval: Bool {
        SMAppService.mainApp.status == .requiresApproval
    }

    static func set(_ enabled: Bool) throws {
        if enabled {
            try SMAppService.mainApp.register()
        } else {
            try SMAppService.mainApp.unregister()
        }
    }
}

enum MacLaunchOptions {
    static var arguments: [String] { ProcessInfo.processInfo.arguments }

    @MainActor
    static func applyAppearanceOverride() {
#if DEBUG
        guard let index = arguments.firstIndex(of: "-ui-testing-appearance"),
              index + 1 < arguments.count else { return }
        switch arguments[index + 1].lowercased() {
        case "dark": NSApp.appearance = NSAppearance(named: .darkAqua)
        case "light": NSApp.appearance = NSAppearance(named: .aqua)
        default: break
        }
#endif
    }

    static var opensMenuBarPreview: Bool {
#if DEBUG
        arguments.contains("-ui-testing-menu-bar-preview")
#else
        false
#endif
    }

    static var opensSettings: Bool {
#if DEBUG
        arguments.contains("-ui-testing-open-settings")
#else
        false
#endif
    }

    static func diagnosticDisables(_ name: String) -> Bool {
#if DEBUG
        arguments.contains("-mac-diag-no-\(name)")
#else
        false
#endif
    }
}

@MainActor
@Observable
final class MacSettingsTab {
    static let shared = MacSettingsTab()
    var selected = "general"
}
