package com.localbuzz.app.feature.account.delete

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessDisposition
import com.localbuzz.app.domain.repository.AccountDeletionRepository
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.usecase.account.InitiateAccountDeletionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountDeletionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val accountDeletionRepository: AccountDeletionRepository,
    private val initiateAccountDeletionUseCase: InitiateAccountDeletionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AccountDeletionUiState(signInMethod = authRepository.currentUser()?.signInMethods?.firstOrNull() ?: com.localbuzz.app.domain.model.SignInMethod.UNKNOWN),
    )
    val uiState: StateFlow<AccountDeletionUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid

    init {
        loadOwnedBusinesses()
    }

    private fun loadOwnedBusinesses() {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(isLoadingBusinesses = false) }
            return
        }
        viewModelScope.launch {
            when (val result = accountDeletionRepository.getOwnedBusinesses(currentUid)) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoadingBusinesses = false, ownedBusinesses = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoadingBusinesses = false, submitError = "Couldn't check your businesses.") }
            }
        }
    }

    fun onAction(action: AccountDeletionUiAction) {
        when (action) {
            AccountDeletionUiAction.ContinueFromExplanation -> _uiState.update { it.copy(currentStep = DeletionStep.SUBSCRIPTION) }
            is AccountDeletionUiAction.SubscriptionWarningAcknowledged ->
                _uiState.update { it.copy(acknowledgedSubscriptionWarning = action.value) }
            AccountDeletionUiAction.ContinueFromSubscription -> {
                if (!_uiState.value.acknowledgedSubscriptionWarning) return
                val nextStep = if (_uiState.value.ownedBusinesses.isEmpty()) DeletionStep.REAUTHENTICATION else DeletionStep.BUSINESS_DISPOSITION
                _uiState.update { it.copy(currentStep = nextStep) }
            }
            is AccountDeletionUiAction.BusinessDispositionChanged -> _uiState.update {
                it.copy(dispositionChoices = it.dispositionChoices + (action.businessId to action.choice))
            }
            is AccountDeletionUiAction.BusinessTransferTargetChanged -> _uiState.update {
                it.copy(transferTargets = it.transferTargets + (action.businessId to action.uid))
            }
            AccountDeletionUiAction.ContinueFromBusinessDisposition -> {
                if (!_uiState.value.canContinueFromBusinessDisposition) return
                _uiState.update { it.copy(currentStep = DeletionStep.REAUTHENTICATION) }
            }
            is AccountDeletionUiAction.ReauthPasswordChanged -> _uiState.update { it.copy(reauthPassword = action.value) }
            AccountDeletionUiAction.ReauthenticateWithEmail -> reauthenticateWithEmail()
            is AccountDeletionUiAction.ReauthenticateWithGoogle -> reauthenticateWithGoogle(action.idToken)
            AccountDeletionUiAction.ContinueFromReauthentication -> {
                if (!_uiState.value.reauthCompleted) return
                _uiState.update { it.copy(currentStep = DeletionStep.FINAL_CONFIRMATION) }
            }
            is AccountDeletionUiAction.FinalConfirmationTextChanged -> _uiState.update { it.copy(finalConfirmationText = action.value) }
            AccountDeletionUiAction.ConfirmDeletion -> confirmDeletion()
            AccountDeletionUiAction.BackStep -> backStep()
            AccountDeletionUiAction.ErrorShown -> _uiState.update { it.copy(submitError = null, reauthError = null) }
        }
    }

    private fun backStep() {
        val previous = when (_uiState.value.currentStep) {
            DeletionStep.EXPLANATION -> DeletionStep.EXPLANATION
            DeletionStep.SUBSCRIPTION -> DeletionStep.EXPLANATION
            DeletionStep.BUSINESS_DISPOSITION -> DeletionStep.SUBSCRIPTION
            DeletionStep.REAUTHENTICATION -> if (_uiState.value.ownedBusinesses.isEmpty()) DeletionStep.SUBSCRIPTION else DeletionStep.BUSINESS_DISPOSITION
            DeletionStep.FINAL_CONFIRMATION -> DeletionStep.REAUTHENTICATION
        }
        _uiState.update { it.copy(currentStep = previous) }
    }

    private fun reauthenticateWithEmail() {
        val email = authRepository.currentUser()?.email ?: return
        val password = _uiState.value.reauthPassword
        if (password.isBlank()) return
        _uiState.update { it.copy(isReauthenticating = true, reauthError = null) }
        viewModelScope.launch {
            val result = authRepository.reauthenticateWithEmail(email, password)
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isReauthenticating = false, reauthCompleted = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isReauthenticating = false, reauthError = "That password wasn't correct.") }
            }
        }
    }

    private fun reauthenticateWithGoogle(idToken: String) {
        _uiState.update { it.copy(isReauthenticating = true, reauthError = null) }
        viewModelScope.launch {
            val result = authRepository.reauthenticateWithGoogle(idToken)
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isReauthenticating = false, reauthCompleted = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isReauthenticating = false, reauthError = "Couldn't verify your Google account.") }
            }
        }
    }

    private fun confirmDeletion() {
        val currentUid = uid ?: return
        if (!_uiState.value.canConfirmFinalDeletion || !_uiState.value.reauthCompleted) return
        val state = _uiState.value
        val dispositions = state.ownedBusinesses.mapNotNull { business ->
            state.dispositionChoices[business.id]?.let { choice ->
                BusinessDisposition(businessId = business.id, choice = choice, transferToUid = state.transferTargets[business.id])
            }
        }
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            val result = initiateAccountDeletionUseCase(
                uid = currentUid,
                ownedBusinesses = state.ownedBusinesses,
                businessDispositions = dispositions,
                acknowledgedSubscriptionWarning = state.acknowledgedSubscriptionWarning,
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, submitSucceeded = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSubmitting = false, submitError = "Couldn't submit your deletion request — try again.") }
            }
        }
    }
}
