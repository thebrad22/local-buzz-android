package com.localbuzz.app.feature.business.verification

import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationRequest.Companion.MAX_NOTES_LENGTH
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.feature.business.BusinessManagementRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class BusinessVerificationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val businessId: String = savedStateHandle.toRoute<BusinessManagementRoutes.BusinessVerification>().businessId

    private val _uiState = MutableStateFlow(BusinessVerificationUiState())
    val uiState: StateFlow<BusinessVerificationUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: BusinessVerificationAction) {
        when (action) {
            BusinessVerificationAction.Retry -> load()
            is BusinessVerificationAction.MethodSelected -> _uiState.update { it.copy(selectedMethod = action.method) }
            is BusinessVerificationAction.BusinessEmailChanged -> _uiState.update { it.copy(businessEmail = action.value) }
            is BusinessVerificationAction.BusinessPhoneChanged -> _uiState.update { it.copy(businessPhone = action.value) }
            is BusinessVerificationAction.NotesChanged -> _uiState.update { it.copy(notes = action.value) }
            is BusinessVerificationAction.DocumentSelected -> _uiState.update { it.copy(documentLocalUri = action.localUri, documentMimeType = action.mimeType) }
            BusinessVerificationAction.RemoveDocument -> _uiState.update { it.copy(documentLocalUri = null, documentMimeType = null) }
            BusinessVerificationAction.Submit -> submit()
            BusinessVerificationAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = businessRepository.getBusiness(businessId)) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, currentStatus = result.value.verificationStatus) }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        val currentUid = authRepository.currentUser()?.uid
        if (currentUid == null) {
            _uiState.update { it.copy(transientMessage = "Sign in to submit verification.") }
            return
        }
        val errors = buildList {
            if (state.selectedMethod == BusinessVerificationRequestMethod.DOMAIN_EMAIL && state.businessEmail.isBlank()) add("Enter your business email.")
            if (state.selectedMethod == BusinessVerificationRequestMethod.PHONE && state.businessPhone.isBlank()) add("Enter your business phone number.")
            if (state.selectedMethod == BusinessVerificationRequestMethod.DOCUMENT && state.documentLocalUri == null) add("Attach a proof document.")
            if (state.notes.length > MAX_NOTES_LENGTH) add("Notes must be $MAX_NOTES_LENGTH characters or fewer.")
        }
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }

        _uiState.update { it.copy(isSubmitting = true, fieldErrors = emptyList()) }
        viewModelScope.launch {
            var evidenceStoragePath: String? = null
            if (state.selectedMethod == BusinessVerificationRequestMethod.DOCUMENT && state.documentLocalUri != null && state.documentMimeType != null) {
                // A client-generated folder name for the Storage upload — it does not need to equal the
                // eventual Firestore requestId (submitVerificationRequest auto-generates that), it's just
                // an opaque grouping segment matching storage.rules' `{requestId}` wildcard.
                val stagingId = UUID.randomUUID().toString()
                val uploadResult = businessManagementRepository.uploadVerificationDocument(
                    businessId, stagingId, state.documentLocalUri.toUri(), state.documentMimeType,
                ) { progress -> _uiState.update { it.copy(documentUploadProgress = progress) } }
                when (uploadResult) {
                    is DomainResult.Success -> evidenceStoragePath = uploadResult.value
                    is DomainResult.Failure -> {
                        _uiState.update { it.copy(isSubmitting = false, documentUploadProgress = null, transientMessage = "Document upload failed — try again.") }
                        return@launch
                    }
                }
            }

            val result = businessManagementRepository.submitVerificationRequest(
                businessId = businessId, requesterUid = currentUid, method = state.selectedMethod,
                businessEmail = state.businessEmail.trim().ifBlank { null }, businessPhone = state.businessPhone.trim().ifBlank { null },
                evidenceStoragePath = evidenceStoragePath, notes = state.notes.trim().ifBlank { null },
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, documentUploadProgress = null, didSubmit = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSubmitting = false, documentUploadProgress = null, transientMessage = "Couldn't submit — try again.") }
            }
        }
    }
}
