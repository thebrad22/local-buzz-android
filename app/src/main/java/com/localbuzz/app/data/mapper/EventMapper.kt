package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.CostDto
import com.localbuzz.app.data.dto.EventDto
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import java.time.Instant

private fun CostDto.toDomain() = Cost(CostType.fromValue(type), minAmount, maxAmount, currency, displayLabel)
private fun Cost.toDto() = CostDto(type.value, minAmount, maxAmount, currency, displayLabel)
private fun Cost.toWriteMap(): Map<String, Any?> = mapOf(
    "type" to type.value, "minAmount" to minAmount, "maxAmount" to maxAmount,
    "currency" to currency, "displayLabel" to displayLabel,
)

fun EventDto.toDomain(): Event = Event(
    id = id,
    schemaVersion = schemaVersion,
    ownerUid = ownerUid,
    businessId = businessId,
    organizerName = organizerName,
    title = title,
    normalizedTitle = normalizedTitle,
    description = description,
    category = EventCategory.fromValue(category),
    imageUrl = imageUrl,
    venueName = venueName,
    address = address?.toDomain(),
    geo = geo?.toGeoLocation(),
    geohash = geohash,
    city = city,
    state = state,
    country = country,
    timezone = timezone,
    startAt = requireNotNull(startAt) { "Event $id is missing required startAt" }.toInstant(),
    endAt = endAt?.toInstant(),
    recurrence = recurrence,
    cost = cost?.toDomain(),
    ticketUrl = ticketUrl,
    familyFriendly = familyFriendly,
    ageRestriction = ageRestriction,
    capacity = capacity?.toInt(),
    sourceType = SourceType.fromValue(sourceType),
    sourceUrl = sourceUrl,
    sourceName = sourceName,
    sourceRetrievedAt = sourceRetrievedAt?.toInstant(),
    sourceConfidence = sourceConfidence,
    verificationStatus = EventVerificationStatus.fromValue(verificationStatus),
    status = EventStatus.fromValue(status),
    sponsored = sponsored,
    popularityScore = popularityScore,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    publishedAt = publishedAt?.toInstant(),
    cancelledAt = cancelledAt?.toInstant(),
)

/**
 * Fields a business owner/manager may set when drafting a new event.
 * `sourceType`/`sourceUrl`/`sourceName`/`sourceConfidence`/`verificationStatus`/
 * `sponsored`/`popularityScore` are always forced to their client-safe
 * defaults here — never taken from caller input (SECURITY.md).
 */
fun eventCreateMap(
    ownerUid: String,
    businessId: String?,
    organizerName: String?,
    title: String,
    normalizedTitle: String,
    description: String?,
    category: com.localbuzz.app.domain.model.EventCategory,
    imageUrl: String?,
    venueName: String?,
    address: Address?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    timezone: String?,
    startAt: Instant,
    endAt: Instant?,
    cost: Cost?,
    ticketUrl: String?,
    familyFriendly: Boolean?,
    ageRestriction: String?,
    capacity: Int?,
): Map<String, Any?> {
    require(title.isNotBlank() && title.length <= Event.MAX_TITLE_LENGTH) {
        "title must be 1..${Event.MAX_TITLE_LENGTH} characters"
    }
    require(description == null || description.length <= Event.MAX_DESCRIPTION_LENGTH) {
        "description must be at most ${Event.MAX_DESCRIPTION_LENGTH} characters"
    }
    if (endAt != null) {
        require(endAt.isAfter(startAt)) { "endAt must be after startAt" }
    }
    ticketUrl?.let { requireApprovedUrlScheme(it) }

    return mapOf(
        "schemaVersion" to EventDto.CURRENT_SCHEMA_VERSION,
        "ownerUid" to ownerUid,
        "businessId" to businessId,
        "organizerName" to organizerName,
        "title" to title,
        "normalizedTitle" to normalizedTitle,
        "description" to description,
        "category" to category.value,
        "imageUrl" to imageUrl,
        "venueName" to venueName,
        "address" to address?.toWriteMap(),
        "geo" to geo?.toGeoPoint(),
        "geohash" to geohash,
        "city" to city,
        "state" to state,
        "country" to country,
        "timezone" to timezone,
        "startAt" to com.google.firebase.Timestamp(startAt.epochSecond, startAt.nano),
        "endAt" to endAt?.let { com.google.firebase.Timestamp(it.epochSecond, it.nano) },
        "recurrence" to null,
        "cost" to cost?.toWriteMap(),
        "ticketUrl" to ticketUrl,
        "familyFriendly" to familyFriendly,
        "ageRestriction" to ageRestriction,
        "capacity" to capacity,
        "sourceType" to SourceType.BUSINESS.value,
        "sourceUrl" to null,
        "sourceName" to null,
        "sourceRetrievedAt" to null,
        "sourceConfidence" to null,
        "verificationStatus" to EventVerificationStatus.UNVERIFIED.value,
        "status" to EventStatus.DRAFT.value,
        "sponsored" to false,
        "popularityScore" to 0.0,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "publishedAt" to null,
        "cancelledAt" to null,
    )
}

/**
 * A Gemini-discovered event, auto-published straight to `status = 'published'`
 * (skipping the normal draft/verification gate) so it appears in Home/Explore
 * without a claim step -- mirrors [com.localbuzz.app.data.mapper.businessDiscoveryCreateMap]'s
 * reasoning and known gaps exactly, adapted for events. `sourceType` is
 * [SourceType.EXTERNAL]; `source = "gemini_discovery"` is the extra field
 * `firestore.rules`' discovery branch keys off of (parallel to businesses').
 */
fun eventDiscoveryCreateMap(
    ownerUid: String,
    title: String,
    normalizedTitle: String,
    description: String?,
    category: EventCategory,
    organizerName: String?,
    venueName: String?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    startAt: Instant,
    endAt: Instant?,
    cost: Cost?,
    ticketUrl: String?,
    sourceUrl: String,
    sourceName: String,
    confidence: Double,
): Map<String, Any?> {
    require(title.isNotBlank() && title.length <= Event.MAX_TITLE_LENGTH) {
        "title must be 1..${Event.MAX_TITLE_LENGTH} characters"
    }
    require(description == null || description.length <= Event.MAX_DESCRIPTION_LENGTH) {
        "description must be at most ${Event.MAX_DESCRIPTION_LENGTH} characters"
    }
    if (endAt != null) {
        require(endAt.isAfter(startAt)) { "endAt must be after startAt" }
    }

    return mapOf(
        "schemaVersion" to EventDto.CURRENT_SCHEMA_VERSION,
        "ownerUid" to ownerUid,
        "businessId" to null,
        "organizerName" to organizerName,
        "title" to title,
        "normalizedTitle" to normalizedTitle,
        "description" to description,
        "category" to category.value,
        "imageUrl" to null,
        "venueName" to venueName,
        "address" to null,
        "geo" to geo?.toGeoPoint(),
        "geohash" to geohash,
        "city" to city,
        "state" to state,
        "country" to country,
        "timezone" to null,
        "startAt" to com.google.firebase.Timestamp(startAt.epochSecond, startAt.nano),
        "endAt" to endAt?.let { com.google.firebase.Timestamp(it.epochSecond, it.nano) },
        "recurrence" to null,
        "cost" to cost?.toWriteMap(),
        "ticketUrl" to ticketUrl,
        "familyFriendly" to null,
        "ageRestriction" to null,
        "capacity" to null,
        "sourceType" to SourceType.EXTERNAL.value,
        "sourceUrl" to sourceUrl,
        "sourceName" to sourceName,
        "sourceRetrievedAt" to FieldValue.serverTimestamp(),
        "sourceConfidence" to confidence,
        "verificationStatus" to EventVerificationStatus.UNVERIFIED.value,
        "status" to EventStatus.PUBLISHED.value,
        "sponsored" to false,
        "popularityScore" to 0.0,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "publishedAt" to FieldValue.serverTimestamp(),
        "cancelledAt" to null,
        "source" to "gemini_discovery",
    )
}

/** Publishing is just a status + publishedAt transition — no other field changes. */
fun eventPublishMap(): Map<String, Any?> = mapOf(
    "status" to EventStatus.PUBLISHED.value,
    "publishedAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
)

fun eventCancelMap(): Map<String, Any?> = mapOf(
    "status" to EventStatus.CANCELLED.value,
    "cancelledAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
)

private fun requireApprovedUrlScheme(url: String) {
    val scheme = url.substringBefore("://", missingDelimiterValue = "")
    require(scheme.lowercase() in Event.APPROVED_URL_SCHEMES) { "URL must use http or https: $url" }
}
