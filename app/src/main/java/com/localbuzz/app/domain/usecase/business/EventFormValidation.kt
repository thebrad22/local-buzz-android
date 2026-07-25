package com.localbuzz.app.domain.usecase.business

import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.Event
import java.time.Instant

/**
 * Pure field validators for the business-owner Event editor. Mirrors the
 * server-enforced checks in `data/mapper/EventMapper.kt`'s `eventCreateMap`
 * (title length, `endAt > startAt`, ticket URL scheme) so the UI can reject
 * bad input before a network round-trip, plus checks the create-map doesn't
 * cover (cost range, capacity, timezone).
 */
object EventFormValidation {

    private val URL_SCHEME_REGEX = Regex("^https?://.+", RegexOption.IGNORE_CASE)

    fun validateTitle(title: String): String? = when {
        title.isBlank() -> "Event title is required."
        title.length > Event.MAX_TITLE_LENGTH -> "Title must be ${Event.MAX_TITLE_LENGTH} characters or fewer."
        else -> null
    }

    fun validateDescription(description: String?): String? {
        if (description == null) return null
        return if (description.length > Event.MAX_DESCRIPTION_LENGTH) {
            "Description must be ${Event.MAX_DESCRIPTION_LENGTH} characters or fewer."
        } else {
            null
        }
    }

    fun validateDates(startAt: Instant, endAt: Instant?): String? =
        if (endAt != null && !endAt.isAfter(startAt)) "End time must be after the start time." else null

    fun validateTicketUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return if (!URL_SCHEME_REGEX.matches(url.trim())) "Ticket link must start with http:// or https://." else null
    }

    fun validateCapacity(capacity: Int?): String? =
        if (capacity != null && capacity <= 0) "Capacity must be a positive number." else null

    fun validateCost(cost: Cost?): String? {
        if (cost == null) return null
        return when (cost.type) {
            CostType.FREE, CostType.UNKNOWN -> null
            CostType.FIXED -> when {
                cost.minAmount == null -> "Enter a price."
                cost.minAmount < 0 -> "Price must not be negative."
                else -> null
            }
            CostType.RANGE -> when {
                cost.minAmount == null || cost.maxAmount == null -> "Enter both a minimum and maximum price."
                cost.minAmount < 0 || cost.maxAmount < 0 -> "Prices must not be negative."
                cost.minAmount > cost.maxAmount -> "Minimum price must not exceed the maximum price."
                else -> null
            }
        }
    }

    /** All errors for the full form, in field order; empty when the form can be submitted. */
    fun validate(
        title: String,
        description: String?,
        startAt: Instant,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        capacity: Int?,
    ): List<String> = listOfNotNull(
        validateTitle(title),
        validateDescription(description),
        validateDates(startAt, endAt),
        validateCost(cost),
        validateTicketUrl(ticketUrl),
        validateCapacity(capacity),
    )
}
