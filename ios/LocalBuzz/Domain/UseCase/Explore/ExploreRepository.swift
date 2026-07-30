import Foundation

/// Explore's domain-facing search orchestrator. Only fetches the collections
/// `ExploreFilters.resultTypes` actually asks for — a Businesses-only search
/// never queries events/specials — and every collection's result is
/// independent (`ExploreSearchBundle`), so one collection failing never
/// fails the others. Mirrors Android's `domain.usecase.explore.ExploreRepository`.
protocol ExploreRepository {
    func search(query: ExploreSearchQuery) async -> ExploreSearchBundle
}

struct ExploreSearchBundle {
    var events: DomainResult<NearbyQueryPage<Event>>?
    var specials: DomainResult<NearbyQueryPage<Special>>?
    var businesses: DomainResult<NearbyQueryPage<Business>>?
}
