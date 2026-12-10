import AppKit
import CodexMeterCore
import SwiftUI
import UserNotifications

extension Notification.Name {
    static let codexMeterOpenRoute = Notification.Name("codexMeterOpenRoute")
    static let codexMeterAddAccount = Notification.Name("codexMeterAddAccount")
}

@MainActor
final class MacAppDelegate: NSObject, NSApplicationDelegate, UNUserNotificationCenterDelegate {
    let model: AppModel

    override init() {
        PerfBudgetProbe.mark("delegate")
        model = AppModel()
        PerfBudgetProbe.mark("model")
        super.init()
    }

    func applicationWillFinishLaunching(_ notification: Notification) {
        PerfBudgetProbe.mark("will_finish")
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        PerfBudgetProbe.mark("did_finish")
        UNUserNotificationCenter.current().delegate = self
        MacLaunchOptions.applyAppearanceOverride()
        Task {
            PerfBudgetProbe.mark("start")
            await model.startIfNeeded()
            PerfBudgetProbe.mark("started")
        }
        Task {
            try? await Task.sleep(for: .seconds(20))
            while !Task.isCancelled {
                await MacUpdater.shared.tick()
                try? await Task.sleep(for: .seconds(15 * 60))
            }
        }
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
        !MacPreferences.showsMenuBarExtra
    }

    func applicationDidBecomeActive(_ notification: Notification) {
        Task { await model.sceneBecameActive() }
    }

    func applicationDidResignActive(_ notification: Notification) {
        model.sceneBecameInactive()
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse
    ) async {
        let content = response.notification.request.content
        if let token = content.userInfo["token"] as? String {
            await NotificationCoordinator().markCreditExpiryAnnounced(token: token)
        }

        if content.userInfo[MacUpdater.notificationKey] != nil {
            await MainActor.run {
                MacSettingsTab.shared.selected = "updates"
                NSApp.activate()
                NSApp.sendAction(Selector(("showSettingsWindow:")), to: nil, from: nil)
            }
            return
        }

        let route: String?
        if response.actionIdentifier == NotificationDeduplication.useResetActionIdentifier {
            route = "reset"
        } else if let value = content.userInfo[NotificationDeduplication.routeUserInfoKey] as? String {
            route = value
        } else {
            route = nil
        }

        guard let route else { return }
        await MainActor.run {
            NotificationCenter.default.post(
                name: .codexMeterOpenRoute,
                object: nil,
                userInfo: ["route": route]
            )
        }
    }
}

@main
struct CodexMeterMacApp: App {
    @NSApplicationDelegateAdaptor(MacAppDelegate.self) private var appDelegate
    @AppStorage(MacPreferences.showsMenuBarExtraKey) private var showsMenuBarExtra = true

    private var model: AppModel { appDelegate.model }

    init() {
        PerfBudgetProbe.mark("app")
    }

    private var menuBarExtraInserted: Binding<Bool> {
        if MacLaunchOptions.diagnosticDisables("menubar") { return .constant(false) }
        let stored = showsMenuBarExtra
        return Binding(
            get: { stored },
            set: { newValue in
                if newValue != stored { showsMenuBarExtra = newValue }
            }
        )
    }

    var body: some Scene {
        Window("Codex Meter", id: MacSceneID.main) {
            if MacLaunchOptions.diagnosticDisables("root") {
                Text("Codex Meter")
                    .frame(width: 400, height: 300)
            } else {
                MacRootView()
                    .environment(model)
                    .textCase(nil)
                    .onAppear { PerfBudgetProbe.firstScreenAppeared() }
            }
        }
        .defaultSize(width: 1_040, height: 760)
        .commands {
            MacCommands(model: model)
        }

        MenuBarExtra(isInserted: menuBarExtraInserted) {
            MenuBarPanel()
                .environment(model)
                .textCase(nil)
        } label: {
            MenuBarLabel()
                .environment(model)
        }
        .menuBarExtraStyle(.window)

        Settings {
            MacSettingsView()
                .environment(model)
                .textCase(nil)
        }

        Window("Menu Bar Preview", id: MacSceneID.menuBarPreview) {
            MenuBarPanel()
                .environment(model)
                .textCase(nil)
        }
        .windowResizability(.contentSize)
        .defaultLaunchBehavior(.suppressed)
    }
}

enum MacSceneID {
    static let main = "main"
    static let menuBarPreview = "menu-bar-preview"
}
