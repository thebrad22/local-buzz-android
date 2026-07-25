package com.localbuzz.app.feature.account.delete

import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessDispositionChoice
import com.localbuzz.app.domain.model.SignInMethod

enum class DeletionStep { EXPLANATION, SUBSCRIPTION, BUSINESS_DISPOSITION, REAUTHENTICATION, FINAL_CONFIRMATION }

private const val CONFIRMATION_PHRASE = "DELETE"

data class AccountDeletionUiState(
    val currentStep: DeletionStep = DeletionStep.EXPLANATION,
    val isLoadingBusinesses: Boolean = true,
    val ownedBusinesses: List<Business> = emptyList(),
    val dispositionChoices: Map<String, BusinessDispositionChoice> = emptyMap(),
    val transferTargets: Map<String, String> = emptyMap(),
    val acknowledgedSubscriptionWarning: Boolean = false,
    val signInMethod: SignInMethod = SignInMethod.UNKNOWN,
    val reauthPassword: String = "",
    val isReauthenticating: Boolean = false,
    val reauthCompleted: Boolean = false,
    val reauthError: String? = null,
    val finalConfirmationText: String = "",
    val isSubmitting: Boolean = false,
    val submitError: String? = null,
    val submitSucceeded: Boolean = false,
) {
    val canContinueFromBusinessDisposition: Boolean
        get() = ownedBusinesses.all { it.id in dispositionChoices } &&
            dispositionChoices.filterValues { it == BusinessDispositionChoice.TRANSFER }
                .keys.all { transferTargets[it]?.isNotBlank() == true }

    val canConfirmFinalDeletion: Boolean
        get() = !isSubmitting && finalConfirmationText.trim().equals(CONFIRMATION_PHRASE, ignoreCase = false)

    val confirmationPhrase: String get() = CONFIRMATION_PHRASE
}

sealed interface AccountDeletionUiAction {
    data object ContinueFromExplanation : AccountDeletionUiAction
    data class SubscriptionWarningAcknowledged(val value: Boolean) : AccountDeletionUiAction
    data object ContinueFromSubscription : AccountDeletionUiAction
    data class BusinessDispositionChanged(val businessId: String, val choice: BusinessDispositionChoice) : AccountDeletionUiAction
    data class BusinessTransferTargetChanged(val businessId: String, val uid: String) : AccountDeletionUiAction
    data object ContinueFromBusinessDisposition : AccountDeletionUiAction
    data class ReauthPasswordChanged(val value: String) : AccountDeletionUiAction
    data object ReauthenticateWithEmail : AccountDeletionUiAction
    data class ReauthenticateWithGoogle(val idToken: String) : AccountDeletionUiAction
    data object ContinueFromReauthentication : AccountDeletionUiAction
    data class FinalConfirmationTextChanged(val value: String) : AccountDeletionUiAction
    data object ConfirmDeletion : AccountDeletionUiAction
    data object BackStep : AccountDeletionUiAction
    data object ErrorShown : AccountDeletionUiAction
}
