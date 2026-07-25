package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class BusinessDispositionDto @JvmOverloads constructor(
    var businessId: String = "",
    var choice: String = "",
    var transferToUid: String? = null,
)

data class AccountDeletionRequestDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var uid: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var status: String = "requested",
    var businessDispositions: List<BusinessDispositionDto> = emptyList(),
    var acknowledgedSubscriptionWarning: Boolean = false,
    var failureReason: String? = null,
    var requestedAt: Timestamp? = null,
    var processedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
