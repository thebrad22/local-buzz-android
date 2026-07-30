import Foundation

/// Onboarding's interest-preference taxonomy — stable IDs persisted in
/// `PrivateProfile.interests` (never a translated display string, per
/// `APP_SPEC.md`). Deliberately a separate taxonomy from `EventCategory`
/// (a later chunk): interests describe what a *user* likes (a fixed
/// preference list this chunk's onboarding UI needs), while `EventCategory`
/// tags what a piece of content *is* — the two may diverge over time.
/// Mirrors Android's `InterestCategory`.
enum InterestCategory: String, CaseIterable {
    case foodAndDrink = "food_drink"
    case liveMusic = "live_music"
    case nightlife
    case sports
    case family
    case outdoors
    case artsCulture = "arts_culture"
    case shopping
    case community
    case festivals
    case wellness
    case travel

    var displayName: String {
        switch self {
        case .foodAndDrink: return "Food and Drink"
        case .liveMusic: return "Live Music"
        case .nightlife: return "Nightlife"
        case .sports: return "Sports"
        case .family: return "Family"
        case .outdoors: return "Outdoors"
        case .artsCulture: return "Arts and Culture"
        case .shopping: return "Shopping"
        case .community: return "Community"
        case .festivals: return "Festivals"
        case .wellness: return "Wellness"
        case .travel: return "Travel"
        }
    }

    static func fromId(_ id: String) -> InterestCategory? { InterestCategory(rawValue: id) }
}
