package com.localbuzz.app.domain.model

/** Optional-details gender selection (APP_SPEC.md) — [CUSTOM] pairs with a
 * free-text value stored separately ([OnboardingProgress.customGenderText]),
 * length-capped at [OnboardingProgress.MAX_CUSTOM_GENDER_LENGTH]. */
enum class GenderOption(val id: String, val displayName: String) {
    WOMAN("woman", "Woman"),
    MAN("man", "Man"),
    NON_BINARY("non_binary", "Non-binary"),
    PREFER_NOT_TO_SAY("prefer_not_to_say", "Prefer not to say"),
    CUSTOM("custom", "Custom"),
    ;

    companion object {
        fun fromId(id: String?): GenderOption? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The persisted shape of an in-progress onboarding draft — survives process
 * death/app-restart via `OnboardingDraftStore` (DataStore) and
 * `SavedStateHandle`, and is exactly what the completion step writes to
 * Firestore. Deliberately separate from the feature layer's
 * `OnboardingUiState` (which additionally carries Android-only fields like an
 * in-flight `Uri` and transient `isSaving`/`error` UI flags) so this type
 * stays plain-Kotlin and easy to serialize/test.
 */
data class OnboardingProgress(
    val currentStepIndex: Int = 0,
    val displayName: String = "",
    val photoLocalPath: String? = null,
    val photoRemoteUrl: String? = null,
    val locationSelection: LocationSelection? = null,
    val searchRadiusMiles: Int = DEFAULT_SEARCH_RADIUS_MILES,
    val interestIds: Set<String> = emptySet(),
    val dateOfBirth: String? = null,
    val gender: GenderOption? = null,
    val customGenderText: String? = null,
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val notificationPermissionRequested: Boolean = false,
) {
    companion object {
        const val DEFAULT_SEARCH_RADIUS_MILES = 25
        const val MAX_CUSTOM_GENDER_LENGTH = 40
    }
}
