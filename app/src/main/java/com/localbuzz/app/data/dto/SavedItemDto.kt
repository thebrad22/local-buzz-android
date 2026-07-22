package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class SavedItemDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var entityType: String = "",
    var entityId: String = "",
    var createdAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
