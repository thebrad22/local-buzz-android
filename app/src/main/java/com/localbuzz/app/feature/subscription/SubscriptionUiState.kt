package com.localbuzz.app.feature.subscription

data class SubscriptionUiState(
    val isBillingConfigured: Boolean = false,
    val isProActive: Boolean = false,
    val infoMessage: String? = null,
)

sealed interface SubscriptionUiAction {
    data object SubscribeMonthlyClicked : SubscriptionUiAction
    data object SubscribeAnnualClicked : SubscriptionUiAction
    data object RestorePurchasesClicked : SubscriptionUiAction
    data object InfoMessageShown : SubscriptionUiAction
}
