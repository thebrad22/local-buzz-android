package com.localbuzz.app.feature.account.subscription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementState
import com.localbuzz.app.core.billing.revenuecat.detailOrNull
import com.localbuzz.app.data.repository.RestoreOutcome
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Displays the trusted, already-built [RevenueCatEntitlementRepository]
 * state — never touches `RevenueCatClient`/`Purchases` directly (chunk spec:
 * "do not duplicate RevenueCat SDK logic. Consume the subscription contracts
 * created by the billing agent"). Purchase/upgrade itself is out of scope —
 * see `AccountSubscriptionRoute`'s `onUpgrade` callback, which hands off to
 * the real paywall (`feature/subscription`, a different chunk).
 */
@HiltViewModel
class AccountSubscriptionViewModel @Inject constructor(
    private val entitlementRepository: RevenueCatEntitlementRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(AccountSubscriptionUiState())

    val uiState: StateFlow<AccountSubscriptionUiState> = combine(localState, entitlementRepository.state) { local, remote ->
        val detail = remote.detailOrNull
        local.copy(
            planState = remote.toPlanState(),
            productId = detail?.productId,
            expiresAt = detail?.expiresAt,
            renewalState = detail?.renewalState ?: local.renewalState,
            store = detail?.store ?: local.store,
            managementUrl = detail?.managementUrl,
            lastSyncedAt = detail?.customerInfoUpdatedAt,
            isFromCache = detail?.isFromCache ?: false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), localState.value)

    fun onAction(action: AccountSubscriptionUiAction) {
        when (action) {
            AccountSubscriptionUiAction.RestorePurchasesClicked -> restore()
            AccountSubscriptionUiAction.RestoreMessageShown -> localState.update { it.copy(restoreMessage = null) }
        }
    }

    private fun restore() {
        localState.update { it.copy(isRestoring = true) }
        viewModelScope.launch {
            val message = when (val outcome = entitlementRepository.restore()) {
                is RestoreOutcome.Success -> "Purchases restored."
                RestoreOutcome.NoPurchasesFound -> "No previous purchases found for this account."
                is RestoreOutcome.Failed -> "Couldn't restore purchases — try again."
            }
            localState.update { it.copy(isRestoring = false, restoreMessage = message) }
        }
    }
}

private fun RevenueCatEntitlementState.toPlanState(): AccountPlanState = when (this) {
    RevenueCatEntitlementState.Initializing -> AccountPlanState.LOADING
    RevenueCatEntitlementState.NotConfigured -> AccountPlanState.NOT_CONFIGURED
    is RevenueCatEntitlementState.Free -> AccountPlanState.FREE
    is RevenueCatEntitlementState.Pro -> AccountPlanState.PRO
    is RevenueCatEntitlementState.BillingIssue -> AccountPlanState.BILLING_ISSUE
    is RevenueCatEntitlementState.Expired -> AccountPlanState.EXPIRED
    is RevenueCatEntitlementState.Error -> AccountPlanState.ERROR
}
