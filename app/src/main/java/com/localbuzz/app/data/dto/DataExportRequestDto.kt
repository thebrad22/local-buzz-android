package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class DataExportRequestDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var uid: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var status: String = "requested",
    var downloadUrl: String? = null,
    var failureReason: String? = null,
    var requestedAt: Timestamp? = null,
    var processedAt: Timestamp? = null,
    var expiresAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
