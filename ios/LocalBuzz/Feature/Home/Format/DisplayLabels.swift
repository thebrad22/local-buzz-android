import Foundation

/// Human-readable card text for domain enums that don't carry display
/// strings themselves (kept out of `Domain/Model` so the domain layer stays
/// free of presentation concerns). Mirrors Android's
/// `feature.home.component.DisplayLabels`.
enum EventCategoryDisplay {
    static func label(_ category: EventCategory) -> String {
        switch category {
        case .food: return "Food"
        case .liveMusic: return "Live Music"
        case .nightlife: return "Nightlife"
        case .sports: return "Sports"
        case .family: return "Family"
        case .outdoors: return "Outdoors"
        case .artsCulture: return "Arts & Culture"
        case .shopping: return "Shopping"
        case .community: return "Community"
        case .festival: return "Festival"
        case .wellness: return "Wellness"
        case .travel: return "Travel"
        case .other, .unknown: return "Event"
        }
    }
}

let verifiedEventStatuses: Set<EventVerificationStatus> = [.businessVerified, .adminVerified, .sourceBacked]

/// Never hides source status — shown alongside (not instead of) the
/// verified badge.
enum SourceTypeDisplay {
    static func label(_ source: SourceType) -> String? {
        switch source {
        case .business: return nil // the organizer/business name already covers this.
        case .admin: return "Added by LocalBuzz"
        case .external: return "From an external source"
        case .userSubmitted: return "Submitted by a user"
        case .unknown: return nil
        }
    }
}
