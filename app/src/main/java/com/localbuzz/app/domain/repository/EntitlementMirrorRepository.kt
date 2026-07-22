package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Entitlement

/**
 * Reads the `entitlements/{uid}` Firestore mirror — named `*Mirror*` rather
 * than the spec's literal `EntitlementRepository` to avoid colliding with
 * [com.localbuzz.app.core.billing.EntitlementRepository] (the Chunk 1
 * interface feature UI depends on for "is Pro active", currently a no-op).
 * A future chunk backs that interface with this one; today, this is purely
 * the read-only Firestore side (APP_SPEC.md §7 — RevenueCat remains the
 * subscription authority, this is just the mirror).
 */
interface EntitlementMirrorRepository {
    suspend fun getEntitlement(uid: String): DomainResult<Entitlement>
}
