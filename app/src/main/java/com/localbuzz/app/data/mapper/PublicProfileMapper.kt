package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.PublicProfileDto
import com.localbuzz.app.domain.model.PublicProfile

fun PublicProfileDto.toDomain(): PublicProfile = PublicProfile(
    uid = uid,
    schemaVersion = schemaVersion,
    displayName = displayName,
    photoUrl = photoUrl,
    bio = bio,
    approximateAreaLabel = approximateAreaLabel,
    supporterBadge = supporterBadge,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
)

fun publicProfileCreateMap(displayName: String?, photoUrl: String?): Map<String, Any?> = mapOf(
    "schemaVersion" to PublicProfileDto.CURRENT_SCHEMA_VERSION,
    "displayName" to displayName,
    "photoUrl" to photoUrl,
    "bio" to null,
    "approximateAreaLabel" to null,
    // supporterBadge is never set by the client, even on create — it
    // defaults server-side / via trusted backend logic (SECURITY.md).
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
)

/** Owner-editable fields only — [PublicProfile.supporterBadge] is never included (SECURITY.md). */
fun publicProfileUpdateMap(displayName: String?, photoUrl: String?, bio: String?, approximateAreaLabel: String?): Map<String, Any?> {
    require((bio?.length ?: 0) <= PublicProfile.MAX_BIO_LENGTH) { "bio must be at most ${PublicProfile.MAX_BIO_LENGTH} characters" }
    require((displayName?.length ?: 0) <= PublicProfile.MAX_DISPLAY_NAME_LENGTH) {
        "displayName must be at most ${PublicProfile.MAX_DISPLAY_NAME_LENGTH} characters"
    }
    return mapOf(
        "displayName" to displayName,
        "photoUrl" to photoUrl,
        "bio" to bio,
        "approximateAreaLabel" to approximateAreaLabel,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
