package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.TripDto
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.domain.model.TransportMode
import java.time.LocalDate

fun TripDto.toDomain(): Trip = Trip(
    id = id,
    schemaVersion = schemaVersion,
    ownerUid = ownerUid,
    name = name,
    destinationLabel = destinationLabel,
    destinationGeo = destinationGeo?.toGeoLocation(),
    destinationGeohash = destinationGeohash,
    destinationCity = destinationCity,
    destinationState = destinationState,
    destinationCountry = destinationCountry,
    timezone = timezone,
    startDate = LocalDate.parse(startDate),
    endDate = LocalDate.parse(endDate),
    interests = interests,
    travelerType = travelerType,
    budget = budget,
    pace = TripPace.fromValue(pace),
    transportMode = TransportMode.fromValue(transportMode),
    status = TripStatus.fromValue(status),
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
)

/** `ownerUid` is always the authenticated caller — never taken as a parameter that could name someone else (SECURITY.md). */
fun tripCreateMap(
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
): Map<String, Any?> {
    require(name.isNotBlank() && name.length <= Trip.MAX_NAME_LENGTH) { "name must be 1..${Trip.MAX_NAME_LENGTH} characters" }
    require(!endDate.isBefore(startDate)) { "endDate must be on or after startDate" }
    require(interests.size <= Trip.MAX_INTERESTS) { "interests must have at most ${Trip.MAX_INTERESTS} entries" }

    return mapOf(
        "schemaVersion" to TripDto.CURRENT_SCHEMA_VERSION,
        "ownerUid" to ownerUid,
        "name" to name,
        "destinationLabel" to destinationLabel,
        "destinationGeo" to destinationGeo?.toGeoPoint(),
        "destinationGeohash" to destinationGeohash,
        "destinationCity" to destinationCity,
        "destinationState" to destinationState,
        "destinationCountry" to destinationCountry,
        "timezone" to timezone,
        "startDate" to startDate.toString(),
        "endDate" to endDate.toString(),
        "interests" to interests,
        "travelerType" to travelerType,
        "budget" to budget,
        "pace" to pace.value,
        "transportMode" to transportMode.value,
        "status" to TripStatus.ACTIVE.value,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

/** Same validation as [tripCreateMap], minus the fields that are never re-set on update (`ownerUid`, `schemaVersion`, `createdAt`). */
fun tripUpdateMap(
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
): Map<String, Any?> {
    require(name.isNotBlank() && name.length <= Trip.MAX_NAME_LENGTH) { "name must be 1..${Trip.MAX_NAME_LENGTH} characters" }
    require(!endDate.isBefore(startDate)) { "endDate must be on or after startDate" }
    require(interests.size <= Trip.MAX_INTERESTS) { "interests must have at most ${Trip.MAX_INTERESTS} entries" }

    return mapOf(
        "name" to name,
        "destinationLabel" to destinationLabel,
        "destinationGeo" to destinationGeo?.toGeoPoint(),
        "destinationGeohash" to destinationGeohash,
        "destinationCity" to destinationCity,
        "destinationState" to destinationState,
        "destinationCountry" to destinationCountry,
        "timezone" to timezone,
        "startDate" to startDate.toString(),
        "endDate" to endDate.toString(),
        "interests" to interests,
        "travelerType" to travelerType,
        "budget" to budget,
        "pace" to pace.value,
        "transportMode" to transportMode.value,
        "status" to status.value,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
