package com.localbuzz.app.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.auth.SessionCoordinator
import com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementState
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.UserRole
import com.localbuzz.app.domain.repository.AccountRepository
import com.localbuzz.app.domain.repository.AuthRepository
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
class AccountViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val authRepository: AuthRepository,
    private val entitlementRepository: RevenueCatEntitlementRepository,
    private val sessionCoordinator: SessionCoordinator,
) : ViewModel() {

    private val localState = MutableStateFlow(
        AccountUiState(isDebugMenuAvailable = BuildConfig.IS_DEBUG_MENU_ENABLED),
    )
    private var refreshRequested = MutableStateFlow(0)

    private val uid: String? get() = authRepository.currentUser()?.uid

    val uiState: StateFlow<AccountUiState> = run {
        val currentUid = uid
        if (currentUid == null) {
            localState.update { it.copy(isLoading = false, errorMessage = "Not signed in.") }
            localState
        } else {
            combine(
                localState,
                refreshRequested,
                accountRepository.observeAccountSummary(currentUid),
                entitlementRepository.state,
            ) { local, _, summaryResult, entitlementState ->
                when (summaryResult) {
                    is DomainResult.Success -> local.copy(
                        isLoading = false,
                        displayName = summaryResult.value.displayName?.takeIf { it.isNotBlank() } ?: "LocalBuzz member",
                        photoUrl = summaryResult.value.photoUrl,
                        approximateAreaLabel = summaryResult.value.approximateAreaLabel,
                        supporterBadge = summaryResult.value.supporterBadge,
                        isBusinessOwner = summaryResult.value.isBusinessOwner,
                        isModerator = UserRole.MODERATOR in summaryResult.value.roles,
                        isAdmin = UserRole.ADMIN in summaryResult.value.roles,
                        planBadge = entitlementState.toPlanBadge(),
                        errorMessage = null,
                    )
                    is DomainResult.Failure -> local.copy(isLoading = false, errorMessage = "Couldn't load your account.")
                }
            }
        }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = localState.value,
        )

    fun onAction(action: AccountUiAction) {
        when (action) {
            AccountUiAction.SignOutRequested -> localState.update { it.copy(isSignOutDialogVisible = true) }
            AccountUiAction.SignOutConfirmed -> {
                localState.update { it.copy(isSignOutDialogVisible = false) }
                viewModelScope.launch {
                    sessionCoordinator.signOut()
                    localState.update { it.copy(didSignOut = true) }
                }
            }
            AccountUiAction.SignOutDismissed -> localState.update { it.copy(isSignOutDialogVisible = false) }
            AccountUiAction.Retry -> refreshRequested.update { it + 1 }
        }
    }
}

private fun RevenueCatEntitlementState.toPlanBadge(): PlanBadge = when (this) {
    is RevenueCatEntitlementState.Pro -> PlanBadge.PRO
    is RevenueCatEntitlementState.BillingIssue -> PlanBadge.BILLING_ISSUE
    is RevenueCatEntitlementState.Free, is RevenueCatEntitlementState.Expired -> PlanBadge.FREE
    else -> PlanBadge.UNKNOWN
}
