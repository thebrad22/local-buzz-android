import Foundation

/// Every field defaults to "no restriction" so `activeCount` (the badge next
/// to the Filters button) only counts fields the user actually changed away
/// from their default. `category` is a raw ID string — `EventCategory`'s raw
/// value for events, a free-form best-effort match for businesses; Specials
/// never match a category. Mirrors Android's
/// `domain.usecase.explore.ExploreFilters`.
struct ExploreFilters: Equatable {
    static let defaultRadiusMiles = 25
    static let presetRadiiMiles = [5, 10, 25, 50]
    static let minRadiusMiles = 1
    static let maxRadiusMiles = 100

    var resultTypes: Set<ExploreResultType> = Set(ExploreResultType.allCases)
    var category: String?
    var dateFilter: ExploreDateFilter = .any
    var radiusMiles: Int = ExploreFilters.defaultRadiusMiles
    var priceFilter: ExplorePriceFilter = .any
    var familyFriendlyOnly = false
    var verifiedOnly = false
    var includeSourceBacked = true
    var openNowOnly = false

    var eventsIncluded: Bool { resultTypes.contains(.events) }
    var specialsIncluded: Bool { resultTypes.contains(.specials) }
    var businessesIncluded: Bool { resultTypes.contains(.businesses) }
    var pricingApplies: Bool { eventsIncluded || specialsIncluded }

    var activeCount: Int {
        var count = 0
        if resultTypes != Set(ExploreResultType.allCases) { count += 1 }
        if category != nil { count += 1 }
        if dateFilter != .any { count += 1 }
        if radiusMiles != Self.defaultRadiusMiles { count += 1 }
        if priceFilter != .any, pricingApplies { count += 1 }
        if familyFriendlyOnly, eventsIncluded { count += 1 }
        if verifiedOnly, (eventsIncluded || businessesIncluded) { count += 1 }
        if !includeSourceBacked, eventsIncluded { count += 1 }
        if openNowOnly, businessesIncluded { count += 1 }
        return count
    }
}
