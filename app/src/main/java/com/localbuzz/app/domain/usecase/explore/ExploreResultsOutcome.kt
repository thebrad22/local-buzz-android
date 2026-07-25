package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.feature.home.model.FeedItem

/** Per-collection fetch state -- independent of the other two collections,
 * matching `HOME_FEED.md` §7's "one collection failing never fails the
 * others" precedent. [hasMore] reflects the *raw* fetched-match count
 * against the requested [ExploreSearchQuery.limitPerType] (before any
 * in-memory filter trims it) -- there may be more underlying documents even
 * if the post-filter, on-screen count is small; see `EXPLORE.md` §pagination. */
data class ExploreTypeFetchState(
    val requested: Boolean,
    val succeeded: Boolean,
    val isFromCache: Boolean,
    val hasMore: Boolean,
    val error: DomainError? = null,
)

data class ExploreResultsOutcome(
    val items: List<FeedItem>,
    val eventsState: ExploreTypeFetchState,
    val specialsState: ExploreTypeFetchState,
    val businessesState: ExploreTypeFetchState,
) {
    val anySucceeded: Boolean get() = eventsState.succeeded || specialsState.succeeded || businessesState.succeeded
    val anyFromCache: Boolean get() = eventsState.isFromCache || specialsState.isFromCache || businessesState.isFromCache
    val anyRequestedFailed: Boolean get() = listOf(eventsState, specialsState, businessesState)
        .any { it.requested && !it.succeeded }
    val firstError: DomainError? get() = eventsState.error ?: specialsState.error ?: businessesState.error
    val hasAnyMore: Boolean get() = eventsState.hasMore || specialsState.hasMore || businessesState.hasMore
}
