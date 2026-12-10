import Foundation

enum AppVersion {
    static var display: String {
        let info = Bundle.main.infoDictionary ?? [:]
        if let full = info["CodexMeterReleaseVersion"] as? String, !full.isEmpty { return full }
        return info["CFBundleShortVersionString"] as? String ?? "1.0"
    }
}
