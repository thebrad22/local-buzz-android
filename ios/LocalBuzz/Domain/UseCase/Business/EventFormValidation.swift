import Foundation

/// Pure field validators for the business-owner Event editor. Mirrors the
/// server-enforced checks in `Data/Mapper/EventMapper.swift`'s
/// `eventCreateMap` (title length, `endAt > startAt`, ticket URL scheme) so
/// the UI can reject bad input before a network round-trip, plus checks the
/// create-map doesn't cover (cost range, capacity). Mirrors Android's
/// `EventFormValidation`.
enum EventFormValidation {
    private static let urlSchemeRegex = try! NSRegularExpression(pattern: "^https?://.+", options: .caseInsensitive)

    static func validateTitle(_ title: String) -> String? {
        if title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return "Event title is required."
        }
        if title.count > Event.maxTitleLength {
            return "Title must be \(Event.maxTitleLength) characters or fewer."
        }
        return nil
    }

    static func validateDescription(_ description: String?) -> String? {
        guard let description else { return nil }
        return description.count > Event.maxDescriptionLength
            ? "Description must be \(Event.maxDescriptionLength) characters or fewer."
            : nil
    }

    static func validateDates(startAt: Date, endAt: Date?) -> String? {
        guard let endAt else { return nil }
        return endAt > startAt ? nil : "End time must be after the start time."
    }

    static func validateTicketUrl(_ url: String?) -> String? {
        guard let url, !url.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        let trimmed = url.trimmingCharacters(in: .whitespacesAndNewlines)
        let range = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)
        return urlSchemeRegex.firstMatch(in: trimmed, range: range) == nil
            ? "Ticket link must start with http:// or https://."
            : nil
    }

    static func validateCapacity(_ capacity: Int?) -> String? {
        guard let capacity else { return nil }
        return capacity <= 0 ? "Capacity must be a positive number." : nil
    }

    static func validateCost(_ cost: Cost?) -> String? {
        guard let cost else { return nil }
        switch cost.type {
        case .free, .unknown:
            return nil
        case .fixed:
            guard let minAmount = cost.minAmount else { return "Enter a price." }
            return minAmount < 0 ? "Price must not be negative." : nil
        case .range:
            guard let minAmount = cost.minAmount, let maxAmount = cost.maxAmount else {
                return "Enter both a minimum and maximum price."
            }
            if minAmount < 0 || maxAmount < 0 { return "Prices must not be negative." }
            return minAmount > maxAmount ? "Minimum price must not exceed the maximum price." : nil
        }
    }

    /// All errors for the full form, in field order; empty when the form can be submitted.
    static func validate(
        title: String, description: String?, startAt: Date, endAt: Date?,
        cost: Cost?, ticketUrl: String?, capacity: Int?
    ) -> [String] {
        [
            validateTitle(title), validateDescription(description), validateDates(startAt: startAt, endAt: endAt),
            validateCost(cost), validateTicketUrl(ticketUrl), validateCapacity(capacity),
        ].compactMap { $0 }
    }
}
