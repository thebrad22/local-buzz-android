package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class FcmTokenInfoDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var token: String = "",
    var platform: String = "android",
    var appVersion: String? = null,
    var deviceLabel: String? = null,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var lastSeenAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
