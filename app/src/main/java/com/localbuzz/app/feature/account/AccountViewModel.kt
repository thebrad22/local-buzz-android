package com.localbuzz.app.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.billing.EntitlementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(
    entitlementRepository: EntitlementRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(
        AccountUiState(isDebugMenuAvailable = BuildConfig.IS_DEBUG_MENU_ENABLED),
    )

    val uiState: StateFlow<AccountUiState> = combine(
        localState,
        entitlementRepository.entitlementStatus,
    ) { local, entitlement ->
        local.copy(isProActive = entitlement.isProActive)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value,
    )

    fun onAction(action: AccountUiAction) {
        when (action) {
            AccountUiAction.SignOutRequested -> localState.update { it.copy(isSignOutDialogVisible = true) }
            AccountUiAction.SignOutConfirmed -> localState.update { it.copy(isSignOutDialogVisible = false) }
            AccountUiAction.SignOutDismissed -> localState.update { it.copy(isSignOutDialogVisible = false) }
        }
    }
}
