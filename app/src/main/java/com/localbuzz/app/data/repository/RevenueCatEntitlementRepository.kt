package com.localbuzz.app.data.repository

import android.app.Activity
import com.localbuzz.app.core.billing.BillingConfigurationState
import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.core.billing.EntitlementStatus
import com.localbuzz.app.core.billing.revenuecat.CustomerInfoSnapshot
import com.localbuzz.app.core.billing.revenuecat.EntitlementDetail
import com.localbuzz.app.core.billing.revenuecat.OfferingsSnapshot
import com.localbuzz.app.core.billing.revenuecat.PRO_ENTITLEMENT_ID
import com.localbuzz.app.core.billing.revenuecat.PackageSnapshot
import com.localbuzz.app.core.billing.revenuecat.PurchaseOutcome
import com.localbuzz.app.core.billing.revenuecat.RenewalState
import com.localbuzz.app.core.billing.revenuecat.RevenueCatClient
import com.localbuzz.app.core.billing.revenuecat.RevenueCatClientError
import com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementState
import com.localbuzz.app.core.billing.revenuecat.RevenueCatErrorCode
import com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator
import com.localbuzz.app.core.billing.revenuecat.RevenueCatOutcome
import com.localbuzz.app.core.billing.revenuecat.SubscriptionStore
import com.localbuzz.app.core.billing.revenuecat.di.RevenueCatDebugMenuEnabled
import com.localbuzz.app.core.billing.revenuecat.di.RevenueCatPublicApiKey
import com.localbuzz.app.core.billing.revenuecat.hasEntitlement
import com.localbuzz.app.core.billing.revenuecat.isProUnlocked
import com.localbuzz.app.core.common.DispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RestoreOutcome {
    data class Success(val customerInfo: CustomerInfoSnapshot) : RestoreOutcome
    data object NoPurchasesFound : RestoreOutcome
    data class Failed(val error: RevenueCatClientError) : RestoreOutcome
}

/**
 * Single source of truth for the `pro` entitlement, backed by RevenueCat's
 * `CustomerInfo`. Implements the Chunk-1 [EntitlementRepository] (unchanged
 * interface — mapped down to its thin `EntitlementStatus` for any existing
 * caller) and additionally exposes [state] with the full 7-state detail this
 * chunk's paywall and feature gates need. See `REVENUECAT_ANDROID.md` §2 for
 * why this isn't just an extension of the existing thin model.
 *
 * Does **not** implement `com.localbuzz.app.core.billing.SubscriptionManager`
 * — that interface has no way to pass the `Activity` Play Billing's purchase
 * flow requires, so it can't express a real purchase call. This repository's
 * own [purchase]/[restore]/[loadOfferings] are the real API; the old
 * `SubscriptionManager`/`NoOpSubscriptionManager` become dead code once root
 * wiring points the paywall here (see `INTEGRATION_REQUIREMENTS.md`).
 */
@Singleton
class RevenueCatEntitlementRepository @Inject constructor(
    private val client: RevenueCatClient,
    private val identityCoordinator: RevenueCatIdentityCoordinator,
    @RevenueCatPublicApiKey private val publicApiKey: String,
    @RevenueCatDebugMenuEnabled private val isDebugMenuEnabled: Boolean,
    dispatcherProvider: DispatcherProvider,
) : EntitlementRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.io)

    private val remoteState = MutableStateFlow<RevenueCatEntitlementState>(
        if (publicApiKey.isBlank()) {
            RevenueCatEntitlementState.NotConfigured
        } else {
            RevenueCatEntitlementState.Initializing
        },
    )

    /** Debug-build-only manual override for exercising paywall states without
     * a real store purchase. [setDebugOverride] no-ops when
     * [isDebugMenuEnabled] is false — always false in release builds, per
     * `app/build.gradle.kts`'s existing `buildTypes` config — so this can
     * never affect a release build regardless of call-site behavior. See
     * `RevenueCatEntitlementRepositoryTest`'s "debug override is excluded
     * when the debug menu flag is off" case for the release-exclusion proof. */
    private val debugOverride = MutableStateFlow<RevenueCatEntitlementState?>(null)

    val state: StateFlow<RevenueCatEntitlementState> = combine(remoteState, debugOverride) { remote, override ->
        if (isDebugMenuEnabled && override != null) override else remote
    }.stateIn(scope, SharingStarted.Eagerly, remoteState.value)

    override val entitlementStatus: Flow<EntitlementStatus> = state.map { it.toLegacyStatus() }

    init {
        identityCoordinator.start()
        if (publicApiKey.isNotBlank()) {
            scope.launch { refreshInternal() }
            scope.launch {
                client.observeCustomerInfoUpdates().collect { info -> remoteState.value = info.toState() }
            }
        }
    }

    override suspend fun refresh() = refreshInternal()

    private suspend fun refreshInternal() {
        if (publicApiKey.isBlank()) {
            remoteState.value = RevenueCatEntitlementState.NotConfigured
            return
        }
        when (val outcome = client.getCustomerInfo()) {
            is RevenueCatOutcome.Success -> remoteState.value = outcome.value.toState()
            is RevenueCatOutcome.Failure -> {
                // Never clobber a previously-known-good state with a transient
                // error — only surface Error when nothing usable is cached yet
                // (e.g. first launch with no network).
                if (remoteState.value is RevenueCatEntitlementState.Initializing) {
                    remoteState.value = RevenueCatEntitlementState.Error(outcome.error.message)
                }
            }
        }
    }

    suspend fun loadOfferings(): RevenueCatOutcome<OfferingsSnapshot> = client.getOfferings()

    suspend fun purchase(activity: Activity, packageToPurchase: PackageSnapshot): PurchaseOutcome {
        val outcome = client.purchase(activity, packageToPurchase)
        return when {
            outcome is PurchaseOutcome.Success -> {
                remoteState.value = outcome.customerInfo.toState()
                outcome
            }
            outcome is PurchaseOutcome.Failed && outcome.error.code == RevenueCatErrorCode.PRODUCT_ALREADY_OWNED -> {
                // The store already considers this purchased — re-fetch
                // CustomerInfo rather than trusting the purchase callback
                // alone, so this still only unlocks Pro off a verified
                // CustomerInfo (chunk spec requirement).
                when (val refreshed = client.getCustomerInfo()) {
                    is RevenueCatOutcome.Success -> {
                        remoteState.value = refreshed.value.toState()
                        PurchaseOutcome.AlreadyOwned(refreshed.value)
                    }
                    is RevenueCatOutcome.Failure -> outcome
                }
            }
            else -> outcome
        }
    }

    suspend fun restore(): RestoreOutcome = when (val outcome = client.restorePurchases()) {
        is RevenueCatOutcome.Success -> {
            remoteState.value = outcome.value.toState()
            if (outcome.value.hasEntitlement(PRO_ENTITLEMENT_ID)) {
                RestoreOutcome.Success(outcome.value)
            } else {
                RestoreOutcome.NoPurchasesFound
            }
        }
        is RevenueCatOutcome.Failure -> RestoreOutcome.Failed(outcome.error)
    }

    /** No-ops outside debug builds — see [debugOverride]'s doc comment. */
    fun setDebugOverride(overrideState: RevenueCatEntitlementState?) {
        if (!isDebugMenuEnabled) return
        debugOverride.value = overrideState
    }
}

private fun RevenueCatEntitlementState.toLegacyStatus(): EntitlementStatus = EntitlementStatus(
    isProActive = isProUnlocked,
    configurationState = if (this is RevenueCatEntitlementState.NotConfigured) {
        BillingConfigurationState.NOT_CONFIGURED
    } else {
        BillingConfigurationState.CONFIGURED
    },
)

private fun CustomerInfoSnapshot.toState(): RevenueCatEntitlementState {
    val pro = entitlements[PRO_ENTITLEMENT_ID]
    val detail = EntitlementDetail(
        activeEntitlementIds = activeEntitlementIds,
        productId = pro?.productIdentifier,
        expiresAt = pro?.expirationDate,
        renewalState = when (pro?.willRenew) {
            true -> RenewalState.WILL_RENEW
            false -> RenewalState.WILL_NOT_RENEW
            null -> RenewalState.UNKNOWN
        },
        store = pro?.store ?: SubscriptionStore.UNKNOWN,
        managementUrl = managementUrl,
        customerInfoUpdatedAt = requestDate,
        isFromCache = isFromCache,
    )
    return when {
        pro == null -> RevenueCatEntitlementState.Free(detail)
        pro.isActive && pro.billingIssueDetectedAt != null -> RevenueCatEntitlementState.BillingIssue(detail)
        pro.isActive -> RevenueCatEntitlementState.Pro(detail)
        else -> RevenueCatEntitlementState.Expired(detail)
    }
}
