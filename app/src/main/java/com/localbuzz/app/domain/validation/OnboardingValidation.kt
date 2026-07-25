package com.localbuzz.app.domain.validation

import com.localbuzz.app.domain.model.OnboardingProgress
import com.localbuzz.app.domain.model.PrivateProfile
import java.time.LocalDate
import java.time.Period

/** Pure onboarding-field validation, kept out of any ViewModel for the same
 * reason as [AuthValidation]. */
object OnboardingValidation {
    const val MAX_AGE_YEARS = 120

    fun isValidSearchRadius(miles: Int): Boolean =
        miles in PrivateProfile.MIN_SEARCH_RADIUS_MILES..PrivateProfile.MAX_SEARCH_RADIUS_MILES

    fun isValidInterestCount(interestIds: Collection<String>): Boolean = interestIds.size <= PrivateProfile.MAX_INTERESTS

    /** [iso] is a `yyyy-MM-dd` local date string. Rejects malformed input,
     * future dates, and unrealistic ages — never validated against a
     * minimum age requirement beyond a sanity floor (no age-gated feature
     * exists yet — see APP_SPEC.md's "do not infer age-sensitive
     * permissions without clear requirements"). */
    fun isValidDateOfBirth(iso: String, today: LocalDate = LocalDate.now()): Boolean {
        val dateOfBirth = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return false
        if (dateOfBirth.isAfter(today)) return false
        val age = Period.between(dateOfBirth, today).years
        return age in 0..MAX_AGE_YEARS
    }

    fun isValidCustomGenderText(text: String): Boolean =
        text.trim().length <= OnboardingProgress.MAX_CUSTOM_GENDER_LENGTH
}
