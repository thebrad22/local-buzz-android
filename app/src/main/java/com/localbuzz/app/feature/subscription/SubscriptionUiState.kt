package com.localbuzz.app.feature.subscription

import android.app.Activity
import com.localbuzz.app.core.billing.revenuecat.RenewalState
import com.localbuzz.app.core.billing.revenuecat.SubscriptionStore
import java.time.Instant

data class SubscriptionUiState(
    val screenState: PaywallScreenState = PaywallScreenState.Loading,
    val selectedPackageId: String? = null,
    val isPurchaseInFlight: Boolean = false,
    val isRestoreInFlight: Boolean = false,
    val offlineInfo: OfflineInfo? = null,
    val infoMessage: String? = null,
)

sealed interface PaywallScreenState {
    data object Loading : PaywallScreenState
    data object NotConfigured : PaywallScreenState
    data class OfferingsUnavailable(val message: String) : PaywallScreenState
    data class NeedsSubscription(val packages: List<PaywallPackageUi>) : PaywallScreenState
    data class CurrentSubscriber(val detail: SubscriberDetailUi) : PaywallScreenState
    data class BillingIssue(val detail: SubscriberDetailUi) : PaywallScreenState
}

data class PaywallPackageUi(
    val packageId: String,
    val productId: String,
    val title: String,
    val priceFormatted: String,
    val introOfferText: String?,
    val isAnnual: Boolean,
)

data class SubscriberDetailUi(
    val productId: String?,
    val renewalState: RenewalState,
    val expiresAt: Instant?,
    val store: SubscriptionStore,
    val managementUrl: String?,
) {
    /** Where the "Manage subscription" action should route — Play Store's
     * subscriptions deep link for Play-Store-originated subscriptions
     * (works without any RevenueCat-provided URL), RevenueCat/Stripe's own
     * [managementUrl] for anything web-originated, or `null` when neither is
     * available (e.g. a promotional entitlement grant). */
    val manageSubscriptionUrl: String?
        get() = when (store) {
            SubscriptionStore.PLAY_STORE -> productId?.let {
                "https://play.google.com/store/account/subscriptions?sku=$it&package=com.localbuzz.app"
            } ?: managementUrl
            else -> managementUrl
        }
}

data class OfflineInfo(val lastUpdatedAt: Instant?)

sealed interface SubscriptionUiAction {
    data class PackageSelected(val packageId: String) : SubscriptionUiAction
    data class SubscribeClicked(val activity: Activity) : SubscriptionUiAction
    data object RestorePurchasesClicked : SubscriptionUiAction
    data object ManageSubscriptionClicked : SubscriptionUiAction
    data object RetryClicked : SubscriptionUiAction
    data object InfoMessageShown : SubscriptionUiAction
}
