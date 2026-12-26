import Foundation

/// The one place the Apple apps read environment variables. Values are typed and validated here,
/// so a malformed value fails with a message naming the variable instead of being used as it is.
public enum AppEnvironment {
    /// A switch that is on only when the variable is exactly "1".
    public static func flag(_ name: String) -> Bool {
        read(name) == "1"
    }

    /// The trimmed value, or empty when the variable is unset.
    public static func text(_ name: String) -> String {
        read(name)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
    }

    /// A required value: throws when the variable is unset or blank.
    public static func required(_ name: String) throws -> String {
        let value = text(name)
        guard !value.isEmpty else { throw AppEnvironmentError.missing(name) }
        return value
    }

    /// An absolute https URL, or nil when the variable is unset.
    public static func httpsURL(_ name: String) throws -> URL? {
        let value = text(name)
        if value.isEmpty { return nil }
        guard let url = URL(string: value), url.scheme == "https", url.host != nil else {
            throw AppEnvironmentError.invalid(name, "must be an https URL")
        }
        return url
    }

    /// An absolute path, or empty when the variable is unset.
    public static func absolutePath(_ name: String) throws -> String {
        let value = text(name)
        if value.isEmpty { return "" }
        guard value.hasPrefix("/") else { throw AppEnvironmentError.invalid(name, "must be an absolute path") }
        return value
    }

    /// True when the app runs inside the App Sandbox (macOS sets APP_SANDBOX_CONTAINER_ID).
    public static var isSandboxed: Bool {
        !text("APP_SANDBOX_CONTAINER_ID").isEmpty
    }

    private static func read(_ name: String) -> String? {
        ProcessInfo.processInfo.environment[name]
    }
}

public enum AppEnvironmentError: Error, Equatable, CustomStringConvertible {
    case missing(String)
    case invalid(String, String)

    public var description: String {
        switch self {
        case .missing(let name): return "\(name) is not set."
        case .invalid(let name, let reason): return "\(name) \(reason)."
        }
    }
}
