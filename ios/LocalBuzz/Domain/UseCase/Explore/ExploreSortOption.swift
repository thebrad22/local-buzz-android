import Foundation

/// `appliesTo` is what lets the sort menu hide options that make no sense
/// for the currently-selected result types (e.g. `.priceLowToHigh` never
/// shows for a Businesses-only search). Mirrors Android's
/// `domain.usecase.explore.ExploreSortOption`.
enum ExploreSortOption: String, CaseIterable {
    case recommended, soonest, nearest, mostPopular, newest, priceLowToHigh

    var label: String {
        switch self {
        case .recommended: return "Recommended"
        case .soonest: return "Soonest"
        case .nearest: return "Nearest"
        case .mostPopular: return "Most Popular"
        case .newest: return "Newest"
        case .priceLowToHigh: return "Price: Low to High"
        }
    }

    var appliesTo: Set<ExploreResultType> {
        switch self {
        case .recommended, .nearest, .mostPopular, .newest:
            return Set(ExploreResultType.allCases)
        case .soonest, .priceLowToHigh:
            return [.events, .specials]
        }
    }

    static func availableFor(_ resultTypes: Set<ExploreResultType>) -> [ExploreSortOption] {
        allCases.filter { option in !option.appliesTo.isDisjoint(with: resultTypes) }
    }
}
