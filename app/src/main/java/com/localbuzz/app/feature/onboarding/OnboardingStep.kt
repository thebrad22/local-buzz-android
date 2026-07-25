package com.localbuzz.app.feature.onboarding

/** Name and Location are the two mandatory decision points (APP_SPEC.md):
 * Name because a display name is required, Location because the user must
 * either resolve a real location or explicitly choose "Set location
 * later" — both distinct from silently missing data. Every other step is
 * freely skippable. */
enum class OnboardingStep(val index: Int, val isSkippable: Boolean) {
    NAME_PHOTO(0, isSkippable = false),
    LOCATION(1, isSkippable = false),
    SEARCH_RADIUS(2, isSkippable = true),
    INTERESTS(3, isSkippable = true),
    OPTIONAL_DETAILS(4, isSkippable = true),
    NOTIFICATIONS(5, isSkippable = true),
    REVIEW(6, isSkippable = false),
    COMPLETION(7, isSkippable = false),
    ;

    companion object {
        const val TOTAL_STEPS = 8
    }
}
