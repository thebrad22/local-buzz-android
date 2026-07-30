import Foundation

/// Detail-screen share-sheet text — a superset of `HomeShareTextBuilder`'s
/// card-share text: includes the centralized LocalBuzz deep link
/// (`DEEP_LINKS.md`) and states cancelled/expired status explicitly. Never
/// includes a raw Firestore document ID outside the controlled
/// `localbuzz.app/...` link. Mirrors Android's `DetailShareTextBuilder`.
enum DetailShareTextBuilder {
    static func forEvent(_ event: Event, zone: TimeZone) -> String {
        var lines: [String] = [event.title]
        if event.status == .cancelled { lines.append("This event has been cancelled.") }
        if event.status == .expired { lines.append("This event has ended.") }
        lines.append(HomeDateTimeFormatter.startDateTime(startAt: event.startAt, zone: zone))
        if let venue = event.venueName, !venue.trimmingCharacters(in: .whitespaces).isEmpty { lines.append(venue) }
        lines.append(LocalBuzzDeepLinks.eventUrl(event.id))
        if let source = event.sourceUrl, !source.trimmingCharacters(in: .whitespaces).isEmpty { lines.append(source) }
        lines.append("Shared from LocalBuzz")
        return lines.joined(separator: "\n")
    }

    static func forSpecial(_ special: Special, businessName: String?, zone: TimeZone, now: Date = Date()) -> String {
        var lines: [String] = [special.title]
        if let businessName, !businessName.trimmingCharacters(in: .whitespaces).isEmpty { lines.append(businessName) }
        if special.status == .expired || special.expiresAt <= now {
            lines.append("This offer has expired.")
        } else {
            lines.append(SpecialExpirationFormatter.format(expiresAt: special.expiresAt, now: now, zone: zone))
        }
        if let code = special.couponCode, !code.trimmingCharacters(in: .whitespaces).isEmpty { lines.append("Code: \(code)") }
        lines.append(LocalBuzzDeepLinks.specialUrl(special.id))
        if let url = special.redemptionUrl, !url.trimmingCharacters(in: .whitespaces).isEmpty { lines.append(url) }
        lines.append("Shared from LocalBuzz")
        return lines.joined(separator: "\n")
    }

    static func forBusiness(_ business: Business) -> String {
        var lines: [String] = [business.name, business.category, LocalBuzzDeepLinks.businessUrl(business.id)]
        if let url = business.websiteUrl, !url.trimmingCharacters(in: .whitespaces).isEmpty { lines.append(url) }
        lines.append("Shared from LocalBuzz")
        return lines.joined(separator: "\n")
    }
}
