package com.localbuzz.app.feature.trips.discovery

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.core.itinerary.testTripItem
import com.localbuzz.app.data.repository.ExternalEventDiscoveryRepositoryImpl
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryCostType
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchResult
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryVerificationStatus
import com.localbuzz.app.feature.trips.FakeTripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDate

private fun testCandidate(
    candidateId: String = "cand-1",
    startAt: Instant = Instant.parse("2026-08-02T18:00:00Z"),
    sourceUrl: String = "https://example.com/event",
    verificationStatus: EventDiscoveryVerificationStatus = EventDiscoveryVerificationStatus.SOURCE_CONFIRMED,
) = DiscoveredEventCandidate(
    candidateId = candidateId,
    title = "Test Event",
    description = "A test event.",
    category = EventCategory.FESTIVAL,
    organizerName = "Test Organizer",
    venueName = "Test Venue",
    address = "123 Main St",
    latitude = 39.7392,
    longitude = -104.9903,
    startAt = startAt,
    endAt = startAt.plusSeconds(3600),
    timezone = "America/Denver",
    costType = EventDiscoveryCostType.FREE,
    minimumCost = null,
    maximumCost = null,
    currency = null,
    displayCost = "Free",
    ticketUrl = null,
    sourceUrl = sourceUrl,
    sourceName = "Test Source",
    sourceRetrievedAt = Instant.parse("2026-07-24T00:00:00Z"),
    confidence = 0.9,
    verificationStatus = verificationStatus,
    familyFriendly = true,
    ageRestriction = null,
)

private fun testQuota(used: Int = 1, limit: Int = 5) =
    EventDiscoveryQuotaState(used = used, limit = limit, remaining = limit - used, resetDate = LocalDate.of(2026, 8, 3))

@OptIn(ExperimentalCoroutinesApi::class)
class TripEventDiscoveryViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        tripRepo: FakeTripRepository,
        discoveryRepo: ExternalEventDiscoveryRepositoryImpl,
        tripId: String = "trip-1",
    ) = TripEventDiscoveryViewModel(SavedStateHandle(mapOf("tripId" to tripId)), tripRepo, discoveryRepo)

    private val destinedTrip get() = testTrip().copy(destinationGeo = GeoLocation(39.7392, -104.9903))

    @Test
    fun `search populates candidates and quota state on success`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val quota = testQuota(used = 2, limit = 5)
        whenever(discoveryRepo.searchEvents(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                EventDiscoverySearchResult(
                    status = EventDiscoveryResultStatus.OK,
                    candidates = listOf(testCandidate()),
                    message = null,
                    quota = quota,
                    fromCache = false,
                    nextCacheCursor = null,
                ),
            ),
        )
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.resultStatus).isEqualTo(EventDiscoveryResultStatus.OK)
        assertThat(state.candidates.map { it.candidateId }).containsExactly("cand-1")
        assertThat(state.quota?.used).isEqualTo(2)
        assertThat(state.isSearching).isFalse()
    }

    @Test
    fun `loading phases advance while a search is in flight and clear once it completes`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        // A real network call genuinely suspends -- stubbed with an actual (virtual-time) delay so the
        // phase-advancement job has real time to run before the call resolves, matching production. A
        // mock that resolves synchronously would let the outer coroutine race straight past the phase
        // job before it ever gets scheduled (a real bug this exact test setup caught on the first run).
        whenever(discoveryRepo.searchEvents(org.mockito.kotlin.any())).doSuspendableAnswer {
            kotlinx.coroutines.delay(10_000)
            DomainResult.Success(EventDiscoverySearchResult(EventDiscoveryResultStatus.OK, listOf(testCandidate()), null, testQuota(), false, null))
        }
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.Search)
        assertThat(viewModel.uiState.value.searchPhase).isEqualTo(EventDiscoverySearchPhase.CHECKING_CACHE)

        dispatcher.scheduler.advanceTimeBy(700)
        dispatcher.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.searchPhase).isEqualTo(EventDiscoverySearchPhase.SEARCHING_SOURCES)

        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.searchPhase).isNull()
        assertThat(viewModel.uiState.value.isSearching).isFalse()
    }

    @Test
    fun `service_not_configured status is surfaced without an error`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchEvents(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                EventDiscoverySearchResult(EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED, emptyList(), "Not set up yet.", testQuota(used = 0), false, null),
            ),
        )
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.resultStatus).isEqualTo(EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED)
        assertThat(state.searchError).isNull()
        assertThat(state.candidates).isEmpty()
    }

    @Test
    fun `an empty result is an honest no-results state, not an error`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchEvents(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                EventDiscoverySearchResult(EventDiscoveryResultStatus.EMPTY, emptyList(), "No events were found.", testQuota(), false, null),
            ),
        )
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.resultStatus).isEqualTo(EventDiscoveryResultStatus.EMPTY)
        assertThat(viewModel.uiState.value.searchError).isNull()
    }

    @Test
    fun `a quota-exceeded failure is surfaced as a searchError, not silently retried`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchEvents(org.mockito.kotlin.any())).thenReturn(DomainResult.Failure(DomainError.QuotaExceeded))
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.searchError).isEqualTo(DomainError.QuotaExceeded)
        assertThat(viewModel.uiState.value.candidates).isEmpty()
    }

    @Test
    fun `an offline (backend-unavailable) failure is surfaced honestly, not as fabricated cached results`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchEvents(org.mockito.kotlin.any())).thenReturn(DomainResult.Failure(DomainError.Offline))
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.searchError).isEqualTo(DomainError.Offline)
    }

    @Test
    fun `retrying after a failed trip load re-fetches the trip`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository()
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.tripNotFound).isTrue()

        tripRepo.seedTrip(destinedTrip)
        viewModel.onAction(TripEventDiscoveryUiAction.RetryLoadTrip)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.tripNotFound).isFalse()
        assertThat(viewModel.uiState.value.destinationLabel).isEqualTo("Denver, CO")
    }

    @Test
    fun `saving a candidate creates an EXTERNAL_EVENT trip item and marks it saved`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply {
            seedTrip(destinedTrip)
            createTripItemResult = DomainResult.Success("item-1")
        }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        val candidate = testCandidate()
        viewModel.onAction(TripEventDiscoveryUiAction.SaveCandidate(candidate))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.savedCandidateIds).contains("cand-1")
        assertThat(viewModel.isAlreadySaved(candidate)).isTrue()
    }

    @Test
    fun `a candidate matching an existing trip item's source URL is already saved, preventing a duplicate`() = runTest(dispatcher.scheduler) {
        val trip = destinedTrip
        val existingItem = testTripItem("existing").copy(sourceUrl = "https://example.com/event")
        val tripRepo = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(existingItem))
        }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        val candidate = testCandidate(sourceUrl = "https://example.com/event")
        assertThat(viewModel.isAlreadySaved(candidate)).isTrue()

        viewModel.onAction(TripEventDiscoveryUiAction.SaveCandidate(candidate))
        dispatcher.scheduler.advanceUntilIdle()

        // Never actually attempts a second create for an already-present item.
        assertThat(tripRepo.itemsById.size).isEqualTo(1)
    }

    @Test
    fun `a failed save leaves the candidate unsaved and shows a transient message`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply {
            seedTrip(destinedTrip)
            createTripItemResult = DomainResult.Failure(DomainError.Unknown())
        }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        val candidate = testCandidate()
        viewModel.onAction(TripEventDiscoveryUiAction.SaveCandidate(candidate))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.savedCandidateIds).isEmpty()
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `canSearch is false without a resolved destination`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(testTrip().copy(destinationGeo = null)) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.canSearch).isFalse()
    }

    @Test
    fun `toggling a category adds and removes it from selectedCategories`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { seedTrip(destinedTrip) }
        val discoveryRepo = mock<ExternalEventDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(tripRepo, discoveryRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripEventDiscoveryUiAction.ToggleCategory(EventCategory.FOOD))
        assertThat(viewModel.uiState.value.selectedCategories).contains(EventCategory.FOOD)

        viewModel.onAction(TripEventDiscoveryUiAction.ToggleCategory(EventCategory.FOOD))
        assertThat(viewModel.uiState.value.selectedCategories).doesNotContain(EventCategory.FOOD)
    }
}
