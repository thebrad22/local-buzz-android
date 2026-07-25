package com.localbuzz.app.domain.usecase.business

import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business

/**
 * Pure field-level validators for the business registration/edit forms.
 * Every function returns `null` for "valid" and a short, already
 * user-appropriate message otherwise — mirroring this codebase's
 * `DomainError.Validation(message)` convention, but usable before any
 * network call (form-level validation, no Android/Firebase dependency).
 */
object BusinessProfileValidation {

    private val URL_SCHEME_REGEX = Regex("^https?://.+", RegexOption.IGNORE_CASE)

    // A deliberately permissive phone check (digits, spaces, +()-. only,
    // 7-20 characters after stripping formatting) — this app never dials
    // programmatically without user confirmation, so over-strict validation
    // would only frustrate real international numbers.
    private val PHONE_CHARS_REGEX = Regex("^[0-9+()\\-.\\s]{7,25}$")
    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun validateName(name: String): String? = when {
        name.isBlank() -> "Business name is required."
        name.length > Business.MAX_NAME_LENGTH -> "Business name must be ${Business.MAX_NAME_LENGTH} characters or fewer."
        else -> null
    }

    fun validateDescription(description: String?): String? {
        if (description == null) return null
        return if (description.length > Business.MAX_DESCRIPTION_LENGTH) {
            "Description must be ${Business.MAX_DESCRIPTION_LENGTH} characters or fewer."
        } else {
            null
        }
    }

    fun validateEmail(email: String?): String? {
        if (email.isNullOrBlank()) return null
        return if (!EMAIL_REGEX.matches(email.trim())) "Enter a valid email address." else null
    }

    fun validatePhone(phone: String?): String? {
        if (phone.isNullOrBlank()) return null
        return if (!PHONE_CHARS_REGEX.matches(phone.trim())) "Enter a valid phone number." else null
    }

    /** Shared by website + every social link field — all are plain URLs. */
    fun validateUrl(url: String?, fieldLabel: String = "URL"): String? {
        if (url.isNullOrBlank()) return null
        return if (!URL_SCHEME_REGEX.matches(url.trim())) "$fieldLabel must start with http:// or https://." else null
    }

    fun validateCategory(category: String?): String? =
        if (category.isNullOrBlank()) "Choose a category." else null

    /** Every field is required once a user reaches the location step —
     * unlike Event/Special, a business always has a physical or mailing
     * address (APP_SPEC.md §4.5). */
    fun validateAddress(address: Address): List<String> = buildList {
        if (address.line1.isBlank()) add("Street address is required.")
        if (address.city.isBlank()) add("City is required.")
        if (address.state.isBlank()) add("State or region is required.")
        if (address.postalCode.isBlank()) add("Postal code is required.")
        if (address.country.isBlank()) add("Country is required.")
    }
}
