import Foundation

/// Plain-text Sharesheet summaries — no deep link is included since
/// Universal Links aren't configured yet; a raw Firestore document ID is
/// never exposed either way. Mirrors Android's
/// `feature.home.format.HomeShareTextBuilder`.
enum HomeShareTextBuilder {
    static func forEvent(_ event: Event, zone: TimeZone) -> String {
        var lines = [event.title, HomeDateTimeFormatter.startDateTime(startAt: event.startAt, zone: zone)]
        if let venue = event.venueName, !venue.isEmpty { lines.append(venue) }
        if let sourceUrl = event.sourceUrl, !sourceUrl.isEmpty { lines.append(sourceUrl) }
        lines.append("Shared from LocalBuzz")
        return lines.joined(separator: "\n")
    }

    static func forSpecial(_ special: Special, businessName: String?, zone: TimeZone) -> String {
        var lines = [special.title]
        if let businessName, !businessName.isEmpty { lines.append(businessName) }
        lines.append(HomeDateTimeFormatter.expirationLabel(expiresAt: special.expiresAt, now: Date(), zone: zone))
        lines.append("Shared from LocalBuzz")
        return lines.joined(separator: "\n")
    }

    static func forBusiness(_ business: Business) -> String {
        var lines = [business.name, business.category]
        if let website = business.websiteUrl, !website.isEmpty { lines.append(website) }
        lines.append("Shared from LocalBuzz")
        return lines.joined(separator: "\n")
    }
}
