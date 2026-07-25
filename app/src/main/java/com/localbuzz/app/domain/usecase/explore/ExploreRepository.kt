package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special

/**
 * Explore's domain-facing search orchestrator. Only fetches the collections
 * [ExploreFilters.resultTypes] actually asks for -- a Businesses-only search
 * never queries `events`/`specials` -- and every collection's result is
 * independent ([ExploreSearchBundle]), matching Home's established
 * `HomeFeedBundle` pattern (`HOME_FEED.md` §2) so one collection failing
 * never fails the others.
 */
interface ExploreRepository {
    suspend fun search(query: ExploreSearchQuery): ExploreSearchBundle
}

data class ExploreSearchBundle(
    val events: DomainResult<NearbyQueryPage<Event>>? = null,
    val specials: DomainResult<NearbyQueryPage<Special>>? = null,
    val businesses: DomainResult<NearbyQueryPage<Business>>? = null,
)
