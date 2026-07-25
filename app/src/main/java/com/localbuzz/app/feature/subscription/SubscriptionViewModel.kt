package com.localbuzz.app.feature.subscription

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.R
import com.localbuzz.app.core.billing.revenuecat.ANNUAL_PRODUCT_ID
import com.localbuzz.app.core.billing.revenuecat.EntitlementDetail
import com.localbuzz.app.core.billing.revenuecat.OfferingsSnapshot
import com.localbuzz.app.core.billing.revenuecat.PackageSnapshot
import com.localbuzz.app.core.billing.revenuecat.PurchaseOutcome
import com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementState
import com.localbuzz.app.core.billing.revenuecat.RevenueCatOutcome
import com.localbuzz.app.core.billing.revenuecat.SubscriptionAnalyticsEvents
import com.localbuzz.app.core.billing.revenuecat.detailOrNull
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.repository.RestoreOutcome
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private sealed interface OfferingsLoadState {
    data object Loading : OfferingsLoadState
    data class Loaded(val offerings: OfferingsSnapshot) : OfferingsLoadState
    data class Failed(val message: String) : OfferingsLoadState
}

private data class LocalUiState(
    val selectedPackageId: String? = null,
    val isPurchaseInFlight: Boolean = false,
    val isRestoreInFlight: Boolean = false,
    val infoMessage: String? = null,
)

@HiltViewModel
class SubscriptionViewModel @Inject constructor(
    private val entitlementRepository: RevenueCatEntitlementRepository,
    private val analyticsLogger: AnalyticsLogger,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val offeringsState = MutableStateFlow<OfferingsLoadState>(OfferingsLoadState.Loading)
    private val localState = MutableStateFlow(LocalUiState())

    private val navigateBackChannel = Channel<Unit>(Channel.BUFFERED)
    val navigateBackOnConfirmedPurchase: Flow<Unit> = navigateBackChannel.receiveAsFlow()

    val uiState = combine(
        entitlementRepository.state,
        offeringsState,
        localState,
    ) { entitlement, offerings, local ->
        SubscriptionUiState(
            screenState = buildScreenState(entitlement, offerings),
            selectedPackageId = local.selectedPackageId,
            isPurchaseInFlight = local.isPurchaseInFlight,
            isRestoreInFlight = local.isRestoreInFlight,
            offlineInfo = entitlement.detailOrNull?.takeIf { it.isFromCache }?.let { OfflineInfo(it.customerInfoUpdatedAt) },
            infoMessage = local.infoMessage,
        )
        // Eagerly, not WhileSubscribed: this screen always needs a live
        // entitlement/offerings read regardless of transient subscriber
        // count (e.g. a configuration change momentarily dropping the
        // Compose collector), and — like the repository's own `state`
        // above it — must never lag behind due to a subscription gap.
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SubscriptionUiState())

    init {
        analyticsLogger.logEvent(SubscriptionAnalyticsEvents.PAYWALL_VIEWED)
        loadOfferings()
    }

    fun onAction(action: SubscriptionUiAction) {
        when (action) {
            is SubscriptionUiAction.PackageSelected -> {
                localState.update { it.copy(selectedPackageId = action.packageId) }
                analyticsLogger.logEvent(
                    SubscriptionAnalyticsEvents.PACKAGE_SELECTED,
                    mapOf(SubscriptionAnalyticsEvents.PARAM_PACKAGE_ID to action.packageId),
                )
            }
            is SubscriptionUiAction.SubscribeClicked -> subscribe(action.activity)
            SubscriptionUiAction.RestorePurchasesClicked -> restore()
            SubscriptionUiAction.ManageSubscriptionClicked ->
                analyticsLogger.logEvent(SubscriptionAnalyticsEvents.MANAGE_SUBSCRIPTION_OPENED)
            SubscriptionUiAction.RetryClicked -> loadOfferings()
            SubscriptionUiAction.InfoMessageShown -> localState.update { it.copy(infoMessage = null) }
        }
    }

    private fun loadOfferings() {
        viewModelScope.launch {
            offeringsState.value = OfferingsLoadState.Loading
            when (val outcome = entitlementRepository.loadOfferings()) {
                is RevenueCatOutcome.Success -> offeringsState.value = OfferingsLoadState.Loaded(outcome.value)
                is RevenueCatOutcome.Failure ->
                    offeringsState.value = OfferingsLoadState.Failed(
                        outcome.error.message.ifBlank { context.getString(R.string.subscription_offerings_error_title) },
                    )
            }
        }
    }

    private fun subscribe(activity: Activity) {
        val packageId = localState.value.selectedPackageId ?: return
        val packageSnapshot = (offeringsState.value as? OfferingsLoadState.Loaded)
            ?.offerings
            ?.offerings
            ?.values
            ?.flatMap { it.packages }
            ?.firstOrNull { it.identifier == packageId }
            ?: return

        viewModelScope.launch {
            localState.update { it.copy(isPurchaseInFlight = true) }
            analyticsLogger.logEvent(
                SubscriptionAnalyticsEvents.PURCHASE_STARTED,
                mapOf(SubscriptionAnalyticsEvents.PARAM_PACKAGE_ID to packageId),
            )
            when (val outcome = entitlementRepository.purchase(activity, packageSnapshot)) {
                is PurchaseOutcome.Success -> {
                    analyticsLogger.logEvent(
                        SubscriptionAnalyticsEvents.PURCHASE_COMPLETED,
                        mapOf(SubscriptionAnalyticsEvents.PARAM_PRODUCT_ID to packageSnapshot.productId),
                    )
                    // Navigate back only after CustomerInfo confirms the
                    // purchase — never on the bare purchase-flow callback
                    // alone (chunk spec: "do not unlock Pro based solely on
                    // a local success callback without verified CustomerInfo").
                    navigateBackChannel.trySend(Unit)
                }
                PurchaseOutcome.Cancelled -> {
                    // Not an error — no analytics failure event, just the
                    // dedicated cancelled event.
                    analyticsLogger.logEvent(SubscriptionAnalyticsEvents.PURCHASE_CANCELLED)
                    localState.update { it.copy(infoMessage = context.getString(R.string.subscription_purchase_cancelled)) }
                }
                PurchaseOutcome.Pending ->
                    localState.update { it.copy(infoMessage = context.getString(R.string.subscription_purchase_pending)) }
                is PurchaseOutcome.AlreadyOwned ->
                    navigateBackChannel.trySend(Unit)
                is PurchaseOutcome.Failed ->
                    localState.update {
                        it.copy(infoMessage = context.getString(R.string.subscription_purchase_failed, outcome.error.message))
                    }
            }
            localState.update { it.copy(isPurchaseInFlight = false) }
        }
    }

    private fun restore() {
        viewModelScope.launch {
            localState.update { it.copy(isRestoreInFlight = true) }
            analyticsLogger.logEvent(SubscriptionAnalyticsEvents.RESTORE_STARTED)
            val message = when (val outcome = entitlementRepository.restore()) {
                is RestoreOutcome.Success -> context.getString(R.string.subscription_restore_success)
                RestoreOutcome.NoPurchasesFound -> context.getString(R.string.subscription_restore_none_found)
                is RestoreOutcome.Failed -> context.getString(R.string.subscription_restore_failed, outcome.error.message)
            }
            analyticsLogger.logEvent(SubscriptionAnalyticsEvents.RESTORE_COMPLETED)
            localState.update { it.copy(isRestoreInFlight = false, infoMessage = message) }
        }
    }

    private fun buildScreenState(
        entitlement: RevenueCatEntitlementState,
        offerings: OfferingsLoadState,
    ): PaywallScreenState = when (entitlement) {
        RevenueCatEntitlementState.Initializing -> PaywallScreenState.Loading
        RevenueCatEntitlementState.NotConfigured -> PaywallScreenState.NotConfigured
        is RevenueCatEntitlementState.Pro -> PaywallScreenState.CurrentSubscriber(entitlement.detail.toSubscriberDetailUi())
        is RevenueCatEntitlementState.BillingIssue -> PaywallScreenState.BillingIssue(entitlement.detail.toSubscriberDetailUi())
        is RevenueCatEntitlementState.Error -> PaywallScreenState.OfferingsUnavailable(entitlement.message)
        is RevenueCatEntitlementState.Free, is RevenueCatEntitlementState.Expired -> when (offerings) {
            OfferingsLoadState.Loading -> PaywallScreenState.Loading
            is OfferingsLoadState.Failed -> PaywallScreenState.OfferingsUnavailable(offerings.message)
            is OfferingsLoadState.Loaded -> PaywallScreenState.NeedsSubscription(
                offerings.offerings.currentOfferingId
                    ?.let { offerings.offerings.offerings[it] }
                    ?.packages
                    ?.map { it.toPaywallPackageUi() }
                    ?: emptyList(),
            )
        }
    }
}

private fun EntitlementDetail.toSubscriberDetailUi() = SubscriberDetailUi(
    productId = productId,
    renewalState = renewalState,
    expiresAt = expiresAt,
    store = store,
    managementUrl = managementUrl,
)

private fun PackageSnapshot.toPaywallPackageUi() = PaywallPackageUi(
    packageId = identifier,
    productId = productId,
    title = storeProduct.title,
    priceFormatted = storeProduct.priceFormatted,
    introOfferText = storeProduct.introductoryOfferText,
    isAnnual = productId == ANNUAL_PRODUCT_ID,
)
