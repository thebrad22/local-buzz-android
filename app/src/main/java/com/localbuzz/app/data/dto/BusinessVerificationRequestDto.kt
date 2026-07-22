package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class BusinessVerificationRequestDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var businessId: String = "",
    var requesterUid: String = "",
    var method: String = "manual",
    var businessEmail: String? = null,
    var businessPhone: String? = null,
    var evidenceStoragePath: String? = null,
    var notes: String? = null,
    var status: String = "pending",
    var reviewerUid: String? = null,
    var reviewReason: String? = null,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var reviewedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
