package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.datasource.business.toWriteMap
import com.localbuzz.app.data.dto.BusinessDto
import com.localbuzz.app.data.dto.BusinessHoursDto
import com.localbuzz.app.data.dto.DayHoursDto
import com.localbuzz.app.data.dto.OpeningIntervalDto
import com.localbuzz.app.data.dto.SocialLinksDto
import com.localbuzz.app.data.dto.SpecialHoursOverrideDto
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.SpecialHoursOverride

private fun OpeningIntervalDto.toDomain() = OpeningInterval(opensAt, closesAt)
private fun OpeningInterval.toDto() = OpeningIntervalDto(opensAt, closesAt)

private fun DayHoursDto.toDomain() = DayHours(closed, intervals.map { it.toDomain() })
private fun DayHours.toDto() = DayHoursDto(closed, intervals.map { it.toDto() })

private fun SpecialHoursOverrideDto.toDomain() = SpecialHoursOverride(date, closed, intervals.map { it.toDomain() })
private fun SpecialHoursOverride.toDto() = SpecialHoursOverrideDto(date, closed, intervals.map { it.toDto() })

private fun BusinessHoursDto.toDomain() = BusinessHours(
    timezone = timezone,
    weekly = weekly.mapValues { it.value.toDomain() },
    specialHours = specialHours.map { it.toDomain() },
)

private fun BusinessHours.toDto() = BusinessHoursDto(
    timezone = timezone,
    weekly = weekly.mapValues { it.value.toDto() },
    specialHours = specialHours.map { it.toDto() },
)

private fun SocialLinksDto.toDomain() = SocialLinks(facebook, instagram, x, tiktok, youtube, linkedin)
private fun SocialLinks.toDto() = SocialLinksDto(facebook, instagram, x, tiktok, youtube, linkedin)

fun BusinessDto.toDomain(): Business = Business(
    id = id,
    schemaVersion = schemaVersion,
    ownerUid = ownerUid,
    managerUids = managerUids,
    name = name,
    normalizedName = normalizedName,
    slug = slug,
    category = category,
    description = description,
    email = email,
    phone = phone,
    websiteUrl = websiteUrl,
    socialLinks = socialLinks.toDomain(),
    address = address?.toDomain(),
    geo = geo?.toGeoLocation(),
    geohash = geohash,
    city = city,
    state = state,
    country = country,
    timezone = timezone,
    hours = hours?.toDomain(),
    logoUrl = logoUrl,
    coverImageUrl = coverImageUrl,
    verificationStatus = BusinessVerificationStatus.fromValue(verificationStatus),
    verificationMethod = verificationMethod?.let { com.localbuzz.app.domain.model.BusinessVerificationMethod.fromValue(it) },
    status = BusinessStatus.fromValue(status),
    profileCompleteness = profileCompleteness.toInt(),
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    publishedAt = publishedAt?.toInstant(),
)

/**
 * Fields an owner may set when registering a new business. Never includes
 * `verificationStatus`/`verificationMethod` (forced to unverified/null),
 * `managerUids` (empty; changes go through a trusted backend workflow), or
 * `status` (forced to draft) — see SECURITY.md.
 */
fun businessCreateMap(
    ownerUid: String,
    name: String,
    normalizedName: String,
    slug: String,
    category: String,
    description: String?,
    email: String?,
    phone: String?,
    websiteUrl: String?,
    socialLinks: SocialLinks,
    address: Address?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    timezone: String?,
): Map<String, Any?> {
    require(name.isNotBlank() && name.length <= Business.MAX_NAME_LENGTH) {
        "name must be 1..${Business.MAX_NAME_LENGTH} characters"
    }

    return mapOf(
        "schemaVersion" to BusinessDto.CURRENT_SCHEMA_VERSION,
        "ownerUid" to ownerUid,
        "managerUids" to emptyList<String>(),
        "name" to name,
        "normalizedName" to normalizedName,
        "slug" to slug,
        "category" to category,
        "description" to description,
        "email" to email,
        "phone" to phone,
        "websiteUrl" to websiteUrl,
        "socialLinks" to socialLinksWriteMap(socialLinks),
        "address" to address?.toWriteMap(),
        "geo" to geo?.toGeoPoint(),
        "geohash" to geohash,
        "city" to city,
        "state" to state,
        "country" to country,
        "timezone" to timezone,
        "logoUrl" to null,
        "coverImageUrl" to null,
        "verificationStatus" to BusinessVerificationStatus.UNVERIFIED.value,
        "verificationMethod" to null,
        "status" to BusinessStatus.DRAFT.value,
        "profileCompleteness" to 0,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "publishedAt" to null,
    )
}

/**
 * A Gemini-discovered business, auto-published straight to `status = 'active'`
 * (skipping the normal draft/verification gate) so it appears in Home/Explore
 * without a claim step — see `firestore.rules`' `businesses` `create` rule
 * discovery branch, which only allows this when `source == 'gemini_discovery'`.
 * Still `verificationStatus = 'unverified'`: nothing here claims LocalBuzz has
 * confirmed these facts, only that Gemini's grounded search found them.
 * `ownerUid` is the user who ran the discovery search, not a real owner —
 * there's no "claimed" concept yet for these until someone runs the existing
 * claim flow (`RegisterBusinessPrefill`), which today would create a second,
 * separate business doc rather than take over this one (known gap).
 */
fun businessDiscoveryCreateMap(
    ownerUid: String,
    name: String,
    normalizedName: String,
    slug: String,
    category: String,
    description: String?,
    email: String?,
    phone: String?,
    websiteUrl: String?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    sourceUrl: String,
    sourceName: String,
    confidence: Double,
    hours: BusinessHours? = null,
): Map<String, Any?> {
    require(name.isNotBlank() && name.length <= Business.MAX_NAME_LENGTH) {
        "name must be 1..${Business.MAX_NAME_LENGTH} characters"
    }

    return mapOf(
        "schemaVersion" to BusinessDto.CURRENT_SCHEMA_VERSION,
        "ownerUid" to ownerUid,
        "managerUids" to emptyList<String>(),
        "name" to name,
        "normalizedName" to normalizedName,
        "slug" to slug,
        "category" to category,
        "description" to description,
        "email" to email,
        "phone" to phone,
        "websiteUrl" to websiteUrl,
        "socialLinks" to socialLinksWriteMap(SocialLinks()),
        "address" to null,
        "geo" to geo?.toGeoPoint(),
        "geohash" to geohash,
        "city" to city,
        "state" to state,
        "country" to country,
        "timezone" to null,
        "hours" to hours?.toWriteMap(),
        "logoUrl" to null,
        "coverImageUrl" to null,
        "verificationStatus" to BusinessVerificationStatus.UNVERIFIED.value,
        "verificationMethod" to null,
        "status" to BusinessStatus.ACTIVE.value,
        "profileCompleteness" to 0,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "publishedAt" to FieldValue.serverTimestamp(),
        "source" to "gemini_discovery",
        "sourceUrl" to sourceUrl,
        "sourceName" to sourceName,
        "sourceConfidence" to confidence,
    )
}

/** Owner/manager-editable profile fields — verification/status/managerUids are never included here. */
fun businessProfileUpdateMap(
    name: String?,
    description: String?,
    email: String?,
    phone: String?,
    websiteUrl: String?,
    socialLinks: SocialLinks?,
    address: Address?,
    logoUrl: String?,
    coverImageUrl: String?,
): Map<String, Any?> {
    if (name != null) {
        require(name.isNotBlank() && name.length <= Business.MAX_NAME_LENGTH) {
            "name must be 1..${Business.MAX_NAME_LENGTH} characters"
        }
    }
    if (description != null) {
        require(description.length <= Business.MAX_DESCRIPTION_LENGTH) {
            "description must be at most ${Business.MAX_DESCRIPTION_LENGTH} characters"
        }
    }

    return buildMap {
        name?.let { put("name", it) }
        description?.let { put("description", it) }
        email?.let { put("email", it) }
        phone?.let { put("phone", it) }
        websiteUrl?.let { put("websiteUrl", it) }
        socialLinks?.let { put("socialLinks", socialLinksWriteMap(it)) }
        address?.let { put("address", it.toWriteMap()) }
        logoUrl?.let { put("logoUrl", it) }
        coverImageUrl?.let { put("coverImageUrl", it) }
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

private fun socialLinksWriteMap(socialLinks: SocialLinks): Map<String, Any?> = mapOf(
    "facebook" to socialLinks.facebook,
    "instagram" to socialLinks.instagram,
    "x" to socialLinks.x,
    "tiktok" to socialLinks.tiktok,
    "youtube" to socialLinks.youtube,
    "linkedin" to socialLinks.linkedin,
)
