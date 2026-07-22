package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class EntitlementDto @JvmOverloads constructor(
    @DocumentId var uid: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var revenueCatAppUserId: String? = null,
    var activeEntitlements: List<String> = emptyList(),
    var productIds: List<String> = emptyList(),
    var purchaseSource: String? = null,
    var latestEventType: String? = null,
    var expirationDates: Map<String, Timestamp> = emptyMap(),
    var willRenew: Boolean = false,
    var billingIssueDetectedAt: Timestamp? = null,
    var lastSyncedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
