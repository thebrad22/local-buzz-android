import FirebaseFirestore
import Foundation

/// Mirrors Android's `PrivateProfileMapper.kt`.

extension NotificationPreferencesDto {
    func toDomain() -> NotificationPreferences {
        NotificationPreferences(
            savedEventReminders: savedEventReminders,
            eventChanges: eventChanges,
            expiringSpecials: expiringSpecials,
            weekendRecommendations: weekendRecommendations,
            buzzReplies: buzzReplies,
            businessVerification: businessVerification,
            businessPostExpiration: businessPostExpiration,
            tripReminders: tripReminders,
            marketing: marketing
        )
    }
}

extension NotificationPreferences {
    func toWriteMap() -> [String: Any] {
        [
            "savedEventReminders": savedEventReminders,
            "eventChanges": eventChanges,
            "expiringSpecials": expiringSpecials,
            "weekendRecommendations": weekendRecommendations,
            "buzzReplies": buzzReplies,
            "businessVerification": businessVerification,
            "businessPostExpiration": businessPostExpiration,
            "tripReminders": tripReminders,
            "marketing": marketing,
        ]
    }
}

extension PrivateProfileDto {
    func toDomain(uid: String) -> PrivateProfile {
        PrivateProfile(
            uid: uid,
            schemaVersion: schemaVersion,
            dateOfBirth: dateOfBirth,
            gender: gender,
            homeLocationLabel: homeLocationLabel,
            homeGeo: homeGeo?.toGeoLocation(),
            homeGeohash: homeGeohash,
            homeCity: homeCity,
            homeState: homeState,
            homeCountry: homeCountry,
            timezone: timezone,
            searchRadiusMiles: searchRadiusMiles,
            interests: interests,
            notificationPreferences: notificationPreferences.toDomain(),
            recentLocationLabels: recentLocationLabels,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue()
        )
    }
}

/// Validated self-service update map for `users/{uid}/private/profile`.
/// Traps (`precondition`) for an out-of-range radius or an oversized
/// interests list — callers should validate before calling a repository
/// method, this is the last line of defense. `dateOfBirth`/`gender` are only
/// included when non-nil, so a caller not touching Optional Details never
/// accidentally clears them.
func privateProfileUpdateMap(
    homeLocationLabel: String?,
    homeGeo: GeoLocation?,
    homeGeohash: String?,
    homeCity: String?,
    homeState: String?,
    homeCountry: String?,
    timezone: String?,
    searchRadiusMiles: Int,
    interests: [String],
    notificationPreferences: NotificationPreferences,
    dateOfBirth: String? = nil,
    gender: String? = nil
) -> [String: Any?] {
    precondition(
        (PrivateProfile.minSearchRadiusMiles...PrivateProfile.maxSearchRadiusMiles).contains(searchRadiusMiles),
        "searchRadiusMiles must be \(PrivateProfile.minSearchRadiusMiles)...\(PrivateProfile.maxSearchRadiusMiles)"
    )
    precondition(interests.count <= PrivateProfile.maxInterests, "interests must have at most \(PrivateProfile.maxInterests) entries")

    var map: [String: Any?] = [
        "homeLocationLabel": homeLocationLabel,
        "homeGeo": homeGeo?.toGeoPoint(),
        "homeGeohash": homeGeohash,
        "homeCity": homeCity,
        "homeState": homeState,
        "homeCountry": homeCountry,
        "timezone": timezone,
        "searchRadiusMiles": searchRadiusMiles,
        "interests": interests,
        "notificationPreferences": notificationPreferences.toWriteMap(),
        "updatedAt": FieldValue.serverTimestamp(),
    ]
    if let dateOfBirth { map["dateOfBirth"] = dateOfBirth }
    if let gender { map["gender"] = gender }
    return map
}

func privateProfileCreateMap() -> [String: Any] {
    [
        "schemaVersion": PrivateProfileDto.currentSchemaVersion,
        "searchRadiusMiles": 25,
        "interests": [String](),
        "notificationPreferences": NotificationPreferences().toWriteMap(),
        "recentLocationLabels": [String](),
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}
