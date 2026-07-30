package com.localbuzz.app.data.datasource.businessdiscovery

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.localbuzz.app.core.billing.revenuecat.isProUnlocked
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryQuotaState
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class BusinessDiscoveryQuotaConsumeResult(val allowed: Boolean, val state: BusinessDiscoveryQuotaState)

/**
 * `aiUsage/{uid}/days/{yyyyMMdd}` — direct port of
 * `functions/src/services/businessDiscovery/businessDiscoveryQuota.ts`, read
 * and written from the client since there's no server left to trust
 * exclusively (see `ExternalBusinessDiscoveryRepositoryImpl`'s doc comment).
 * This is therefore a **soft, client-enforced** quota — `firestore.rules`
 * constrains writes to a same-day +1 increment capped at [PRO_DAILY_SEARCH_LIMIT],
 * but a determined attacker who extracted the Gemini key from the APK could
 * bypass it entirely by calling Gemini directly, same risk already accepted
 * for the key itself.
 *
 * Reuses the same per-user daily document as event discovery, but tracks its
 * own `businessDiscoverySearchCount` field so the two features' quotas never
 * interfere with each other.
 */
class BusinessDiscoveryQuotaClient @Inject constructor(
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val entitlementRepository: RevenueCatEntitlementRepository,
    private val clock: Clock = Clock.systemUTC(),
) {

    /** Any active (or grace-period) Pro entitlement counts as Pro for quota purposes -- client-only, mirrors `resolveIsProForQuota`'s `entitlements/{uid}.activeEntitlements` check but reads RevenueCat state directly instead (no Firestore round trip needed). */
    private val limit: Int
        get() = if (entitlementRepository.state.value.isProUnlocked) PRO_DAILY_SEARCH_LIMIT else FREE_DAILY_SEARCH_LIMIT

    suspend fun peek(uid: String): BusinessDiscoveryQuotaState {
        val today = LocalDate.now(clock)
        val snap = dayRef(uid, today).get().await()
        val used = (snap.getLong(FIELD_COUNT) ?: 0L).toInt()
        val currentLimit = limit
        return BusinessDiscoveryQuotaState(
            used = used,
            limit = currentLimit,
            remaining = maxOf(0, currentLimit - used),
            resetDate = today.plusDays(1),
        )
    }

    suspend fun tryConsume(uid: String): BusinessDiscoveryQuotaConsumeResult {
        val today = LocalDate.now(clock)
        val ref = dayRef(uid, today)
        val currentLimit = limit

        val result = firestoreLazy.get().runTransaction { tx ->
            val snap = tx.get(ref)
            val used = (snap.getLong(FIELD_COUNT) ?: 0L).toInt()
            if (used >= currentLimit) {
                used to false
            } else {
                tx.set(
                    ref,
                    mapOf(FIELD_COUNT to FieldValue.increment(1), FIELD_UPDATED_AT to FieldValue.serverTimestamp()),
                    SetOptions.merge(),
                )
                (used + 1) to true
            }
        }.await()

        val (used, allowed) = result
        return BusinessDiscoveryQuotaConsumeResult(
            allowed = allowed,
            state = BusinessDiscoveryQuotaState(
                used = used,
                limit = currentLimit,
                remaining = maxOf(0, currentLimit - used),
                resetDate = today.plusDays(1),
            ),
        )
    }

    private fun dayRef(uid: String, today: LocalDate) = firestoreLazy.get()
        .collection(AI_USAGE_COLLECTION)
        .document(uid)
        .collection(DAYS_SUBCOLLECTION)
        .document(today.format(DAY_KEY_FORMAT))

    private companion object {
        const val FREE_DAILY_SEARCH_LIMIT = 25 // TEMP: bumped for on-device debugging (25 is firestore.rules' hard cap), revert to 5 after
        const val PRO_DAILY_SEARCH_LIMIT = 25
        const val AI_USAGE_COLLECTION = "aiUsage"
        const val DAYS_SUBCOLLECTION = "days"
        const val FIELD_COUNT = "businessDiscoverySearchCount"
        const val FIELD_UPDATED_AT = "updatedAt"
        val DAY_KEY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)
    }
}
