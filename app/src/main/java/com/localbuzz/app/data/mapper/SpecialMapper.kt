package com.localbuzz.app.data.mapper

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.SpecialDto
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import java.time.Instant

fun SpecialDto.toDomain(): Special = Special(
    id = id,
    schemaVersion = schemaVersion,
    ownerUid = ownerUid,
    businessId = businessId,
    title = title,
    normalizedTitle = normalizedTitle,
    description = description,
    imageUrl = imageUrl,
    originalPrice = originalPrice,
    offerPrice = offerPrice,
    currency = currency,
    couponCode = couponCode,
    terms = terms,
    startsAt = requireNotNull(startsAt) { "Special $id is missing required startsAt" }.toInstant(),
    expiresAt = requireNotNull(expiresAt) { "Special $id is missing required expiresAt" }.toInstant(),
    redemptionUrl = redemptionUrl,
    redemptionInstructions = redemptionInstructions,
    inStore = inStore,
    online = online,
    quantityCap = quantityCap?.toInt(),
    address = address?.toDomain(),
    geo = geo?.toGeoLocation(),
    geohash = geohash,
    city = city,
    state = state,
    country = country,
    timezone = timezone,
    status = SpecialStatus.fromValue(status),
    sponsored = sponsored,
    popularityScore = popularityScore,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    publishedAt = publishedAt?.toInstant(),
)

/** `sponsored`/`popularityScore` are always forced to client-safe defaults — never taken from caller input. */
fun specialCreateMap(
    ownerUid: String,
    businessId: String,
    title: String,
    normalizedTitle: String,
    description: String?,
    imageUrl: String?,
    originalPrice: Double?,
    offerPrice: Double?,
    currency: String?,
    couponCode: String?,
    terms: String?,
    startsAt: Instant,
    expiresAt: Instant,
    redemptionUrl: String?,
    redemptionInstructions: String?,
    inStore: Boolean,
    online: Boolean,
    quantityCap: Int?,
    address: Address?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    timezone: String?,
): Map<String, Any?> {
    require(title.isNotBlank() && title.length <= Special.MAX_TITLE_LENGTH) {
        "title must be 1..${Special.MAX_TITLE_LENGTH} characters"
    }
    require(expiresAt.isAfter(startsAt)) { "expiresAt must be after startsAt" }
    require(originalPrice == null || originalPrice >= 0) { "originalPrice must be non-negative" }
    require(offerPrice == null || offerPrice >= 0) { "offerPrice must be non-negative" }
    require((couponCode?.length ?: 0) <= Special.MAX_COUPON_CODE_LENGTH) {
        "couponCode must be at most ${Special.MAX_COUPON_CODE_LENGTH} characters"
    }
    redemptionUrl?.let {
        val scheme = it.substringBefore("://", missingDelimiterValue = "")
        require(scheme.lowercase() in Special.APPROVED_URL_SCHEMES) { "redemptionUrl must use http or https: $it" }
    }

    return mapOf(
        "schemaVersion" to SpecialDto.CURRENT_SCHEMA_VERSION,
        "ownerUid" to ownerUid,
        "businessId" to businessId,
        "title" to title,
        "normalizedTitle" to normalizedTitle,
        "description" to description,
        "imageUrl" to imageUrl,
        "originalPrice" to originalPrice,
        "offerPrice" to offerPrice,
        "currency" to currency,
        "couponCode" to couponCode,
        "terms" to terms,
        "startsAt" to Timestamp(startsAt.epochSecond, startsAt.nano),
        "expiresAt" to Timestamp(expiresAt.epochSecond, expiresAt.nano),
        "redemptionUrl" to redemptionUrl,
        "redemptionInstructions" to redemptionInstructions,
        "inStore" to inStore,
        "online" to online,
        "quantityCap" to quantityCap,
        "address" to address?.toWriteMap(),
        "geo" to geo?.toGeoPoint(),
        "geohash" to geohash,
        "city" to city,
        "state" to state,
        "country" to country,
        "timezone" to timezone,
        "status" to SpecialStatus.DRAFT.value,
        "sponsored" to false,
        "popularityScore" to 0.0,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "publishedAt" to null,
    )
}

fun specialPublishMap(): Map<String, Any?> = mapOf(
    "status" to SpecialStatus.PUBLISHED.value,
    "publishedAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
)
