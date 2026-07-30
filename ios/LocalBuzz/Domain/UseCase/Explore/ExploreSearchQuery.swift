import Foundation

/// Mirrors Android's `domain.usecase.explore.ExploreSearchQuery`.
struct ExploreSearchQuery {
    static let defaultLimitPerType = 30
    static let pageStep = 20
    static let maxLimitPerType = 90

    let searchText: String
    let filters: ExploreFilters
    let sort: ExploreSortOption
    let center: GeoLocation
    var limitPerType: Int = ExploreSearchQuery.defaultLimitPerType
}
