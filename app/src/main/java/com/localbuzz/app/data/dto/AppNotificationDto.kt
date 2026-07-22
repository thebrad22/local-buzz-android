package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class AppNotificationDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var type: String = "",
    var title: String = "",
    var body: String? = null,
    var imageUrl: String? = null,
    var deepLink: String? = null,
    var data: Map<String, String> = emptyMap(),
    var readAt: Timestamp? = null,
    var createdAt: Timestamp? = null,
    var expiresAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
