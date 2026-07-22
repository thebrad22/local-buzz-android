package com.localbuzz.app.domain.model

import java.time.Instant

/**
 * `publicProfiles/{uid}` — the subset of profile data safe for other users
 * to read (Buzz attribution, etc.). [supporterBadge] is server-written only
 * — a client can never grant itself the badge (SECURITY.md). Must never
 * contain exact location, email, date of birth, gender, phone number, or
 * any private setting — see [PrivateProfile] for those.
 */
data class PublicProfile(
    val uid: String,
    val schemaVersion: Int,
    val displayName: String?,
    val photoUrl: String?,
    val bio: String?,
    val approximateAreaLabel: String?,
    val supporterBadge: Boolean,
    val createdAt: Instant?,
    val updatedAt: Instant?,
) {
    companion object {
        const val MAX_BIO_LENGTH = 280
        const val MAX_DISPLAY_NAME_LENGTH = 60
    }
}
