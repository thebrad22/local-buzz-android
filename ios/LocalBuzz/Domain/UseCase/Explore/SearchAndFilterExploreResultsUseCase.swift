import Foundation

/// Explore's network-fetching entry point: runs `ExploreRepository.search`
/// then delegates the in-memory filter/sort pass to `ExploreResultsBuilder`.
/// Callers that only change something `ExploreResultsBuilder` alone can
/// re-apply should call it directly against the last-fetched
/// `ExploreSearchBundle` instead of calling this again. Mirrors Android's
/// `domain.usecase.explore.SearchAndFilterExploreResultsUseCase`.
struct SearchAndFilterExploreResultsUseCase {
    let exploreRepository: ExploreRepository

    struct Result {
        let bundle: ExploreSearchBundle
        let outcome: ExploreResultsOutcome
    }

    func callAsFunction(query: ExploreSearchQuery, zone: TimeZone) async -> Result {
        let bundle = await exploreRepository.search(query: query)
        let outcome = ExploreResultsBuilder.build(bundle: bundle, query: query, zone: zone, now: Date())
        return Result(bundle: bundle, outcome: outcome)
    }
}
