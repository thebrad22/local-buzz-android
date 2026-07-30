package com.localbuzz.app.data.datasource.eventdiscovery

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.localbuzz.app.core.billing.revenuecat.isProUnlocked
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryQuotaState
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class EventDiscoveryQuotaConsumeResult(val allowed: Boolean, val state: EventDiscoveryQuotaState)

/**
 * `aiUsage/{uid}/days/{yyyyMMdd}` -- direct port of
 * [com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryQuotaClient],
 * tracking its own `eventDiscoverySearchCount` field on the same shared
 * per-user daily doc so the two discovery features' quotas never interfere
 * with each other. Also a soft, client-enforced quota (same caveats as the
 * business version's doc comment) -- `firestore.rules` constrains writes to
 * a same-day +1 increment capped at [PRO_DAILY_SEARCH_LIMIT].
 */
class EventDiscoveryQuotaClient @Inject constructor(
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val entitlementRepository: RevenueCatEntitlementRepository,
    private val clock: Clock = Clock.systemUTC(),
) {

    private val limit: Int
        get() = if (entitlementRepository.state.value.isProUnlocked) PRO_DAILY_SEARCH_LIMIT else FREE_DAILY_SEARCH_LIMIT

    suspend fun peek(uid: String): EventDiscoveryQuotaState {
        val today = LocalDate.now(clock)
        val snap = dayRef(uid, today).get().await()
        val used = (snap.getLong(FIELD_COUNT) ?: 0L).toInt()
        val currentLimit = limit
        return EventDiscoveryQuotaState(
            used = used,
            limit = currentLimit,
            remaining = maxOf(0, currentLimit - used),
            resetDate = today.plusDays(1),
        )
    }

    suspend fun tryConsume(uid: String): EventDiscoveryQuotaConsumeResult {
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
        return EventDiscoveryQuotaConsumeResult(
            allowed = allowed,
            state = EventDiscoveryQuotaState(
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
        const val FREE_DAILY_SEARCH_LIMIT = 5
        const val PRO_DAILY_SEARCH_LIMIT = 25
        const val AI_USAGE_COLLECTION = "aiUsage"
        const val DAYS_SUBCOLLECTION = "days"
        const val FIELD_COUNT = "eventDiscoverySearchCount"
        const val FIELD_UPDATED_AT = "updatedAt"
        val DAY_KEY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)
    }
}
