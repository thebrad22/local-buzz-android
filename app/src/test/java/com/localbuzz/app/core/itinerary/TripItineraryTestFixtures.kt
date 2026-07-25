package com.localbuzz.app.core.itinerary

import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TripStatus
import java.time.LocalDate

fun testTrip(
    id: String = "trip-1",
    startDate: LocalDate = LocalDate.of(2026, 8, 1),
    endDate: LocalDate = LocalDate.of(2026, 8, 3),
    pace: TripPace = TripPace.BALANCED,
    transportMode: TransportMode = TransportMode.MIXED,
): Trip = Trip(
    id = id, schemaVersion = 1, ownerUid = "uid-1", name = "Test Trip",
    destinationLabel = "Denver, CO", destinationGeo = null, destinationGeohash = null,
    destinationCity = "Denver", destinationState = "CO", destinationCountry = "US",
    timezone = "America/Denver", startDate = startDate, endDate = endDate,
    interests = emptyList(), travelerType = null, budget = null, pace = pace, transportMode = transportMode,
    status = TripStatus.ACTIVE, createdAt = null, updatedAt = null,
)

fun testTripItem(
    id: String,
    date: LocalDate? = LocalDate.of(2026, 8, 1),
    startTime: String? = null,
    endTime: String? = null,
    isFixed: Boolean = false,
    sortOrder: Int = 0,
    eventId: String? = null,
    geo: GeoLocation? = null,
    title: String = "Item $id",
    venueName: String? = null,
): TripItem = TripItem(
    id = id, tripId = "trip-1", schemaVersion = 1, type = TripItemType.CUSTOM, eventId = eventId,
    externalEventSnapshot = null, title = title, date = date, startTime = startTime, endTime = endTime,
    timezone = null, venueName = venueName, address = null, geo = geo, costLabel = null,
    sourceType = SourceType.USER_SUBMITTED, sourceUrl = null, sourceName = null,
    verificationStatus = EventVerificationStatus.UNVERIFIED, notes = null, sortOrder = sortOrder, isFixed = isFixed,
    createdAt = null, updatedAt = null,
)
