package com.localbuzz.app.domain.repository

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
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface TripRepository {
    suspend fun getTrip(tripId: String): DomainResult<Trip>

    /** Real-time single-trip observation ([CachedValue.isFromCache] drives Trip detail's offline label) — Chunk D (Trips). */
    fun observeTrip(tripId: String): Flow<DomainResult<CachedValue<Trip>>>

    fun observeUserTrips(uid: String): Flow<DomainResult<CachedValue<List<Trip>>>>

    suspend fun createTrip(
        ownerUid: String,
        name: String,
        destinationLabel: String?,
        destinationGeo: GeoLocation?,
        destinationGeohash: String?,
        destinationCity: String?,
        destinationState: String?,
        destinationCountry: String?,
        timezone: String?,
        startDate: LocalDate,
        endDate: LocalDate,
        interests: List<String>,
        travelerType: String?,
        budget: String?,
        pace: TripPace,
        transportMode: TransportMode,
    ): DomainResult<String>

    suspend fun updateTrip(
        tripId: String,
        name: String,
        destinationLabel: String?,
        destinationGeo: GeoLocation?,
        destinationGeohash: String?,
        destinationCity: String?,
        destinationState: String?,
        destinationCountry: String?,
        timezone: String?,
        startDate: LocalDate,
        endDate: LocalDate,
        interests: List<String>,
        travelerType: String?,
        budget: String?,
        pace: TripPace,
        transportMode: TransportMode,
        status: TripStatus,
    ): DomainResult<Unit>

    suspend fun deleteTrip(tripId: String): DomainResult<Unit>

    fun observeTripItems(tripId: String): Flow<DomainResult<CachedValue<List<TripItem>>>>

    /** One-shot fetch — used by the Trips list screen's per-trip summary (item count, next activity, conflict indicator), where a live listener per trip card would be unnecessary overhead. */
    suspend fun getTripItems(tripId: String): DomainResult<List<TripItem>>

    suspend fun getTripItem(tripId: String, itemId: String): DomainResult<TripItem>

    suspend fun createTripItem(
        tripId: String,
        type: TripItemType,
        eventId: String?,
        externalEventSnapshot: ExternalEventSnapshot?,
        title: String,
        date: LocalDate?,
        startTime: String?,
        endTime: String?,
        timezone: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        costLabel: String?,
        sourceType: SourceType,
        sourceUrl: String?,
        sourceName: String?,
        notes: String?,
        sortOrder: Int,
        isFixed: Boolean,
    ): DomainResult<String>

    suspend fun updateTripItem(
        tripId: String,
        itemId: String,
        title: String,
        date: LocalDate?,
        startTime: String?,
        endTime: String?,
        timezone: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        costLabel: String?,
        notes: String?,
        isFixed: Boolean,
    ): DomainResult<Unit>

    suspend fun deleteTripItem(tripId: String, itemId: String): DomainResult<Unit>

    /** Single batched write for every `(itemId, sortOrder)` pair — used by manual
     * reorder and by applying/undoing a Basic Optimization proposal, so a
     * multi-item reorder is never one Firestore write per item change. */
    suspend fun batchUpdateSortOrders(tripId: String, sortOrders: List<Pair<String, Int>>): DomainResult<Unit>
}
