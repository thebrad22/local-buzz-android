package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class PublicProfileDto @JvmOverloads constructor(
    @DocumentId var uid: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var displayName: String? = null,
    var photoUrl: String? = null,
    var bio: String? = null,
    var approximateAreaLabel: String? = null,
    var supporterBadge: Boolean = false,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
