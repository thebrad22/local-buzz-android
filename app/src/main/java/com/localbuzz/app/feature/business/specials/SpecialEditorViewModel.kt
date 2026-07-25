package com.localbuzz.app.feature.business.specials

import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import com.localbuzz.app.domain.usecase.business.SpecialFormValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class SpecialEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val specialRepository: SpecialRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val businessId: String = requireNotNull(savedStateHandle.get<String>("businessId"))
    private val routeSpecialId: String? = savedStateHandle.get<String>("specialId")
    private val workingSpecialId: String = routeSpecialId ?: UUID.randomUUID().toString()
    private var hasCreatedDocument = routeSpecialId != null
    private var business: Business? = null

    private val _uiState = MutableStateFlow(SpecialEditorUiState(isEditMode = routeSpecialId != null, specialId = workingSpecialId))
    val uiState: StateFlow<SpecialEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            business = (businessRepository.getBusiness(businessId) as? DomainResult.Success)?.value
            if (routeSpecialId != null) load(routeSpecialId) else _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun onAction(action: SpecialEditorAction) {
        when (action) {
            SpecialEditorAction.Retry -> routeSpecialId?.let { load(it) }
            is SpecialEditorAction.TitleChanged -> _uiState.update { it.copy(title = action.value) }
            is SpecialEditorAction.DescriptionChanged -> _uiState.update { it.copy(description = action.value) }
            is SpecialEditorAction.ImageSelected -> uploadImage(action.localUri)
            SpecialEditorAction.RemoveImage -> _uiState.update { it.copy(imageLocalUri = null, imageRemoteUrl = null) }
            is SpecialEditorAction.OriginalPriceChanged -> _uiState.update { it.copy(originalPrice = action.value) }
            is SpecialEditorAction.OfferPriceChanged -> _uiState.update { it.copy(offerPrice = action.value) }
            is SpecialEditorAction.CurrencyChanged -> _uiState.update { it.copy(currency = action.value) }
            is SpecialEditorAction.CouponCodeChanged -> _uiState.update { it.copy(couponCode = action.value) }
            is SpecialEditorAction.TermsChanged -> _uiState.update { it.copy(terms = action.value) }
            is SpecialEditorAction.StartsAtChanged -> _uiState.update { it.copy(startsAtEpochSeconds = action.epochSeconds) }
            is SpecialEditorAction.ExpiresAtChanged -> _uiState.update { it.copy(expiresAtEpochSeconds = action.epochSeconds) }
            is SpecialEditorAction.RedemptionUrlChanged -> _uiState.update { it.copy(redemptionUrl = action.value) }
            is SpecialEditorAction.RedemptionInstructionsChanged -> _uiState.update { it.copy(redemptionInstructions = action.value) }
            is SpecialEditorAction.InStoreChanged -> _uiState.update { it.copy(inStore = action.value) }
            is SpecialEditorAction.OnlineChanged -> _uiState.update { it.copy(online = action.value) }
            is SpecialEditorAction.QuantityCapChanged -> _uiState.update { it.copy(quantityCap = action.value) }
            SpecialEditorAction.TogglePreview -> _uiState.update { it.copy(showPreview = !it.showPreview) }
            SpecialEditorAction.SaveDraft -> save()
            SpecialEditorAction.Publish -> publish()
            SpecialEditorAction.Unpublish -> transition { businessManagementRepository.unpublishSpecial(workingSpecialId) }
            SpecialEditorAction.Duplicate -> duplicate()
            SpecialEditorAction.SoftDelete -> transition(onSuccess = { _uiState.update { it.copy(didDelete = true) } }) {
                businessManagementRepository.softDeleteSpecial(workingSpecialId)
            }
            SpecialEditorAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load(specialId: String) {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = specialRepository.getSpecial(specialId)) {
                is DomainResult.Success -> hydrate(result.value)
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private fun hydrate(special: Special) {
        _uiState.update {
            it.copy(
                isLoading = false, status = special.status, title = special.title, description = special.description.orEmpty(),
                imageRemoteUrl = special.imageUrl, originalPrice = special.originalPrice?.toString().orEmpty(),
                offerPrice = special.offerPrice?.toString().orEmpty(), currency = special.currency.orEmpty(),
                couponCode = special.couponCode.orEmpty(), terms = special.terms.orEmpty(),
                startsAtEpochSeconds = special.startsAt.epochSecond, expiresAtEpochSeconds = special.expiresAt.epochSecond,
                redemptionUrl = special.redemptionUrl.orEmpty(), redemptionInstructions = special.redemptionInstructions.orEmpty(),
                inStore = special.inStore, online = special.online, quantityCap = special.quantityCap?.toString().orEmpty(),
            )
        }
    }

    private fun validationErrors(state: SpecialEditorUiState): List<String> {
        val startsAt = state.startsAtEpochSeconds?.let { Instant.ofEpochSecond(it) } ?: Instant.now()
        val expiresAt = state.expiresAtEpochSeconds?.let { Instant.ofEpochSecond(it) } ?: startsAt.plusSeconds(3600)
        return SpecialFormValidation.validate(
            state.title, state.description.ifBlank { null }, startsAt, expiresAt,
            state.originalPrice.toDoubleOrNull(), state.offerPrice.toDoubleOrNull(), state.couponCode.ifBlank { null },
            state.redemptionUrl.ifBlank { null }, state.quantityCap.toIntOrNull(), state.inStore, state.online,
        )
    }

    private suspend fun performSave(): DomainResult<Unit> {
        val state = _uiState.value
        val startsAt = state.startsAtEpochSeconds?.let { Instant.ofEpochSecond(it) } ?: Instant.now()
        val expiresAt = state.expiresAtEpochSeconds?.let { Instant.ofEpochSecond(it) } ?: startsAt.plusSeconds(3600)
        val originalPrice = state.originalPrice.toDoubleOrNull()
        val offerPrice = state.offerPrice.toDoubleOrNull()
        val quantityCap = state.quantityCap.toIntOrNull()

        val result = if (!hasCreatedDocument) {
            val currentBusiness = business
            businessManagementRepository.createSpecialDraft(
                specialId = workingSpecialId, ownerUid = authRepository.currentUser()?.uid.orEmpty(), businessId = businessId,
                title = state.title.trim(), normalizedTitle = state.title.trim().lowercase(), description = state.description.trim().ifBlank { null },
                imageUrl = state.imageRemoteUrl, originalPrice = originalPrice, offerPrice = offerPrice, currency = state.currency.trim().ifBlank { null },
                couponCode = state.couponCode.trim().ifBlank { null }, terms = state.terms.trim().ifBlank { null }, startsAt = startsAt, expiresAt = expiresAt,
                redemptionUrl = state.redemptionUrl.trim().ifBlank { null }, redemptionInstructions = state.redemptionInstructions.trim().ifBlank { null },
                inStore = state.inStore, online = state.online, quantityCap = quantityCap, address = currentBusiness?.address,
                geo = currentBusiness?.geo, geohash = currentBusiness?.geohash, city = currentBusiness?.city, state = currentBusiness?.state,
                country = currentBusiness?.country, timezone = currentBusiness?.timezone,
            )
        } else {
            businessManagementRepository.updateSpecial(
                specialId = workingSpecialId, title = state.title.trim(), normalizedTitle = state.title.trim().lowercase(),
                description = state.description.trim().ifBlank { null }, imageUrl = state.imageRemoteUrl, originalPrice = originalPrice,
                offerPrice = offerPrice, currency = state.currency.trim().ifBlank { null }, couponCode = state.couponCode.trim().ifBlank { null },
                terms = state.terms.trim().ifBlank { null }, startsAt = startsAt, expiresAt = expiresAt,
                redemptionUrl = state.redemptionUrl.trim().ifBlank { null }, redemptionInstructions = state.redemptionInstructions.trim().ifBlank { null },
                inStore = state.inStore, online = state.online, quantityCap = quantityCap,
            )
        }
        if (result is DomainResult.Success) hasCreatedDocument = true
        return result
    }

    private fun save() {
        val errors = validationErrors(_uiState.value)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }
        _uiState.update { it.copy(isSaving = true, fieldErrors = emptyList()) }
        viewModelScope.launch {
            when (performSave()) {
                is DomainResult.Success -> _uiState.update { it.copy(isSaving = false, transientMessage = "Draft saved.") }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, transientMessage = "Couldn't save — try again.") }
            }
        }
    }

    private fun publish() {
        val errors = validationErrors(_uiState.value)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }
        _uiState.update { it.copy(isSaving = true, fieldErrors = emptyList()) }
        viewModelScope.launch {
            val saveResult = performSave()
            if (saveResult is DomainResult.Failure) {
                _uiState.update { it.copy(isSaving = false, transientMessage = "Couldn't save — try again.") }
                return@launch
            }
            when (businessManagementRepository.publishSpecial(workingSpecialId)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(isSaving = false, status = com.localbuzz.app.domain.model.SpecialStatus.PUBLISHED, transientMessage = "Published.")
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, transientMessage = "Couldn't publish — try again.") }
            }
        }
    }

    private fun duplicate() {
        viewModelScope.launch {
            when (val original = specialRepository.getSpecial(workingSpecialId)) {
                is DomainResult.Success -> {
                    val newId = UUID.randomUUID().toString()
                    when (businessManagementRepository.duplicateSpecial(newId, original.value)) {
                        is DomainResult.Success -> _uiState.update { it.copy(duplicatedSpecialId = newId) }
                        is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't duplicate — try again.") }
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't duplicate — try again.") }
            }
        }
    }

    private fun transition(onSuccess: () -> Unit = {}, block: suspend () -> DomainResult<Unit>) {
        viewModelScope.launch {
            when (block()) {
                is DomainResult.Success -> {
                    onSuccess()
                    routeSpecialId?.let { load(it) }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't complete that action — try again.") }
            }
        }
    }

    private fun uploadImage(localUri: String) {
        _uiState.update { it.copy(imageLocalUri = localUri, imageUploadProgress = 0f) }
        viewModelScope.launch {
            val result = businessManagementRepository.uploadSpecialImage(businessId, workingSpecialId, localUri.toUri()) { progress ->
                _uiState.update { it.copy(imageUploadProgress = progress) }
            }
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(imageRemoteUrl = result.value, imageUploadProgress = null) }
                is DomainResult.Failure -> _uiState.update { it.copy(imageUploadProgress = null, transientMessage = "Image upload failed.") }
            }
        }
    }
}
