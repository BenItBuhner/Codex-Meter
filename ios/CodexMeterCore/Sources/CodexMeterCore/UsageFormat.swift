import Foundation

public enum UsageDisplayMode: String, Codable, Sendable, Equatable, CaseIterable {
    case used
    case remaining
}

public enum UsageResetDisplayMode: String, Codable, Sendable, Equatable, CaseIterable {
    case hidden
    case absolute
    case relative
    case both
}

public enum UsageFormat {
    public static func planLabel(_ planType: String?) -> String {
        guard let planType else {
            return ""
        }
        let normalized = planType
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: "_", with: "")
            .replacingOccurrences(of: "-", with: "")
            .replacingOccurrences(of: " ", with: "")

        switch normalized {
        case "free": return "Free"
        case "go": return "Go"
        case "plus": return "Plus"
        // OpenAI's Pro tiers are $100, $200 and $500 (learn.chatgpt.com/docs/pricing).
        case "prolite", "pro5x", "pro100": return "Pro 100"
        case "pro", "pro20x", "pro200": return "Pro 200"
        case "pro500": return "Pro 500"
        default: return ""
        }
    }

    public static func percent(
        _ window: UsageWindow?,
        display: UsageDisplayMode = .remaining,
        compact: Bool = false,
        showsPercentSymbol: Bool = true
    ) -> String {
        guard let window else {
            return compact ? "—" : "Unavailable"
        }
        let value = display == .used ? window.usedPercent : window.remainingPercent
        let number = showsPercentSymbol ? "\(value)%" : "\(value)"
        guard !compact else {
            return number
        }
        return "\(number) \(display == .used ? "used" : "left")"
    }

    public static func reset(
        _ window: UsageWindow?,
        display: UsageResetDisplayMode,
        fetchedAt: Date,
        now: Date = Date(),
        calendar: Calendar = .current,
        locale: Locale = .current,
        uses24HourClock: Bool = false
    ) -> String {
        guard let window, display != .hidden, window.showsResetCountdown else {
            return ""
        }
        guard let resetAt = window.effectiveResetDate(relativeTo: fetchedAt) else {
            return "Reset time unavailable"
        }

        let absolute = absolute(
            resetAt,
            relativeTo: now,
            calendar: calendar,
            locale: locale,
            uses24HourClock: uses24HourClock
        )
        let relative = relative(until: resetAt, from: now)
        switch display {
        case .hidden:
            return ""
        case .relative:
            return "Resets \(relative)"
        case .both:
            return "Resets \(absolute) (\(relative))"
        case .absolute:
            return "Resets \(absolute)"
        }
    }

    public static func absolute(
        _ date: Date,
        relativeTo now: Date,
        calendar: Calendar = .current,
        locale: Locale = .current,
        uses24HourClock: Bool = false
    ) -> String {
        let prefix: String
        if calendar.isDate(date, inSameDayAs: now) {
            prefix = "today at"
        } else if let tomorrow = calendar.date(byAdding: .day, value: 1, to: now),
                  calendar.isDate(date, inSameDayAs: tomorrow) {
            prefix = "tomorrow at"
        } else {
            let dayFormatter = DateFormatter()
            dayFormatter.calendar = calendar
            dayFormatter.locale = locale
            dayFormatter.dateFormat = "EEE, MMM d"
            prefix = "\(dayFormatter.string(from: date)) at"
        }

        let timeFormatter = DateFormatter()
        timeFormatter.calendar = calendar
        timeFormatter.locale = locale
        timeFormatter.dateFormat = uses24HourClock ? "HH:mm" : "h:mm a"
        return "\(prefix) \(timeFormatter.string(from: date))"
    }

    /// Prefix for a short window paused until the weekly limit resets.
    public static let pausedUntilWeekly = "Paused until weekly reset"

    /// Copy for a short window the provider paused until the weekly limit resets
    /// (`DashboardSections.pausedShortWindow`): "Paused until weekly reset in 2d 6h".
    public static func pausedReset(_ window: UsageWindow, fetchedAt: Date, now: Date = Date()) -> String {
        guard let resetAt = window.effectiveResetDate(relativeTo: fetchedAt), resetAt > now else {
            return pausedUntilWeekly
        }
        return "\(pausedUntilWeekly) \(relative(until: resetAt, from: now))"
    }

    public static func relative(until date: Date, from now: Date = Date()) -> String {
        let totalMinutes = Int64(max(0, date.timeIntervalSince(now)) / 60)
        let days = totalMinutes / 1_440
        let hours = (totalMinutes % 1_440) / 60
        let minutes = totalMinutes % 60
        if days > 0 {
            return "in \(days)d \(hours)h"
        }
        if hours > 0 {
            return "in \(hours)h \(minutes)m"
        }
        return totalMinutes > 0 ? "in \(totalMinutes)m" : "now"
    }

    /// `8,000 of 25,000 credits used`, or `nil` when either amount is missing or not numeric.
    public static func spendControlUsage(
        _ limit: SpendControlLimit,
        locale: Locale = .current
    ) -> String? {
        guard let used = limit.numericUsed, let total = limit.numericLimit else {
            return nil
        }
        return "\(creditAmount(used, locale: locale)) of \(creditAmount(total, locale: locale)) credits used"
    }

    /// `17,000 credits remaining`, or `nil` when the remaining amount cannot be determined.
    public static func spendControlRemaining(
        _ limit: SpendControlLimit,
        locale: Locale = .current
    ) -> String? {
        guard let remaining = limit.numericRemaining else {
            return nil
        }
        let noun = remaining == 1 ? "credit" : "credits"
        return "\(creditAmount(remaining, locale: locale)) \(noun) remaining"
    }

    /// Grouped credit amount with up to two fraction digits (`25,000`, `2,500.5`).
    public static func creditAmount(_ value: Decimal, locale: Locale = .current) -> String {
        let formatter = NumberFormatter()
        formatter.locale = locale
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = 2
        return formatter.string(from: NSDecimalNumber(decimal: value)) ?? "\(value)"
    }

    public static func updated(fetchedAt: Date?, now: Date = Date()) -> String {
        guard let fetchedAt else {
            return "Not updated yet"
        }
        let minutes = Int64(max(0, now.timeIntervalSince(fetchedAt)) / 60)
        if minutes < 1 {
            return "Updated just now"
        }
        if minutes < 60 {
            return "Updated \(minutes)m ago"
        }
        let hours = minutes / 60
        return hours < 24 ? "Updated \(hours)h ago" : "Updated \(hours / 24)d ago"
    }
}
