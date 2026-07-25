package com.localbuzz.app.feature.account

/** Plan/Pro-status summary shown on the Account home row — deliberately a
 * thin projection of `RevenueCatEntitlementState`, not the state itself, so
 * this screen never needs to `import core.billing.revenuecat.*` beyond what
 * the ViewModel already maps down (APP_SPEC.md: "consume subscription
 * contracts, don't duplicate SDK logic"). */
enum class PlanBadge { FREE, PRO, BILLING_ISSUE, UNKNOWN }

data class AccountUiState(
    val isLoading: Boolean = true,
    val displayName: String = "",
    val photoUrl: String? = null,
    val approximateAreaLabel: String? = null,
    val supporterBadge: Boolean = false,
    val isBusinessOwner: Boolean = false,
    val isModerator: Boolean = false,
    val isAdmin: Boolean = false,
    val planBadge: PlanBadge = PlanBadge.UNKNOWN,
    val isSignOutDialogVisible: Boolean = false,
    val isDebugMenuAvailable: Boolean = false,
    val didSignOut: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface AccountUiAction {
    data object SignOutRequested : AccountUiAction
    data object SignOutConfirmed : AccountUiAction
    data object SignOutDismissed : AccountUiAction
    data object Retry : AccountUiAction
}
