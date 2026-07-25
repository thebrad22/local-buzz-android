package com.localbuzz.app.data.datasource.business

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.mapper.toGeoPoint
import com.localbuzz.app.data.mapper.toWriteMap
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SpecialHoursOverride
import com.localbuzz.app.domain.model.SpecialStatus
import java.time.Instant

/**
 * Write-map builders for the management operations `BusinessRepository`/
 * `EventRepository`/`SpecialRepository` don't cover today (business hours/
 * location/status updates, event/special edit-after-create/unpublish/
 * soft-delete). Not placed in `data/mapper/` since that package isn't in
 * this chunk's owned file set — these follow the exact same "hand-built
 * `Map<String, Any?>`, never a DTO passed directly to `.set()`/`.update()`"
 * convention as `BusinessMapper.kt`/`EventMapper.kt`/`SpecialMapper.kt` so
 * server-forced fields can never be smuggled in from caller input.
 *
 * Event/special *creation* deliberately reuses the existing
 * `eventCreateMap()`/`specialCreateMap()` from `data.mapper` unchanged (see
 * `BusinessManagementRepositoryImpl`) — only the document ID strategy
 * differs (client-generated, for idempotency), not the payload shape, so
 * there's no need to duplicate those map builders here too.
 */

private fun OpeningInterval.toWriteMap(): Map<String, Any?> = mapOf("opensAt" to opensAt, "closesAt" to closesAt)

private fun DayHours.toWriteMap(): Map<String, Any?> = mapOf(
    "closed" to closed,
    "intervals" to intervals.map { it.toWriteMap() },
)

private fun SpecialHoursOverride.toWriteMap(): Map<String, Any?> = mapOf(
    "date" to date,
    "closed" to closed,
    "intervals" to intervals.map { it.toWriteMap() },
)

fun BusinessHours.toWriteMap(): Map<String, Any?> = mapOf(
    "timezone" to timezone,
    "weekly" to weekly.mapValues { (_, day) -> day.toWriteMap() },
    "specialHours" to specialHours.map { it.toWriteMap() },
)

/** `hours` is not settable via `BusinessRepository.updateBusinessProfile` today — this is the only write path for it. */
fun businessHoursUpdateMap(hours: BusinessHours): Map<String, Any?> = mapOf(
    "hours" to hours.toWriteMap(),
    "updatedAt" to FieldValue.serverTimestamp(),
)

/** Category + location fields, also not covered by `updateBusinessProfile`. */
fun businessLocationUpdateMap(
    category: String?,
    address: Address?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    timezone: String?,
): Map<String, Any?> = buildMap {
    category?.let { put("category", it) }
    address?.let { put("address", it.toWriteMap()) }
    geo?.let { put("geo", it.toGeoPoint()) }
    geohash?.let { put("geohash", it) }
    city?.let { put("city", it) }
    state?.let { put("state", it) }
    country?.let { put("country", it) }
    timezone?.let { put("timezone", it) }
    put("updatedAt", FieldValue.serverTimestamp())
}

fun businessProfileCompletenessMap(score: Int): Map<String, Any?> = mapOf(
    "profileCompleteness" to score,
    "updatedAt" to FieldValue.serverTimestamp(),
)

/**
 * Business `status` transitions (draft->active "publish", active->inactive
 * "deactivate"). `firestore.rules` does **not** currently include `status`
 * in the owner/manager update allowlist for `businesses/{businessId}` — this
 * write will fail with `PERMISSION_DENIED` until that rules change lands
 * (see `feature/business/INTEGRATION_REQUIREMENTS.md`). Code-complete now so
 * it works the moment the rule is updated, with no client-side follow-up.
 */
fun businessStatusTransitionMap(status: BusinessStatus): Map<String, Any?> = buildMap {
    put("status", status.value)
    if (status == BusinessStatus.ACTIVE) put("publishedAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}

// ---- Events ----

private fun Cost.toWriteMap(): Map<String, Any?> = mapOf(
    "type" to type.value, "minAmount" to minAmount, "maxAmount" to maxAmount,
    "currency" to currency, "displayLabel" to displayLabel,
)

/** Partial edit-after-create update — every field in `firestore.rules`' owner-update allowlist for events except lifecycle fields (those go through the dedicated transition maps below). */
fun eventUpdateMap(
    organizerName: String? = null,
    title: String? = null,
    normalizedTitle: String? = null,
    description: String? = null,
    category: EventCategory? = null,
    imageUrl: String? = null,
    venueName: String? = null,
    address: Address? = null,
    geo: GeoLocation? = null,
    geohash: String? = null,
    city: String? = null,
    state: String? = null,
    country: String? = null,
    timezone: String? = null,
    startAt: Instant? = null,
    endAt: Instant? = null,
    cost: Cost? = null,
    ticketUrl: String? = null,
    familyFriendly: Boolean? = null,
    ageRestriction: String? = null,
    capacity: Int? = null,
): Map<String, Any?> = buildMap {
    organizerName?.let { put("organizerName", it) }
    title?.let { put("title", it) }
    normalizedTitle?.let { put("normalizedTitle", it) }
    description?.let { put("description", it) }
    category?.let { put("category", it.value) }
    imageUrl?.let { put("imageUrl", it) }
    venueName?.let { put("venueName", it) }
    address?.let { put("address", it.toWriteMap()) }
    geo?.let { put("geo", it.toGeoPoint()) }
    geohash?.let { put("geohash", it) }
    city?.let { put("city", it) }
    state?.let { put("state", it) }
    country?.let { put("country", it) }
    timezone?.let { put("timezone", it) }
    startAt?.let { put("startAt", Timestamp(it.epochSecond, it.nano)) }
    endAt?.let { put("endAt", Timestamp(it.epochSecond, it.nano)) }
    cost?.let { put("cost", it.toWriteMap()) }
    ticketUrl?.let { put("ticketUrl", it) }
    familyFriendly?.let { put("familyFriendly", it) }
    ageRestriction?.let { put("ageRestriction", it) }
    capacity?.let { put("capacity", it) }
    put("updatedAt", FieldValue.serverTimestamp())
}

fun eventUnpublishMap(): Map<String, Any?> = mapOf(
    "status" to EventStatus.UNPUBLISHED.value,
    "updatedAt" to FieldValue.serverTimestamp(),
)

/** Soft-delete only — `firestore.rules` denies hard `delete` on every content collection. */
fun eventSoftDeleteMap(): Map<String, Any?> = mapOf(
    "status" to EventStatus.REMOVED.value,
    "updatedAt" to FieldValue.serverTimestamp(),
)

// ---- Specials ----

fun specialUpdateMap(
    title: String? = null,
    normalizedTitle: String? = null,
    description: String? = null,
    imageUrl: String? = null,
    originalPrice: Double? = null,
    offerPrice: Double? = null,
    currency: String? = null,
    couponCode: String? = null,
    terms: String? = null,
    startsAt: Instant? = null,
    expiresAt: Instant? = null,
    redemptionUrl: String? = null,
    redemptionInstructions: String? = null,
    inStore: Boolean? = null,
    online: Boolean? = null,
    quantityCap: Int? = null,
    address: Address? = null,
    geo: GeoLocation? = null,
    geohash: String? = null,
    city: String? = null,
    state: String? = null,
    country: String? = null,
    timezone: String? = null,
): Map<String, Any?> = buildMap {
    title?.let { put("title", it) }
    normalizedTitle?.let { put("normalizedTitle", it) }
    description?.let { put("description", it) }
    imageUrl?.let { put("imageUrl", it) }
    originalPrice?.let { put("originalPrice", it) }
    offerPrice?.let { put("offerPrice", it) }
    currency?.let { put("currency", it) }
    couponCode?.let { put("couponCode", it) }
    terms?.let { put("terms", it) }
    startsAt?.let { put("startsAt", Timestamp(it.epochSecond, it.nano)) }
    expiresAt?.let { put("expiresAt", Timestamp(it.epochSecond, it.nano)) }
    redemptionUrl?.let { put("redemptionUrl", it) }
    redemptionInstructions?.let { put("redemptionInstructions", it) }
    inStore?.let { put("inStore", it) }
    online?.let { put("online", it) }
    quantityCap?.let { put("quantityCap", it) }
    address?.let { put("address", it.toWriteMap()) }
    geo?.let { put("geo", it.toGeoPoint()) }
    geohash?.let { put("geohash", it) }
    city?.let { put("city", it) }
    state?.let { put("state", it) }
    country?.let { put("country", it) }
    timezone?.let { put("timezone", it) }
    put("updatedAt", FieldValue.serverTimestamp())
}

fun specialUnpublishMap(): Map<String, Any?> = mapOf(
    "status" to SpecialStatus.UNPUBLISHED.value,
    "updatedAt" to FieldValue.serverTimestamp(),
)

fun specialSoftDeleteMap(): Map<String, Any?> = mapOf(
    "status" to SpecialStatus.REMOVED.value,
    "updatedAt" to FieldValue.serverTimestamp(),
)
