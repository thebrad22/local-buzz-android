import Foundation

/// The three content kinds Explore can search across. Mirrors Android's
/// `domain.usecase.explore.ExploreResultType`.
enum ExploreResultType: String, CaseIterable {
    case events, specials, businesses

    var label: String {
        switch self {
        case .events: return "Events"
        case .specials: return "Specials"
        case .businesses: return "Businesses"
        }
    }
}
