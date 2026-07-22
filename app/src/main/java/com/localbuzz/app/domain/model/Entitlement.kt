package com.localbuzz.app.domain.model

import java.time.Instant

/**
 * `entitlements/{uid}` — a Firebase mirror of RevenueCat state, written only
 * by trusted backend logic (webhook-driven Cloud Function). RevenueCat
 * remains the subscription authority; this is read-only from every client,
 * including the owning user (APP_SPEC.md §7, SECURITY.md). There is no
 * client create/update map for this entity.
 */
data class Entitlement(
    val uid: String,
    val schemaVersion: Int,
    val revenueCatAppUserId: String?,
    val activeEntitlements: List<String>,
    val productIds: List<String>,
    val purchaseSource: String?,
    val latestEventType: String?,
    val expirationDates: Map<String, Instant>,
    val willRenew: Boolean,
    val billingIssueDetectedAt: Instant?,
    val lastSyncedAt: Instant?,
)
