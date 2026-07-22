package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class ReportDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var reporterUid: String = "",
    var entityType: String = "",
    var entityId: String = "",
    var reason: String = "",
    var details: String? = null,
    var status: String = "pending",
    var assignedModeratorUid: String? = null,
    var resolution: String? = null,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var resolvedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
