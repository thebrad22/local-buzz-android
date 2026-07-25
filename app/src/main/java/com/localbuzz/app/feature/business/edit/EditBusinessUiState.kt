package com.localbuzz.app.feature.business.edit

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.usecase.business.BusinessCategory
import com.localbuzz.app.domain.usecase.business.BusinessHoursValidation
import com.localbuzz.app.feature.business.register.SocialPlatform

data class EditBusinessUiState(
    val isLoading: Boolean = true,
    val error: DomainError? = null,
    val name: String = "",
    val category: BusinessCategory? = null,
    val description: String = "",
    val email: String = "",
    val phone: String = "",
    val websiteUrl: String = "",
    val socialLinks: SocialLinks = SocialLinks(),
    val addressLine1: String = "",
    val addressLine2: String = "",
    val city: String = "",
    val state: String = "",
    val postalCode: String = "",
    val country: String = "",
    val geo: GeoLocation? = null,
    val timezone: String? = null,
    val weeklyHours: Map<String, DayHours> = BusinessHoursValidation.emptyWeek(),
    val logoUrl: String? = null,
    val coverImageUrl: String? = null,
    val logoUploadProgress: Float? = null,
    val coverUploadProgress: Float? = null,
    val isSaving: Boolean = false,
    val fieldErrors: List<String> = emptyList(),
    val transientMessage: String? = null,
    val didSave: Boolean = false,
)

sealed interface EditBusinessAction {
    data object Retry : EditBusinessAction
    data class NameChanged(val value: String) : EditBusinessAction
    data class CategorySelected(val value: BusinessCategory) : EditBusinessAction
    data class DescriptionChanged(val value: String) : EditBusinessAction
    data class EmailChanged(val value: String) : EditBusinessAction
    data class PhoneChanged(val value: String) : EditBusinessAction
    data class WebsiteChanged(val value: String) : EditBusinessAction
    data class SocialLinkChanged(val platform: SocialPlatform, val value: String) : EditBusinessAction
    data class AddressLine1Changed(val value: String) : EditBusinessAction
    data class AddressLine2Changed(val value: String) : EditBusinessAction
    data class CityChanged(val value: String) : EditBusinessAction
    data class StateChanged(val value: String) : EditBusinessAction
    data class PostalCodeChanged(val value: String) : EditBusinessAction
    data class CountryChanged(val value: String) : EditBusinessAction
    data class ToggleDayClosed(val day: String) : EditBusinessAction
    data class AddInterval(val day: String) : EditBusinessAction
    data class UpdateInterval(val day: String, val index: Int, val opensAt: String, val closesAt: String) : EditBusinessAction
    data class RemoveInterval(val day: String, val index: Int) : EditBusinessAction
    data class CopyToOtherDays(val sourceDay: String, val targetDays: List<String>) : EditBusinessAction
    data class LogoSelected(val localUri: String) : EditBusinessAction
    data object RemoveLogo : EditBusinessAction
    data class CoverSelected(val localUri: String) : EditBusinessAction
    data object RemoveCover : EditBusinessAction
    data object Save : EditBusinessAction
    data object TransientMessageShown : EditBusinessAction
}
