package com.localbuzz.app.feature.account.subscription

import com.localbuzz.app.core.billing.revenuecat.RenewalState
import com.localbuzz.app.core.billing.revenuecat.SubscriptionStore
import java.time.Instant

enum class AccountPlanState { LOADING, NOT_CONFIGURED, FREE, PRO, BILLING_ISSUE, EXPIRED, ERROR }

data class AccountSubscriptionUiState(
    val planState: AccountPlanState = AccountPlanState.LOADING,
    val productId: String? = null,
    val expiresAt: Instant? = null,
    val renewalState: RenewalState = RenewalState.UNKNOWN,
    val store: SubscriptionStore = SubscriptionStore.UNKNOWN,
    val managementUrl: String? = null,
    val lastSyncedAt: Instant? = null,
    val isFromCache: Boolean = false,
    val isRestoring: Boolean = false,
    val restoreMessage: String? = null,
) {
    /** Play Store's own subscriptions deep link needs no RevenueCat-provided
     * URL at all; everything else (Stripe, RevenueCat Web Billing) falls
     * back to [managementUrl]. Mirrors `feature/subscription`'s
     * `SubscriberDetailUi.manageSubscriptionUrl` (a different chunk's
     * private UI-state property, not imported cross-feature) — this is a
     * small, independent restatement of the same store-routing rule, not a
     * duplication of any RevenueCat SDK call. */
    val manageSubscriptionUrl: String?
        get() = when (store) {
            SubscriptionStore.PLAY_STORE -> productId?.let {
                "https://play.google.com/store/account/subscriptions?sku=$it&package=com.localbuzz.app"
            } ?: managementUrl
            else -> managementUrl
        }
}

sealed interface AccountSubscriptionUiAction {
    data object RestorePurchasesClicked : AccountSubscriptionUiAction
    data object RestoreMessageShown : AccountSubscriptionUiAction
}
