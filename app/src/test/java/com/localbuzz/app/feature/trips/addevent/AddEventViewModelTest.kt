package com.localbuzz.app.feature.trips.addevent

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.usecase.trips.NotConfiguredExternalEventDiscoveryService
import com.localbuzz.app.feature.trips.FakeAuthRepository
import com.localbuzz.app.feature.trips.FakeTripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

private class FakeEventRepository : EventRepository {
    val eventsById = mutableMapOf<String, Event>()
    var nearbyResult: DomainResult<NearbyQueryPage<Event>> = DomainResult.Success(NearbyQueryPage(emptyList(), false))

    override suspend fun getEvent(eventId: String): DomainResult<Event> =
        eventsById[eventId]?.let { DomainResult.Success(it) } ?: DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.NotFound)

    override fun observeEvent(eventId: String) = error("not used")
    override suspend fun getSimilarEvents(eventId: String, category: EventCategory, centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = error("not used")
    override suspend fun getPublishedEventsForBusiness(businessId: String, limit: Int) = error("not used")
    override suspend fun createEvent(ownerUid: String, businessId: String?, organizerName: String?, title: String, normalizedTitle: String, description: String?, category: EventCategory, imageUrl: String?, venueName: String?, address: Address?, geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?, startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?, familyFriendly: Boolean?, ageRestriction: String?, capacity: Int?) = error("not used")
    override suspend fun createDiscoveredEvent(ownerUid: String, title: String, normalizedTitle: String, description: String?, category: EventCategory, organizerName: String?, venueName: String?, geo: GeoLocation, geohash: String, city: String?, state: String?, country: String?, startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?, sourceUrl: String, sourceName: String, confidence: Double) = error("not used")
    override suspend fun publishEvent(eventId: String) = error("not used")
    override suspend fun cancelEvent(eventId: String) = error("not used")
    override suspend fun queryPublishedEventsNear(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: EventCategory?, limit: Int) = nearbyResult
}

private class FakeSavedItemRepository : SavedItemRepository {
    var savedItemsResult: DomainResult<List<SavedItem>> = DomainResult.Success(emptyList())
    override suspend fun saveItem(uid: String, entityType: SavedItemEntityType, entityId: String) = error("not used")
    override suspend fun unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String) = error("not used")
    override fun observeSavedItems(uid: String) = MutableStateFlow(savedItemsResult)
}

private fun testEvent(id: String, startAt: Instant = Instant.parse("2026-08-02T18:00:00Z")) = Event(
    id = id, schemaVersion = 1, ownerUid = "biz-owner", businessId = "biz-1", organizerName = null,
    title = "Event $id", normalizedTitle = "event $id", description = null, category = EventCategory.FOOD,
    imageUrl = null, venueName = "Test Venue", address = null, geo = GeoLocation(39.7, -104.9), geohash = "9xj",
    city = "Denver", state = "CO", country = "US", timezone = "America/Denver", startAt = startAt, endAt = null,
    recurrence = null, cost = null, ticketUrl = null, familyFriendly = null, ageRestriction = null, capacity = null,
    sourceType = SourceType.BUSINESS, sourceUrl = null, sourceName = null, sourceRetrievedAt = null, sourceConfidence = null,
    verificationStatus = EventVerificationStatus.BUSINESS_VERIFIED, status = EventStatus.PUBLISHED, sponsored = false,
    popularityScore = 0.0, createdAt = null, updatedAt = null, publishedAt = null, cancelledAt = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AddEventViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        tripRepo: FakeTripRepository,
        eventRepo: FakeEventRepository = FakeEventRepository(),
        savedRepo: FakeSavedItemRepository = FakeSavedItemRepository(),
        tripId: String = "trip-1",
        uid: String? = "uid-1",
    ) = AddEventViewModel(
        SavedStateHandle(mapOf("tripId" to tripId)), tripRepo, eventRepo, savedRepo, FakeAuthRepository(uid), NotConfiguredExternalEventDiscoveryService(),
    )

    @Test
    fun `no destination geo means no nearby events are fetched, and this is surfaced honestly`() = runTest(dispatcher.scheduler) {
        val trip = testTrip().copy(destinationGeo = null)
        val tripRepo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = buildViewModel(tripRepo, tripId = trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.destinationConfigured).isFalse()
        assertThat(viewModel.uiState.value.nearbyEvents).isEmpty()
    }

    @Test
    fun `nearby events published near the destination are listed`() = runTest(dispatcher.scheduler) {
        val trip = testTrip().copy(destinationGeo = GeoLocation(39.7, -104.9))
        val event = testEvent("event-1")
        val tripRepo = FakeTripRepository().apply { seedTrip(trip) }
        val eventRepo = FakeEventRepository().apply { nearbyResult = DomainResult.Success(NearbyQueryPage(listOf(NearbyMatch(event, 1.0)), false)) }
        val viewModel = buildViewModel(tripRepo, eventRepo, tripId = trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.nearbyEvents.map { it.id }).containsExactly("event-1")
    }

    @Test
    fun `the external-discovery status always reports NOT_CONFIGURED this chunk`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val tripRepo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = buildViewModel(tripRepo, tripId = trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.discoveryResult?.status).isEqualTo(com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryStatus.NOT_CONFIGURED)
    }

    @Test
    fun `adding an event creates a LOCAL_EVENT trip item and marks it added`() = runTest(dispatcher.scheduler) {
        val trip = testTrip().copy(destinationGeo = GeoLocation(39.7, -104.9))
        val event = testEvent("event-1")
        val tripRepo = FakeTripRepository().apply { seedTrip(trip); createTripItemResult = DomainResult.Success("item-1") }
        val eventRepo = FakeEventRepository().apply { nearbyResult = DomainResult.Success(NearbyQueryPage(listOf(NearbyMatch(event, 1.0)), false)) }
        val viewModel = buildViewModel(tripRepo, eventRepo, tripId = trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AddEventUiAction.AddEvent(event))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.addedEventIds).contains("event-1")
    }

    @Test
    fun `an event already in the trip cannot be added again`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val existingItem = com.localbuzz.app.core.itinerary.testTripItem("existing", eventId = "event-1")
        val tripRepo = FakeTripRepository().apply { seedTrip(trip); seedItems(trip.id, listOf(existingItem)) }
        val viewModel = buildViewModel(tripRepo, tripId = trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.addedEventIds).contains("event-1")
    }
}
