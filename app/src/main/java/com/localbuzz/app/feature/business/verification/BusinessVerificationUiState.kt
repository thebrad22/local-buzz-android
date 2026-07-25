package com.localbuzz.app.feature.business.verification

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus

data class BusinessVerificationUiState(
    val isLoading: Boolean = true,
    val error: DomainError? = null,
    val currentStatus: BusinessVerificationStatus = BusinessVerificationStatus.UNVERIFIED,
    val selectedMethod: BusinessVerificationRequestMethod = BusinessVerificationRequestMethod.MANUAL,
    val businessEmail: String = "",
    val businessPhone: String = "",
    val notes: String = "",
    val documentLocalUri: String? = null,
    val documentUploadProgress: Float? = null,
    val documentMimeType: String? = null,
    val isSubmitting: Boolean = false,
    val fieldErrors: List<String> = emptyList(),
    val transientMessage: String? = null,
    val didSubmit: Boolean = false,
)

sealed interface BusinessVerificationAction {
    data object Retry : BusinessVerificationAction
    data class MethodSelected(val method: BusinessVerificationRequestMethod) : BusinessVerificationAction
    data class BusinessEmailChanged(val value: String) : BusinessVerificationAction
    data class BusinessPhoneChanged(val value: String) : BusinessVerificationAction
    data class NotesChanged(val value: String) : BusinessVerificationAction
    data class DocumentSelected(val localUri: String, val mimeType: String) : BusinessVerificationAction
    data object RemoveDocument : BusinessVerificationAction
    data object Submit : BusinessVerificationAction
    data object TransientMessageShown : BusinessVerificationAction
}
