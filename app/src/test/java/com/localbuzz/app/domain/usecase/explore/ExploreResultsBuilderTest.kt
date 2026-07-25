package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special
import org.junit.Test
import java.time.Clock
import java.time.ZoneId

class ExploreResultsBuilderTest {

    private val clock = Clock.fixed(java.time.Instant.parse("2026-07-24T18:00:00Z"), ZoneId.of("UTC"))
    private val denver = ZoneId.of("America/Denver")
    private val center = com.localbuzz.app.domain.model.GeoLocation(39.7392, -104.9903)

    private fun query(
        resultTypes: Set<ExploreResultType> = ExploreResultType.entries.toSet(),
        limitPerType: Int = 30,
        searchText: String = "",
    ) = ExploreSearchQuery(
        searchText = searchText,
        filters = ExploreFilters(resultTypes = resultTypes),
        sort = ExploreSortOption.NEAREST,
        center = center,
        limitPerType = limitPerType,
    )

    @Test
    fun `no results and no failures resolves to an empty item list with all types marked succeeded`() {
        val bundle = ExploreSearchBundle(
            events = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
            specials = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
            businesses = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
        )
        val outcome = ExploreResultsBuilder.build(bundle, query(), denver, clock)
        assertThat(outcome.items).isEmpty()
        assertThat(outcome.anySucceeded).isTrue()
        assertThat(outcome.anyRequestedFailed).isFalse()
    }

    @Test
    fun `one collection failing does not blank the others -- partial failure`() {
        val eventMatch = NearbyMatch(ExploreTestFixtures.event(), 2.0)
        val bundle = ExploreSearchBundle(
            events = DomainResult.Success(NearbyQueryPage(listOf(eventMatch), isFromCache = false)),
            specials = DomainResult.Failure(DomainError.Network),
            businesses = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
        )
        val outcome = ExploreResultsBuilder.build(bundle, query(), denver, clock)
        assertThat(outcome.items).hasSize(1)
        assertThat(outcome.anySucceeded).isTrue()
        assertThat(outcome.anyRequestedFailed).isTrue()
        assertThat(outcome.firstError).isEqualTo(DomainError.Network)
    }

    @Test
    fun `a collection not requested by the current result types is never fetched or reported as failed`() {
        val bundle = ExploreSearchBundle(events = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)))
        val outcome = ExploreResultsBuilder.build(bundle, query(resultTypes = setOf(ExploreResultType.EVENTS)), denver, clock)
        assertThat(outcome.specialsState.requested).isFalse()
        assertThat(outcome.businessesState.requested).isFalse()
        assertThat(outcome.anyRequestedFailed).isFalse()
    }

    @Test
    fun `isFromCache on any collection marks the whole outcome as from cache`() {
        val bundle = ExploreSearchBundle(
            events = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = true)),
            specials = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
            businesses = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
        )
        val outcome = ExploreResultsBuilder.build(bundle, query(), denver, clock)
        assertThat(outcome.anyFromCache).isTrue()
    }

    @Test
    fun `hasMore reflects a full raw page against the requested limit, before filtering`() {
        val limit = 2
        val matches = List(limit) { NearbyMatch(ExploreTestFixtures.event(id = "e$it"), it.toDouble()) }
        val bundle = ExploreSearchBundle(events = DomainResult.Success(NearbyQueryPage(matches, isFromCache = false)))
        val outcome = ExploreResultsBuilder.build(bundle, query(resultTypes = setOf(ExploreResultType.EVENTS), limitPerType = limit), denver, clock)
        assertThat(outcome.eventsState.hasMore).isTrue()
        assertThat(outcome.hasAnyMore).isTrue()
    }

    @Test
    fun `hasMore is false when fewer raw matches than the requested limit came back`() {
        val matches = listOf(NearbyMatch(ExploreTestFixtures.event(), 1.0))
        val bundle = ExploreSearchBundle(events = DomainResult.Success(NearbyQueryPage(matches, isFromCache = false)))
        val outcome = ExploreResultsBuilder.build(bundle, query(resultTypes = setOf(ExploreResultType.EVENTS), limitPerType = 30), denver, clock)
        assertThat(outcome.eventsState.hasMore).isFalse()
    }

    @Test
    fun `the combined result list never duplicates an already-deduplicated batch`() {
        val matches = List(5) { NearbyMatch(ExploreTestFixtures.event(id = "e$it"), it.toDouble()) }
        val bundle = ExploreSearchBundle(events = DomainResult.Success(NearbyQueryPage(matches, isFromCache = false)))
        val outcome = ExploreResultsBuilder.build(bundle, query(resultTypes = setOf(ExploreResultType.EVENTS)), denver, clock)
        assertThat(outcome.items.map { it.feedItemId }.toSet()).hasSize(5)
        assertThat(outcome.items).hasSize(5)
    }

    @Test
    fun `text query filters out non-matching titles`() {
        val matches = listOf(
            NearbyMatch(ExploreTestFixtures.event(id = "jazz", title = "Jazz Night", normalizedTitle = "jazz night"), 1.0),
            NearbyMatch(ExploreTestFixtures.event(id = "rock", title = "Rock Show", normalizedTitle = "rock show"), 1.0),
        )
        val bundle = ExploreSearchBundle(events = DomainResult.Success(NearbyQueryPage(matches, isFromCache = false)))
        val outcome = ExploreResultsBuilder.build(
            bundle,
            query(resultTypes = setOf(ExploreResultType.EVENTS), searchText = "jazz"),
            denver,
            clock,
        )
        assertThat(outcome.items.map { it.feedItemId }).containsExactly("event_jazz")
    }
}
