package com.localbuzz.app.feature.business.edit

import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.usecase.business.BusinessCategory
import com.localbuzz.app.domain.usecase.business.BusinessHoursValidation
import com.localbuzz.app.domain.usecase.business.BusinessProfileValidation
import com.localbuzz.app.feature.business.BusinessManagementRoutes
import com.localbuzz.app.feature.business.register.SocialPlatform
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EditBusinessViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val businessRepository: BusinessRepository,
    private val geocodingRepository: GeocodingRepository,
) : ViewModel() {

    val businessId: String = savedStateHandle.toRoute<BusinessManagementRoutes.EditBusiness>().businessId

    private val _uiState = MutableStateFlow(EditBusinessUiState())
    val uiState: StateFlow<EditBusinessUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: EditBusinessAction) {
        when (action) {
            EditBusinessAction.Retry -> load()
            is EditBusinessAction.NameChanged -> _uiState.update { it.copy(name = action.value) }
            is EditBusinessAction.CategorySelected -> _uiState.update { it.copy(category = action.value) }
            is EditBusinessAction.DescriptionChanged -> _uiState.update { it.copy(description = action.value) }
            is EditBusinessAction.EmailChanged -> _uiState.update { it.copy(email = action.value) }
            is EditBusinessAction.PhoneChanged -> _uiState.update { it.copy(phone = action.value) }
            is EditBusinessAction.WebsiteChanged -> _uiState.update { it.copy(websiteUrl = action.value) }
            is EditBusinessAction.SocialLinkChanged -> _uiState.update { it.copy(socialLinks = it.socialLinks.withPlatform(action.platform, action.value)) }
            is EditBusinessAction.AddressLine1Changed -> _uiState.update { it.copy(addressLine1 = action.value) }
            is EditBusinessAction.AddressLine2Changed -> _uiState.update { it.copy(addressLine2 = action.value) }
            is EditBusinessAction.CityChanged -> _uiState.update { it.copy(city = action.value) }
            is EditBusinessAction.StateChanged -> _uiState.update { it.copy(state = action.value) }
            is EditBusinessAction.PostalCodeChanged -> _uiState.update { it.copy(postalCode = action.value) }
            is EditBusinessAction.CountryChanged -> _uiState.update { it.copy(country = action.value) }
            is EditBusinessAction.ToggleDayClosed -> updateDay(action.day) { it.copy(closed = !it.closed, intervals = if (!it.closed) emptyList() else it.intervals) }
            is EditBusinessAction.AddInterval -> updateDay(action.day) { it.copy(closed = false, intervals = it.intervals + OpeningInterval("09:00", "17:00")) }
            is EditBusinessAction.UpdateInterval -> updateDay(action.day) { current ->
                current.copy(intervals = current.intervals.mapIndexed { i, interval -> if (i == action.index) OpeningInterval(action.opensAt, action.closesAt) else interval })
            }
            is EditBusinessAction.RemoveInterval -> updateDay(action.day) { it.copy(intervals = it.intervals.filterIndexed { i, _ -> i != action.index }) }
            is EditBusinessAction.CopyToOtherDays -> _uiState.update { it.copy(weeklyHours = BusinessHoursValidation.copyToOtherDays(it.weeklyHours, action.sourceDay, action.targetDays)) }
            is EditBusinessAction.LogoSelected -> uploadLogo(action.localUri)
            EditBusinessAction.RemoveLogo -> removeLogo()
            is EditBusinessAction.CoverSelected -> uploadCover(action.localUri)
            EditBusinessAction.RemoveCover -> removeCover()
            EditBusinessAction.Save -> save()
            EditBusinessAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = businessRepository.getBusiness(businessId)) {
                is DomainResult.Success -> {
                    val business = result.value
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            name = business.name,
                            category = BusinessCategory.fromValue(business.category),
                            description = business.description.orEmpty(),
                            email = business.email.orEmpty(),
                            phone = business.phone.orEmpty(),
                            websiteUrl = business.websiteUrl.orEmpty(),
                            socialLinks = business.socialLinks,
                            addressLine1 = business.address?.line1.orEmpty(),
                            addressLine2 = business.address?.line2.orEmpty(),
                            city = business.address?.city.orEmpty(),
                            state = business.address?.state.orEmpty(),
                            postalCode = business.address?.postalCode.orEmpty(),
                            country = business.address?.country.orEmpty(),
                            geo = business.geo,
                            timezone = business.timezone,
                            weeklyHours = business.hours?.weekly ?: BusinessHoursValidation.emptyWeek(),
                            logoUrl = business.logoUrl,
                            coverImageUrl = business.coverImageUrl,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private fun save() {
        val state = _uiState.value
        val address = Address(state.addressLine1, state.addressLine2.ifBlank { null }, state.city, state.state, state.postalCode, state.country)
        val errors = listOfNotNull(
            BusinessProfileValidation.validateName(state.name),
            BusinessProfileValidation.validateCategory(state.category?.value),
            BusinessProfileValidation.validateDescription(state.description.ifBlank { null }),
            BusinessProfileValidation.validateEmail(state.email.ifBlank { null }),
            BusinessProfileValidation.validatePhone(state.phone.ifBlank { null }),
            BusinessProfileValidation.validateUrl(state.websiteUrl.ifBlank { null }, "Website"),
        ) + BusinessProfileValidation.validateAddress(address) +
            BusinessHoursValidation.validate(BusinessHours(state.timezone ?: "UTC", state.weeklyHours)).values.flatten()

        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }

        _uiState.update { it.copy(isSaving = true, fieldErrors = emptyList()) }
        viewModelScope.launch {
            val resolved = geocodingRepository.resolveManual(address.city, address.state, address.country, address.postalCode)
            val profileResult = businessManagementRepository.updateBusinessProfile(
                businessId, name = state.name.trim(), description = state.description.trim().ifBlank { null },
                email = state.email.trim().ifBlank { null }, phone = state.phone.trim().ifBlank { null },
                websiteUrl = state.websiteUrl.trim().ifBlank { null }, socialLinks = state.socialLinks,
            )
            val locationResult = businessManagementRepository.updateBusinessLocation(
                businessId, category = state.category?.value, address = address, geo = resolved?.geo ?: state.geo,
                geohash = resolved?.geohash, city = address.city, state = address.state, country = address.country,
                timezone = resolved?.timezone ?: state.timezone,
            )
            val hoursResult = businessManagementRepository.updateBusinessHours(businessId, BusinessHours(resolved?.timezone ?: state.timezone ?: "UTC", state.weeklyHours))

            val failed = listOf(profileResult, locationResult, hoursResult).any { it is DomainResult.Failure }
            _uiState.update {
                it.copy(isSaving = false, didSave = !failed, transientMessage = if (failed) "Some changes couldn't be saved — try again." else null)
            }
        }
    }

    private fun updateDay(day: String, transform: (DayHours) -> DayHours) {
        _uiState.update { state ->
            val current = state.weeklyHours[day] ?: DayHours()
            state.copy(weeklyHours = state.weeklyHours + (day to transform(current)))
        }
    }

    private fun uploadLogo(localUri: String) {
        _uiState.update { it.copy(logoUploadProgress = 0f) }
        viewModelScope.launch {
            val result = businessManagementRepository.uploadLogo(businessId, localUri.toUri()) { progress ->
                _uiState.update { it.copy(logoUploadProgress = progress) }
            }
            when (result) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(logoUrl = result.value, logoUploadProgress = null) }
                    businessManagementRepository.updateBusinessProfile(businessId, logoUrl = result.value)
                }
                is DomainResult.Failure -> _uiState.update { it.copy(logoUploadProgress = null, transientMessage = "Logo upload failed.") }
            }
        }
    }

    private fun uploadCover(localUri: String) {
        _uiState.update { it.copy(coverUploadProgress = 0f) }
        viewModelScope.launch {
            val result = businessManagementRepository.uploadCover(businessId, localUri.toUri()) { progress ->
                _uiState.update { it.copy(coverUploadProgress = progress) }
            }
            when (result) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(coverImageUrl = result.value, coverUploadProgress = null) }
                    businessManagementRepository.updateBusinessProfile(businessId, coverImageUrl = result.value)
                }
                is DomainResult.Failure -> _uiState.update { it.copy(coverUploadProgress = null, transientMessage = "Cover upload failed.") }
            }
        }
    }

    private fun removeLogo() {
        val current = _uiState.value.logoUrl
        _uiState.update { it.copy(logoUrl = null) }
        viewModelScope.launch {
            current?.let { businessManagementRepository.deleteUploadedAsset(it) }
            businessManagementRepository.removeLogo(businessId)
        }
    }

    private fun removeCover() {
        val current = _uiState.value.coverImageUrl
        _uiState.update { it.copy(coverImageUrl = null) }
        viewModelScope.launch {
            current?.let { businessManagementRepository.deleteUploadedAsset(it) }
            businessManagementRepository.removeCover(businessId)
        }
    }
}

private fun SocialLinks.withPlatform(platform: SocialPlatform, value: String): SocialLinks = when (platform) {
    SocialPlatform.FACEBOOK -> copy(facebook = value.ifBlank { null })
    SocialPlatform.INSTAGRAM -> copy(instagram = value.ifBlank { null })
    SocialPlatform.X -> copy(x = value.ifBlank { null })
    SocialPlatform.TIKTOK -> copy(tiktok = value.ifBlank { null })
    SocialPlatform.YOUTUBE -> copy(youtube = value.ifBlank { null })
    SocialPlatform.LINKEDIN -> copy(linkedin = value.ifBlank { null })
}
