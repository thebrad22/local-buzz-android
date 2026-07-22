package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.ExternalEventSnapshot
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TransportMode
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface TripRepository {
    suspend fun getTrip(tripId: String): DomainResult<Trip>
    fun observeUserTrips(uid: String): Flow<DomainResult<List<Trip>>>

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

    fun observeTripItems(tripId: String): Flow<DomainResult<List<TripItem>>>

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
        address: com.localbuzz.app.domain.model.Address?,
        geo: GeoLocation?,
        costLabel: String?,
        sourceType: SourceType,
        sourceUrl: String?,
        sourceName: String?,
        notes: String?,
        sortOrder: Int,
        isFixed: Boolean,
    ): DomainResult<String>
}
