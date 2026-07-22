package com.localbuzz.app.core.billing

import kotlinx.coroutines.flow.Flow

/**
 * Single source of truth feature code reads to decide whether Pro features
 * are unlocked. Per APP_SPEC.md §7, the Android app never trusts a locally
 * stored boolean for anything privileged — this interface exists so that
 * swap-in later (RevenueCat SDK + Firestore `entitlements/{uid}` mirror
 * reconciliation) doesn't touch any feature screen.
 */
interface EntitlementRepository {
    val entitlementStatus: Flow<EntitlementStatus>
    suspend fun refresh()
}

/** No-op implementation used until RevenueCat is wired up (subscriptions
 * chunk). Always reports Pro as inactive and billing as not configured —
 * never grants free Pro access outside of the debug-only tooling. */
class NoOpEntitlementRepository @javax.inject.Inject constructor() : EntitlementRepository {
    override val entitlementStatus: Flow<EntitlementStatus> = kotlinx.coroutines.flow.flowOf(
        EntitlementStatus(
            isProActive = false,
            configurationState = BillingConfigurationState.NOT_CONFIGURED,
        ),
    )

    override suspend fun refresh() {
        // No backend to refresh from yet.
    }
}
