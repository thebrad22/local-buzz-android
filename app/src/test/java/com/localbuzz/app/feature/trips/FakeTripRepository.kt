package com.localbuzz.app.feature.trips

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.ExternalEventSnapshot
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.repository.TripRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Hand-written in-memory fake, matching this codebase's existing test-fake convention (e.g. `feature.business.FakeBusinessRepository`) — no Mockito/MockK here. */
class FakeTripRepository : TripRepository {

    val tripsFlow = MutableStateFlow<DomainResult<CachedValue<List<Trip>>>>(DomainResult.Success(CachedValue(emptyList(), false)))
    val itemsByTripFlow = mutableMapOf<String, MutableStateFlow<DomainResult<CachedValue<List<TripItem>>>>>()
    val tripsById = mutableMapOf<String, Trip>()
    val itemsById = mutableMapOf<String, TripItem>()

    var createTripResult: DomainResult<String> = DomainResult.Success("new-trip-id")
    var updateTripResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var deleteTripResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var createTripItemResult: DomainResult<String> = DomainResult.Success("new-item-id")
    var updateTripItemResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var deleteTripItemResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var batchUpdateSortOrdersResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val batchUpdateSortOrdersCalls = mutableListOf<List<Pair<String, Int>>>()

    fun itemsFlow(tripId: String) = itemsByTripFlow.getOrPut(tripId) { MutableStateFlow(DomainResult.Success(CachedValue(emptyList(), false))) }

    fun seedTrip(trip: Trip) {
        tripsById[trip.id] = trip
    }

    fun seedItems(tripId: String, items: List<TripItem>) {
        items.forEach { itemsById[it.id] = it }
        itemsFlow(tripId).value = DomainResult.Success(CachedValue(items, false))
    }

    override suspend fun getTrip(tripId: String): DomainResult<Trip> =
        tripsById[tripId]?.let { DomainResult.Success(it) } ?: DomainResult.Failure(DomainError.NotFound)

    override fun observeTrip(tripId: String) = tripsFlow.map { result ->
        result.let {
            when (it) {
                is DomainResult.Success -> {
                    val trip = tripsById[tripId] ?: it.value.value.firstOrNull { t -> t.id == tripId }
                    if (trip != null) DomainResult.Success(CachedValue(trip, it.value.isFromCache)) else DomainResult.Failure(DomainError.NotFound)
                }
                is DomainResult.Failure -> DomainResult.Failure(it.error)
            }
        }
    }

    override fun observeUserTrips(uid: String) = tripsFlow

    override suspend fun createTrip(
        ownerUid: String, name: String, destinationLabel: String?, destinationGeo: GeoLocation?, destinationGeohash: String?,
        destinationCity: String?, destinationState: String?, destinationCountry: String?, timezone: String?,
        startDate: LocalDate, endDate: LocalDate, interests: List<String>, travelerType: String?, budget: String?,
        pace: TripPace, transportMode: TransportMode,
    ): DomainResult<String> = createTripResult

    override suspend fun updateTrip(
        tripId: String, name: String, destinationLabel: String?, destinationGeo: GeoLocation?, destinationGeohash: String?,
        destinationCity: String?, destinationState: String?, destinationCountry: String?, timezone: String?,
        startDate: LocalDate, endDate: LocalDate, interests: List<String>, travelerType: String?, budget: String?,
        pace: TripPace, transportMode: TransportMode, status: TripStatus,
    ): DomainResult<Unit> = updateTripResult

    override suspend fun deleteTrip(tripId: String): DomainResult<Unit> = deleteTripResult

    override fun observeTripItems(tripId: String) = itemsFlow(tripId)

    override suspend fun getTripItems(tripId: String): DomainResult<List<TripItem>> =
        (itemsFlow(tripId).value as? DomainResult.Success)?.let { DomainResult.Success(it.value.value) } ?: DomainResult.Success(emptyList())

    override suspend fun getTripItem(tripId: String, itemId: String): DomainResult<TripItem> =
        itemsById[itemId]?.let { DomainResult.Success(it) } ?: DomainResult.Failure(DomainError.NotFound)

    override suspend fun createTripItem(
        tripId: String, type: TripItemType, eventId: String?, externalEventSnapshot: ExternalEventSnapshot?, title: String,
        date: LocalDate?, startTime: String?, endTime: String?, timezone: String?, venueName: String?, address: Address?,
        geo: GeoLocation?, costLabel: String?, sourceType: SourceType, sourceUrl: String?, sourceName: String?,
        notes: String?, sortOrder: Int, isFixed: Boolean,
    ): DomainResult<String> = createTripItemResult

    override suspend fun updateTripItem(
        tripId: String, itemId: String, title: String, date: LocalDate?, startTime: String?, endTime: String?,
        timezone: String?, venueName: String?, address: Address?, geo: GeoLocation?, costLabel: String?,
        notes: String?, isFixed: Boolean,
    ): DomainResult<Unit> = updateTripItemResult

    override suspend fun deleteTripItem(tripId: String, itemId: String): DomainResult<Unit> = deleteTripItemResult

    override suspend fun batchUpdateSortOrders(tripId: String, sortOrders: List<Pair<String, Int>>): DomainResult<Unit> {
        batchUpdateSortOrdersCalls += sortOrders
        if (batchUpdateSortOrdersResult is DomainResult.Success) {
            sortOrders.forEach { (itemId, sortOrder) ->
                itemsById[itemId]?.let { itemsById[itemId] = it.copy(sortOrder = sortOrder) }
            }
            val current = (itemsFlow(tripId).value as? DomainResult.Success)?.value?.value.orEmpty()
            val updated = current.map { item -> sortOrders.firstOrNull { it.first == item.id }?.let { item.copy(sortOrder = it.second) } ?: item }
            itemsFlow(tripId).value = DomainResult.Success(CachedValue(updated, false))
        }
        return batchUpdateSortOrdersResult
    }
}
