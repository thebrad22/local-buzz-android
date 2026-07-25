package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.NotificationPreferencesDto
import com.localbuzz.app.data.dto.PrivateProfileDto
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.PrivateProfile

fun NotificationPreferencesDto.toDomain(): NotificationPreferences = NotificationPreferences(
    savedEventReminders = savedEventReminders,
    eventChanges = eventChanges,
    expiringSpecials = expiringSpecials,
    weekendRecommendations = weekendRecommendations,
    buzzReplies = buzzReplies,
    businessVerification = businessVerification,
    businessPostExpiration = businessPostExpiration,
    tripReminders = tripReminders,
    marketing = marketing,
)

fun NotificationPreferences.toWriteMap(): Map<String, Any?> = mapOf(
    "savedEventReminders" to savedEventReminders,
    "eventChanges" to eventChanges,
    "expiringSpecials" to expiringSpecials,
    "weekendRecommendations" to weekendRecommendations,
    "buzzReplies" to buzzReplies,
    "businessVerification" to businessVerification,
    "businessPostExpiration" to businessPostExpiration,
    "tripReminders" to tripReminders,
    "marketing" to marketing,
)

fun PrivateProfileDto.toDomain(uid: String): PrivateProfile = PrivateProfile(
    uid = uid,
    schemaVersion = schemaVersion,
    dateOfBirth = dateOfBirth,
    gender = gender,
    homeLocationLabel = homeLocationLabel,
    homeGeo = homeGeo?.toGeoLocation(),
    homeGeohash = homeGeohash,
    homeCity = homeCity,
    homeState = homeState,
    homeCountry = homeCountry,
    timezone = timezone,
    searchRadiusMiles = searchRadiusMiles.toInt(),
    interests = interests,
    notificationPreferences = notificationPreferences.toDomain(),
    recentLocationLabels = recentLocationLabels,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
)

/**
 * Validated self-service update map for `users/{uid}/private/profile`.
 * Throws [IllegalArgumentException] for an out-of-range radius or an
 * oversized interests list — callers should validate before calling a
 * repository method, this is the last line of defense. [dateOfBirth]/
 * [gender] are only included when non-null, so a caller not touching
 * Optional Details never accidentally clears them.
 */
fun privateProfileUpdateMap(
    homeLocationLabel: String?,
    homeGeo: com.localbuzz.app.domain.model.GeoLocation?,
    homeGeohash: String?,
    homeCity: String?,
    homeState: String?,
    homeCountry: String?,
    timezone: String?,
    searchRadiusMiles: Int,
    interests: List<String>,
    notificationPreferences: NotificationPreferences,
    dateOfBirth: String? = null,
    gender: String? = null,
): Map<String, Any?> {
    require(searchRadiusMiles in PrivateProfile.MIN_SEARCH_RADIUS_MILES..PrivateProfile.MAX_SEARCH_RADIUS_MILES) {
        "searchRadiusMiles must be ${PrivateProfile.MIN_SEARCH_RADIUS_MILES}..${PrivateProfile.MAX_SEARCH_RADIUS_MILES}"
    }
    require(interests.size <= PrivateProfile.MAX_INTERESTS) {
        "interests must have at most ${PrivateProfile.MAX_INTERESTS} entries"
    }

    return buildMap {
        put("homeLocationLabel", homeLocationLabel)
        put("homeGeo", homeGeo?.toGeoPoint())
        put("homeGeohash", homeGeohash)
        put("homeCity", homeCity)
        put("homeState", homeState)
        put("homeCountry", homeCountry)
        put("timezone", timezone)
        put("searchRadiusMiles", searchRadiusMiles)
        put("interests", interests)
        put("notificationPreferences", notificationPreferences.toWriteMap())
        dateOfBirth?.let { put("dateOfBirth", it) }
        gender?.let { put("gender", it) }
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

fun privateProfileCreateMap(): Map<String, Any?> = mapOf(
    "schemaVersion" to PrivateProfileDto.CURRENT_SCHEMA_VERSION,
    "searchRadiusMiles" to 25,
    "interests" to emptyList<String>(),
    "notificationPreferences" to NotificationPreferences().toWriteMap(),
    "recentLocationLabels" to emptyList<String>(),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
)
