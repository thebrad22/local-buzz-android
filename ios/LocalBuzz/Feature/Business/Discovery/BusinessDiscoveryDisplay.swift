import Foundation

/// Labels/icons for the discovery-specific category taxonomy and for
/// Gemini-stated hours. Mirrors Android's `feature/business/discovery/CategoryDisplay.kt`.
enum BusinessDiscoveryDisplay {
    static func categoryDisplayName(_ category: String) -> String {
        switch category {
        case "restaurant": return "Restaurant"
        case "cafe": return "Cafe"
        case "retail": return "Retail"
        case "nightlife": return "Nightlife"
        case "service": return "Service"
        case "fitness": return "Fitness"
        case "arts_culture": return "Arts & Culture"
        case "outdoors": return "Outdoors"
        case "lodging": return "Lodging"
        default: return "Other"
        }
    }

    static let radiusOptionsMiles: [Double] = [10.0, 25.0, 50.0, 100.0]

    /// No real photo source exists for discovered businesses -- a category-specific icon stands in for one.
    static func categoryIcon(_ category: String?) -> String {
        switch category {
        case "restaurant": return "fork.knife"
        case "cafe": return "cup.and.saucer.fill"
        case "retail": return "bag.fill"
        case "nightlife": return "moon.stars.fill"
        case "service": return "building.2.fill"
        case "fitness": return "figure.run"
        case "arts_culture": return "paintpalette.fill"
        case "outdoors": return "leaf.fill"
        case "lodging": return "bed.double.fill"
        default: return "building.2.fill"
        }
    }

    /// Purely a visual grouping for the placeholder tint.
    static func categoryAccent(_ category: String?) -> PlaceholderAccent {
        switch category {
        case "restaurant", "cafe", "nightlife": return .primary
        case "fitness", "outdoors": return .secondary
        case "retail", "arts_culture", "lodging": return .tertiary
        default: return .neutral
        }
    }

    /// Live open/closed label for a candidate's Gemini-stated `hours`, resolved in the device's own zone
    /// (same lossy approach the repository uses when publishing). `nil` when unknown, so the caller omits the line.
    static func openStateLabel(_ hours: DiscoveredBusinessHours?, now: Date = Date()) -> String? {
        guard let hours, !hours.weekly.isEmpty else { return nil }
        let businessHours = BusinessHours(
            timezone: TimeZone.current.identifier,
            weekly: hours.weekly.mapValues { day in
                DayHours(closed: day.closed, intervals: day.intervals.map { OpeningInterval(opensAt: $0.opensAt, closesAt: $0.closesAt) })
            }
        )
        switch BusinessHoursCalculator.currentState(businessHours, now: now) {
        case .open: return "Open now"
        case .closed: return "Closed now"
        case .hoursUnavailable: return nil
        }
    }

    private static let weekdayLabels: [(key: String, label: String)] = [
        ("monday", "Mon"), ("tuesday", "Tue"), ("wednesday", "Wed"), ("thursday", "Thu"),
        ("friday", "Fri"), ("saturday", "Sat"), ("sunday", "Sun"),
    ]

    /// One line per day the source actually stated, in weekday order -- days it never mentioned are absent, never "closed".
    static func hoursDisplayText(_ hours: DiscoveredBusinessHours) -> String {
        weekdayLabels.compactMap { entry -> String? in
            guard let day = hours.weekly[entry.key] else { return nil }
            let hoursText = (day.closed || day.intervals.isEmpty)
                ? "Closed"
                : day.intervals.map { "\($0.opensAt)–\($0.closesAt)" }.joined(separator: ", ")
            return "\(entry.label): \(hoursText)"
        }.joined(separator: "\n")
    }
}

/// This feature's mandated wording — plain-language, never a raw score, never a real LocalBuzz verification claim.
struct BusinessVerificationStatusText {
    let text: String
    let isPositive: Bool
}

extension BusinessDiscoveryVerificationStatus {
    var statusText: BusinessVerificationStatusText {
        switch self {
        case .sourceConfirmed: return BusinessVerificationStatusText(text: "Confirmed by source", isPositive: true)
        case .partialInformation, .unknown: return BusinessVerificationStatusText(text: "Some details could not be verified", isPositive: false)
        case .lowConfidence:
            return BusinessVerificationStatusText(text: "Some details could not be verified. Verify details before visiting or claiming.", isPositive: false)
        }
    }
}

enum BusinessDiscoveryStrings {
    static let informationFromSource = "Information from source"
    static let verifyBeforeClaiming = "Verify details before visiting or claiming this business."
}
