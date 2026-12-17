import Foundation

/// Registration-form category taxonomy — deliberately the same string
/// vocabulary as `EventCategory`, so a business matches Home's category chips.
/// Mirrors Android's `BusinessCategory`.
enum BusinessCategory: CaseIterable, Equatable {
    case food, liveMusic, nightlife, sports, family, outdoors, artsCulture
    case shopping, community, festival, wellness, travel, other

    var value: String {
        switch self {
        case .food: return "food"
        case .liveMusic: return "live_music"
        case .nightlife: return "nightlife"
        case .sports: return "sports"
        case .family: return "family"
        case .outdoors: return "outdoors"
        case .artsCulture: return "arts_culture"
        case .shopping: return "shopping"
        case .community: return "community"
        case .festival: return "festival"
        case .wellness: return "wellness"
        case .travel: return "travel"
        case .other: return "other"
        }
    }

    var displayName: String {
        switch self {
        case .food: return "Food & Dining"
        case .liveMusic: return "Live Music"
        case .nightlife: return "Nightlife"
        case .sports: return "Sports & Recreation"
        case .family: return "Family"
        case .outdoors: return "Outdoors"
        case .artsCulture: return "Arts & Culture"
        case .shopping: return "Shopping & Retail"
        case .community: return "Community"
        case .festival: return "Festival & Events"
        case .wellness: return "Health & Wellness"
        case .travel: return "Travel & Lodging"
        case .other: return "Other"
        }
    }

    static func fromValue(_ value: String?) -> BusinessCategory? {
        allCases.first { $0.value == value }
    }
}
