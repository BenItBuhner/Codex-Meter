import Foundation

/// A release's notes as the app shows them: one short line per change, only the changes that apply
/// to this platform. The changelog writes each change as `- **Title.** Detail. Android, Mac.`; the
/// trailing platform list is read and dropped. The same rules as Android's ReleaseNotes.
public enum ReleaseNotes {
    private static let item = try! NSRegularExpression(pattern: #"^(?:[-*+]|\d+[.)])\s+(.*)$"#)
    private static let heading = try! NSRegularExpression(pattern: #"^#{1,6}\s+"#)
    private static let link = try! NSRegularExpression(pattern: #"\[([^\]]+)\]\([^)\s]+\)"#)
    private static let comment = try! NSRegularExpression(pattern: "<!--.*?-->", options: .dotMatchesLineSeparators)
    private static let pullRequest = try! NSRegularExpression(pattern: #"\s*\(#\d+\)"#)
    private static let changelogLink = try! NSRegularExpression(pattern: #"^\**full changelog"#, options: .caseInsensitive)
    private static let spaces = try! NSRegularExpression(pattern: #"\s+"#)
    private static let platforms = try! NSRegularExpression(
        pattern: #"(?:^|(?<=[.!?"”)*])\s+)((?:(?:All platforms|Android|Wear OS|iOS|iPhone|iPad|Apple Watch|Mac|macOS|Windows|Linux|Liquid Glass|One UI(?: 9(?:\.5)?)?|Material 3 Expressive|Classic)(?:,\s*|\s+and\s+|,\s+and\s+)?)+)\.?$"#)

    /// The changes in `markdown` that apply to any of `platforms`, one line each.
    public static func lines(_ markdown: String, platforms names: [String]) -> [String] {
        var lines: [String] = []
        var open: String?
        let source = replace(comment, in: markdown.replacingOccurrences(of: "\r", with: ""), with: "")
        for raw in source.components(separatedBy: "\n") {
            let line = raw.trimmingCharacters(in: .whitespaces)
            let listed = firstGroup(item, in: line)
            if let current = open, !line.isEmpty, raw.hasPrefix(" "), listed == nil {
                open = current + " " + line
                continue
            }
            add(open, to: &lines, names)
            open = nil
            if matches(heading, line) { continue }
            if let listed {
                open = listed
            } else {
                add(line, to: &lines, names)
            }
        }
        add(open, to: &lines, names)
        return lines
    }

    /// "1 change" or "6 changes"; empty when there are none.
    public static func countLabel(_ count: Int) -> String {
        count == 0 ? "" : count == 1 ? "1 change" : "\(count) changes"
    }

    private static func add(_ markdown: String?, to lines: inout [String], _ names: [String]) {
        var text = replace(pullRequest, in: markdown ?? "", with: "").trimmingCharacters(in: .whitespaces)
        if text.isEmpty || matches(changelogLink, text) { return }
        let whole = NSRange(text.startIndex..., in: text)
        if let match = platforms.firstMatch(in: text, range: whole),
           let named = Range(match.range(at: 1), in: text), let all = Range(match.range, in: text) {
            let list = text[named].lowercased()
            let applies = list.contains("all platforms") || names.contains { list.contains($0.lowercased()) }
            if !applies { return }
            text = String(text[..<all.lowerBound])
        }
        text = replace(link, in: text, with: "$1")
        for mark in ["**", "__", "`"] {
            text = text.replacingOccurrences(of: mark, with: "")
        }
        text = replace(spaces, in: text, with: " ").trimmingCharacters(in: CharacterSet(charactersIn: " .:,"))
        if !text.isEmpty { lines.append(text) }
    }

    private static func matches(_ regex: NSRegularExpression, _ text: String) -> Bool {
        regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) != nil
    }

    private static func firstGroup(_ regex: NSRegularExpression, in text: String) -> String? {
        guard let match = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
              let range = Range(match.range(at: 1), in: text) else { return nil }
        return String(text[range])
    }

    private static func replace(_ regex: NSRegularExpression, in text: String, with template: String) -> String {
        regex.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: template)
    }
}
