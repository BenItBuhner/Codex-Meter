#if os(macOS)
import AppKit
import SwiftUI

// MARK: - Navigation bar title mode

enum NavigationBarItem {
    enum TitleDisplayMode: Sendable {
        case automatic
        case inline
        case large
    }
}

extension View {
    func navigationBarTitleDisplayMode(_ displayMode: NavigationBarItem.TitleDisplayMode) -> some View {
        self
    }

    func textInputAutocapitalization(_ autocapitalization: TextInputAutocapitalization?) -> some View {
        self
    }
}

struct TextInputAutocapitalization: Sendable {
    static let never = TextInputAutocapitalization()
    static let words = TextInputAutocapitalization()
    static let sentences = TextInputAutocapitalization()
    static let characters = TextInputAutocapitalization()
}

// MARK: - Toolbar placements

extension ToolbarItemPlacement {
    static var topBarTrailing: ToolbarItemPlacement { .primaryAction }
    static var topBarLeading: ToolbarItemPlacement { .navigation }
}

// MARK: - Search field placement

enum SearchDrawerDisplayMode: Sendable {
    case automatic
    case always
}

extension SearchFieldPlacement {
    static func navigationBarDrawer(displayMode: SearchDrawerDisplayMode) -> SearchFieldPlacement {
        .automatic
    }
}

// MARK: - Size class and edit mode

enum UserInterfaceSizeClass: Sendable, Hashable {
    case compact
    case regular
}

enum EditMode: Sendable, Hashable {
    case inactive
    case transient
    case active

    var isEditing: Bool { self != .inactive }
}

// swiftlint:disable unused_setter_value
extension EnvironmentValues {
    var horizontalSizeClass: UserInterfaceSizeClass? {
        get { .regular }
        set {}
    }

    var verticalSizeClass: UserInterfaceSizeClass? {
        get { .regular }
        set {}
    }

    var editMode: Binding<EditMode>? {
        get { nil }
        set {}
    }
}
// swiftlint:enable unused_setter_value

// MARK: - System colors

extension NSColor {
    static var systemGroupedBackground: NSColor {
        dynamic(light: (0.949, 0.949, 0.969), dark: (0.110, 0.110, 0.118))
    }

    static var secondarySystemGroupedBackground: NSColor {
        dynamic(light: (1, 1, 1), dark: (0.173, 0.173, 0.180))
    }

    static var secondaryLabel: NSColor { .secondaryLabelColor }
    static var tertiaryLabel: NSColor { .tertiaryLabelColor }

    static var systemBackground: NSColor {
        dynamic(light: (1, 1, 1), dark: (0.110, 0.110, 0.118))
    }

    static var secondarySystemBackground: NSColor {
        dynamic(light: (0.949, 0.949, 0.969), dark: (0.173, 0.173, 0.180))
    }

    private static func dynamic(
        light: (CGFloat, CGFloat, CGFloat),
        dark: (CGFloat, CGFloat, CGFloat)
    ) -> NSColor {
        NSColor(name: nil) { appearance in
            let rgb = appearance.bestMatch(from: [.aqua, .darkAqua]) == .darkAqua ? dark : light
            return NSColor(srgbRed: rgb.0, green: rgb.1, blue: rgb.2, alpha: 1)
        }
    }
}
#endif
