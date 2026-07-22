package com.localbuzz.app.data.mapper

import com.google.firebase.Timestamp
import com.google.firebase.firestore.GeoPoint
import com.localbuzz.app.data.dto.AddressDto
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.GeoLocation
import java.time.Instant

/**
 * Cross-cutting DTO <-> domain conversions shared by every entity mapper.
 *
 * Note: `com.google.firebase.Timestamp` already has a built-in
 * `.toInstant(): Instant` member — do not shadow it with an extension here.
 */

fun Instant.toFirebaseTimestamp(): Timestamp = Timestamp(epochSecond, nano)

fun GeoPoint.toGeoLocation(): GeoLocation = GeoLocation(latitude, longitude)

fun GeoLocation.toGeoPoint(): GeoPoint = GeoPoint(latitude, longitude)

fun AddressDto.toDomain(): Address = Address(
    line1 = line1,
    line2 = line2,
    city = city,
    state = state,
    postalCode = postalCode,
    country = country,
)

fun Address.toDto(): AddressDto = AddressDto(
    line1 = line1,
    line2 = line2,
    city = city,
    state = state,
    postalCode = postalCode,
    country = country,
)

/** Explicit map form for use inside a create/update write map (nested object field). */
fun Address.toWriteMap(): Map<String, Any?> = mapOf(
    "line1" to line1,
    "line2" to line2,
    "city" to city,
    "state" to state,
    "postalCode" to postalCode,
    "country" to country,
)
