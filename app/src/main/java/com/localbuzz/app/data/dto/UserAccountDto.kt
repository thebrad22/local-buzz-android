package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class UserAccountDto @JvmOverloads constructor(
    @DocumentId var uid: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var email: String? = null,
    var displayName: String? = null,
    var photoUrl: String? = null,
    var roles: List<String> = listOf("user"),
    var onboardingComplete: Boolean = false,
    var accountStatus: String = "active",
    var isBusinessOwner: Boolean = false,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var lastActiveAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
