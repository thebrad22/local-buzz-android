package com.localbuzz.app.feature.business.register

import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.usecase.business.BusinessCategory
import com.localbuzz.app.domain.usecase.business.BusinessHoursValidation

enum class SocialPlatform { FACEBOOK, INSTAGRAM, X, TIKTOK, YOUTUBE, LINKEDIN }

data class RegisterBusinessUiState(
    val isLoadingDraft: Boolean = true,
    val step: Int = 0,
    val businessId: String? = null,

    /** Non-null while pre-filled from an unclaimed business
     * (`RegisterBusinessViewModel.prefillBusinessId`) and not yet claimed —
     * [businessId] stays `null` until the first successful save actually
     * claims it (`BusinessRepository.claimBusiness`), so `saveIdentity`
     * knows to claim rather than create. */
    val pendingClaimBusinessId: String? = null,

    // Step 1 — identity
    val name: String = "",
    val category: BusinessCategory? = null,
    val description: String = "",

    // Step 2 — contact
    val email: String = "",
    val phone: String = "",
    val websiteUrl: String = "",
    val socialLinks: SocialLinks = SocialLinks(),

    // Step 3 — location
    val addressLine1: String = "",
    val addressLine2: String = "",
    val city: String = "",
    val state: String = "",
    val postalCode: String = "",
    val country: String = "",
    val geo: GeoLocation? = null,
    val geohash: String? = null,
    val timezone: String? = null,

    // Step 4 — hours
    val weeklyHours: Map<String, DayHours> = BusinessHoursValidation.emptyWeek(),

    // Step 5 — images
    val logoLocalUri: String? = null,
    val logoRemoteUrl: String? = null,
    val logoUploadProgress: Float? = null,
    val logoUploadError: Boolean = false,
    val coverLocalUri: String? = null,
    val coverRemoteUrl: String? = null,
    val coverUploadProgress: Float? = null,
    val coverUploadError: Boolean = false,

    // shared
    val isSavingStep: Boolean = false,
    val stepErrors: List<String> = emptyList(),
    val transientMessage: String? = null,
    val didSubmit: Boolean = false,
) {
    val stepCount: Int = STEP_COUNT

    companion object {
        const val STEP_IDENTITY = 0
        const val STEP_CONTACT = 1
        const val STEP_LOCATION = 2
        const val STEP_HOURS = 3
        const val STEP_IMAGES = 4
        const val STEP_REVIEW = 5
        const val STEP_COUNT = 6
    }
}

sealed interface RegisterBusinessAction {
    data class NameChanged(val value: String) : RegisterBusinessAction
    data class CategorySelected(val value: BusinessCategory) : RegisterBusinessAction
    data class DescriptionChanged(val value: String) : RegisterBusinessAction

    data class EmailChanged(val value: String) : RegisterBusinessAction
    data class PhoneChanged(val value: String) : RegisterBusinessAction
    data class WebsiteChanged(val value: String) : RegisterBusinessAction
    data class SocialLinkChanged(val platform: SocialPlatform, val value: String) : RegisterBusinessAction

    data class AddressLine1Changed(val value: String) : RegisterBusinessAction
    data class AddressLine2Changed(val value: String) : RegisterBusinessAction
    data class CityChanged(val value: String) : RegisterBusinessAction
    data class StateChanged(val value: String) : RegisterBusinessAction
    data class PostalCodeChanged(val value: String) : RegisterBusinessAction
    data class CountryChanged(val value: String) : RegisterBusinessAction

    data class ToggleDayClosed(val day: String) : RegisterBusinessAction
    data class AddInterval(val day: String) : RegisterBusinessAction
    data class UpdateInterval(val day: String, val index: Int, val opensAt: String, val closesAt: String) : RegisterBusinessAction
    data class RemoveInterval(val day: String, val index: Int) : RegisterBusinessAction
    data class CopyToOtherDays(val sourceDay: String, val targetDays: List<String>) : RegisterBusinessAction

    data class LogoSelected(val localUri: String) : RegisterBusinessAction
    data object RemoveLogo : RegisterBusinessAction
    data object RetryLogoUpload : RegisterBusinessAction
    data class CoverSelected(val localUri: String) : RegisterBusinessAction
    data object RemoveCover : RegisterBusinessAction
    data object RetryCoverUpload : RegisterBusinessAction

    data object NextStep : RegisterBusinessAction
    data object PreviousStep : RegisterBusinessAction
    data class EditStep(val step: Int) : RegisterBusinessAction
    data object SaveDraftAndExit : RegisterBusinessAction
    data object Submit : RegisterBusinessAction
    data object TransientMessageShown : RegisterBusinessAction
}
