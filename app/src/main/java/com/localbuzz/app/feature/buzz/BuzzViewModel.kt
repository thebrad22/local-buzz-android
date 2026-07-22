package com.localbuzz.app.feature.buzz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.billing.EntitlementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * Real-time messaging is out of scope for this chunk (APP_SPEC.md §4.3 says
 * so explicitly). This ViewModel only tracks the Pro paywall gate — reading
 * [EntitlementRepository] means the composer flips on automatically once
 * real entitlements exist, with no UI code changes needed.
 */
@HiltViewModel
class BuzzViewModel @Inject constructor(
    entitlementRepository: EntitlementRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(BuzzUiState())

    val uiState: StateFlow<BuzzUiState> = combine(
        localState,
        entitlementRepository.entitlementStatus,
    ) { local, entitlement ->
        local.copy(isProActive = entitlement.isProActive)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BuzzUiState(),
    )

    fun onAction(action: BuzzUiAction) {
        when (action) {
            BuzzUiAction.DismissGuidelines -> localState.update { it.copy(isGuidelinesBannerDismissed = true) }
        }
    }
}
