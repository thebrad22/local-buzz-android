package com.localbuzz.app.feature.subscription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.billing.BillingActionResult
import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.core.billing.SubscriptionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SubscriptionViewModel @Inject constructor(
    private val subscriptionManager: SubscriptionManager,
    entitlementRepository: EntitlementRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(
        SubscriptionUiState(isBillingConfigured = subscriptionManager.isBillingConfigured),
    )

    val uiState: StateFlow<SubscriptionUiState> = combine(
        localState,
        entitlementRepository.entitlementStatus,
    ) { local, entitlement ->
        local.copy(isProActive = entitlement.isProActive)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value,
    )

    fun onAction(action: SubscriptionUiAction) {
        when (action) {
            SubscriptionUiAction.SubscribeMonthlyClicked -> attempt { subscriptionManager.purchaseMonthly() }
            SubscriptionUiAction.SubscribeAnnualClicked -> attempt { subscriptionManager.purchaseAnnual() }
            SubscriptionUiAction.RestorePurchasesClicked -> attempt { subscriptionManager.restorePurchases() }
            SubscriptionUiAction.InfoMessageShown -> localState.update { it.copy(infoMessage = null) }
        }
    }

    private fun attempt(action: suspend () -> BillingActionResult) {
        viewModelScope.launch {
            val result = action()
            val message = when (result) {
                BillingActionResult.NotConfigured ->
                    "Billing setup will be added later — RevenueCat isn't configured for this build yet."
                is BillingActionResult.Failed -> result.message
                BillingActionResult.Success -> "Success."
            }
            localState.update { it.copy(infoMessage = message) }
        }
    }
}
