package com.localbuzz.app.domain.usecase.explore

import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

/**
 * Explore's network-fetching entry point: runs [ExploreRepository.search]
 * for every requested [ExploreResultType], then delegates the in-memory
 * filter/sort pass to [ExploreResultsBuilder]. Callers that only change
 * something [ExploreResultsBuilder] alone can re-apply (sort, a price/date/
 * family/verified/open-now/source-backed toggle, the text query) should call
 * [ExploreResultsBuilder.build] directly against the last-fetched
 * [ExploreSearchBundle] instead of calling this again -- see that object's
 * doc comment.
 */
class SearchAndFilterExploreResultsUseCase @Inject constructor(
    private val exploreRepository: ExploreRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(query: ExploreSearchQuery, zone: ZoneId): Result {
        val bundle = exploreRepository.search(query)
        val outcome = ExploreResultsBuilder.build(bundle, query, zone, clock)
        return Result(bundle, outcome)
    }

    data class Result(val bundle: ExploreSearchBundle, val outcome: ExploreResultsOutcome)
}
