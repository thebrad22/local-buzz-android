package com.localbuzz.app.feature.onboarding

import com.localbuzz.app.domain.model.GenderOption
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.OnboardingProgress
import com.localbuzz.app.domain.validation.AuthValidation
import com.localbuzz.app.domain.validation.OnboardingValidation

/** Whether the OS has ever been asked for [android.Manifest.permission.POST_NOTIFICATIONS]
 * and what it said — distinct from [LocationPermissionState] since it's a
 * different Android permission with its own runtime-request rules
 * (API 33+ only). */
enum class NotificationPermissionState {
    NOT_APPLICABLE, // API < 33 — no runtime prompt exists, preferences save directly
    NOT_REQUESTED,
    GRANTED,
    DENIED,
}

data class OnboardingUiState(
    val currentStep: OnboardingStep = OnboardingStep.NAME_PHOTO,

    // Step 1 — Name and Photo
    val displayName: String = "",
    val photoLocalUri: String? = null,
    val photoRemoteUrl: String? = null,

    // Step 2 — Location
    val locationSelection: LocationSelection? = null,
    val locationQuery: String = "",
    val locationSearchResults: List<LocationSelection> = emptyList(),
    val isSearchingLocation: Boolean = false,
    val isFetchingDeviceLocation: Boolean = false,
    val locationPermissionState: LocationPermissionState = LocationPermissionState.NOT_REQUESTED,
    val locationErrorMessage: String? = null,
    val manualCity: String = "",
    val manualState: String = "",
    val manualCountry: String = "",
    val manualPostalCode: String = "",
    val showManualLocationEntry: Boolean = false,

    // Step 3 — Search Radius
    val searchRadiusMiles: Int = OnboardingProgress.DEFAULT_SEARCH_RADIUS_MILES,

    // Step 4 — Interests
    val selectedInterestIds: Set<String> = emptySet(),

    // Step 5 — Optional Details
    val dateOfBirth: String = "",
    val gender: GenderOption? = null,
    val customGenderText: String = "",

    // Step 6 — Notifications
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val notificationPermissionState: NotificationPermissionState = NotificationPermissionState.NOT_REQUESTED,

    // Step 8 — Completion
    val isSaving: Boolean = false,
    val completionError: String? = null,
    val didComplete: Boolean = false,

    val errorMessage: String? = null,
) {
    val isLocationDeferred: Boolean get() = locationSelection?.source == LocationSource.DEFERRED

    val canContinue: Boolean
        get() = when (currentStep) {
            OnboardingStep.NAME_PHOTO -> AuthValidation.isValidDisplayName(displayName)
            OnboardingStep.LOCATION -> locationSelection != null
            OnboardingStep.SEARCH_RADIUS -> OnboardingValidation.isValidSearchRadius(searchRadiusMiles)
            OnboardingStep.INTERESTS -> OnboardingValidation.isValidInterestCount(selectedInterestIds)
            OnboardingStep.OPTIONAL_DETAILS ->
                (dateOfBirth.isBlank() || OnboardingValidation.isValidDateOfBirth(dateOfBirth)) &&
                    (gender != GenderOption.CUSTOM || OnboardingValidation.isValidCustomGenderText(customGenderText))
            OnboardingStep.NOTIFICATIONS -> true
            OnboardingStep.REVIEW -> true
            OnboardingStep.COMPLETION -> true
        }

    /** The domain-level shape persisted to `OnboardingDraftStore` and used
     * to build the final completion write. */
    fun toProgress(): OnboardingProgress = OnboardingProgress(
        currentStepIndex = currentStep.index,
        displayName = displayName,
        photoLocalPath = photoLocalUri,
        photoRemoteUrl = photoRemoteUrl,
        locationSelection = locationSelection,
        searchRadiusMiles = searchRadiusMiles,
        interestIds = selectedInterestIds,
        dateOfBirth = dateOfBirth.ifBlank { null },
        gender = gender,
        customGenderText = customGenderText.ifBlank { null },
        notificationPreferences = notificationPreferences,
        notificationPermissionRequested = notificationPermissionState != NotificationPermissionState.NOT_REQUESTED,
    )

    companion object {
        fun fromProgress(progress: OnboardingProgress): OnboardingUiState = OnboardingUiState(
            currentStep = OnboardingStep.entries.firstOrNull { it.index == progress.currentStepIndex }
                ?: OnboardingStep.NAME_PHOTO,
            displayName = progress.displayName,
            photoLocalUri = progress.photoLocalPath,
            photoRemoteUrl = progress.photoRemoteUrl,
            locationSelection = progress.locationSelection,
            searchRadiusMiles = progress.searchRadiusMiles,
            selectedInterestIds = progress.interestIds,
            dateOfBirth = progress.dateOfBirth ?: "",
            gender = progress.gender,
            customGenderText = progress.customGenderText ?: "",
            notificationPreferences = progress.notificationPreferences,
        )
    }
}

sealed interface OnboardingUiAction {
    // Step 1
    data class DisplayNameChanged(val value: String) : OnboardingUiAction
    data class PhotoSelected(val localUri: String?) : OnboardingUiAction
    data object PhotoRemoved : OnboardingUiAction

    // Step 2
    data class LocationQueryChanged(val value: String) : OnboardingUiAction
    data object UseCurrentLocationTapped : OnboardingUiAction
    data class LocationPermissionResult(val state: LocationPermissionState) : OnboardingUiAction
    data class LocationSearchResultSelected(val selection: LocationSelection) : OnboardingUiAction
    data object ShowManualLocationEntry : OnboardingUiAction
    data class ManualCityChanged(val value: String) : OnboardingUiAction
    data class ManualStateChanged(val value: String) : OnboardingUiAction
    data class ManualCountryChanged(val value: String) : OnboardingUiAction
    data class ManualPostalCodeChanged(val value: String) : OnboardingUiAction
    data object SubmitManualLocation : OnboardingUiAction
    data object SetLocationLater : OnboardingUiAction

    // Step 3
    data class SearchRadiusChanged(val miles: Int) : OnboardingUiAction

    // Step 4
    data class InterestToggled(val interestId: String) : OnboardingUiAction
    data object SelectAllInterests : OnboardingUiAction
    data object ClearInterests : OnboardingUiAction

    // Step 5
    data class DateOfBirthChanged(val iso: String) : OnboardingUiAction
    data class GenderSelected(val gender: GenderOption?) : OnboardingUiAction
    data class CustomGenderTextChanged(val value: String) : OnboardingUiAction

    // Step 6
    data class NotificationPreferenceToggled(val preferences: NotificationPreferences) : OnboardingUiAction
    data class NotificationPermissionResult(val granted: Boolean) : OnboardingUiAction
    data object NotificationPermissionSkipped : OnboardingUiAction

    // Step 7/8
    data object CompleteOnboarding : OnboardingUiAction
    data object RetryCompleteOnboarding : OnboardingUiAction

    // Shared
    data object Continue : OnboardingUiAction
    data object Back : OnboardingUiAction
    data class EditStep(val step: OnboardingStep) : OnboardingUiAction
    data object ErrorMessageShown : OnboardingUiAction
}
