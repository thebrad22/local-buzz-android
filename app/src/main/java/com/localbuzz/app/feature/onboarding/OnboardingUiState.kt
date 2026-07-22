package com.localbuzz.app.feature.onboarding

import com.localbuzz.app.core.model.Category

/** Location is the only mandatory step (PROJECT_STATE.md decision #9); every
 * other step can be skipped without entering data. */
enum class OnboardingStep(val index: Int, val isSkippable: Boolean) {
    NAME_PHOTO(0, isSkippable = true),
    LOCATION(1, isSkippable = false),
    SEARCH_RADIUS(2, isSkippable = true),
    INTERESTS(3, isSkippable = true),
    OPTIONAL_DETAILS(4, isSkippable = true),
    NOTIFICATIONS(5, isSkippable = true),
    COMPLETION(6, isSkippable = false),
    ;

    companion object {
        const val TOTAL_STEPS = 7
    }
}

data class OnboardingUiState(
    val currentStep: OnboardingStep = OnboardingStep.NAME_PHOTO,
    val displayName: String = "",
    val hasSelectedPhoto: Boolean = false,
    val locationQuery: String = "",
    val searchRadiusMiles: Float = 10f,
    val selectedInterests: Set<Category> = emptySet(),
    val bio: String = "",
    val notificationsEnabled: Boolean = true,
) {
    val canContinue: Boolean
        get() = when (currentStep) {
            OnboardingStep.LOCATION -> locationQuery.isNotBlank()
            else -> true
        }
}

sealed interface OnboardingUiAction {
    data class DisplayNameChanged(val value: String) : OnboardingUiAction
    data object PhotoPlaceholderSelected : OnboardingUiAction
    data class LocationQueryChanged(val value: String) : OnboardingUiAction
    data class SearchRadiusChanged(val miles: Float) : OnboardingUiAction
    data class InterestToggled(val category: Category) : OnboardingUiAction
    data class BioChanged(val value: String) : OnboardingUiAction
    data class NotificationsToggled(val enabled: Boolean) : OnboardingUiAction
    data object Continue : OnboardingUiAction
    data object Back : OnboardingUiAction
}
