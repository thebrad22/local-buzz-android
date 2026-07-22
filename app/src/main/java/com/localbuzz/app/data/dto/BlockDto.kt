package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class BlockDto @JvmOverloads constructor(
    @DocumentId var blockedUid: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var createdAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
