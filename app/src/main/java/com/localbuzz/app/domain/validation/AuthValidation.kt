package com.localbuzz.app.domain.validation

import com.localbuzz.app.domain.model.PublicProfile

/**
 * Pure, dependency-free validation rules shared by Create Account/Sign In —
 * kept out of any ViewModel so they're trivially unit-testable and so the
 * exact same rule is never re-implemented slightly differently in two places.
 */
object AuthValidation {
    /** Firebase Auth itself enforces a 6-character minimum; this app asks for
     * a little more without being "excessively restrictive" (APP_SPEC.md). */
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_DISPLAY_NAME_LENGTH = PublicProfile.MAX_DISPLAY_NAME_LENGTH

    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    fun isValidPassword(password: String): Boolean = password.length >= MIN_PASSWORD_LENGTH

    fun passwordsMatch(password: String, confirmPassword: String): Boolean = password == confirmPassword

    fun isValidDisplayName(displayName: String): Boolean {
        val trimmed = displayName.trim()
        return trimmed.isNotEmpty() && trimmed.length <= MAX_DISPLAY_NAME_LENGTH
    }
}
