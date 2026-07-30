import Foundation

/// Only queries the collections `ExploreSearchQuery.filters.resultTypes`
/// actually asks for, concurrently. Mirrors Android's
/// `data.repository.ExploreRepositoryImpl`.
struct ExploreRepositoryImpl: ExploreRepository {
    let searchDataSource: ExploreSearchDataSource

    func search(query: ExploreSearchQuery) async -> ExploreSearchBundle {
        let filters = query.filters
        let categoryId = filters.category

        async let events: DomainResult<NearbyQueryPage<Event>>? = filters.eventsIncluded
            ? searchDataSource.searchEvents(
                center: query.center, radiusMiles: Double(filters.radiusMiles),
                // Deliberately `flatMap` to a real matching case (or nil), not
                // `.fromValue`'s `.unknown` fallback — an unmatched category
                // id should mean "no category filter", not "filter to the
                // unknown category" (matches Android's `firstOrNull`).
                category: categoryId.flatMap { id in EventCategory.allCases.first { $0.rawValue == id } },
                limit: query.limitPerType
            )
            : nil
        async let specials: DomainResult<NearbyQueryPage<Special>>? = filters.specialsIncluded
            ? searchDataSource.searchSpecials(center: query.center, radiusMiles: Double(filters.radiusMiles), limit: query.limitPerType)
            : nil
        async let businesses: DomainResult<NearbyQueryPage<Business>>? = filters.businessesIncluded
            ? searchDataSource.searchBusinesses(
                center: query.center, radiusMiles: Double(filters.radiusMiles), category: categoryId, limit: query.limitPerType
            )
            : nil

        return await ExploreSearchBundle(events: events, specials: specials, businesses: businesses)
    }
}
