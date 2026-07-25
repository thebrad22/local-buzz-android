package com.localbuzz.app.domain.usecase.business

import com.localbuzz.app.domain.model.Special
import java.time.Instant

/**
 * Pure field validators for the business-owner Special editor. Mirrors the
 * server-enforced checks in `data/mapper/SpecialMapper.kt`'s
 * `specialCreateMap` (title length, `expiresAt > startsAt`, non-negative
 * prices, coupon length, redemption URL scheme) plus the offer-price logic
 * and quantity-cap check the create-map doesn't cover.
 */
object SpecialFormValidation {

    private val URL_SCHEME_REGEX = Regex("^https?://.+", RegexOption.IGNORE_CASE)

    fun validateTitle(title: String): String? = when {
        title.isBlank() -> "Special title is required."
        title.length > Special.MAX_TITLE_LENGTH -> "Title must be ${Special.MAX_TITLE_LENGTH} characters or fewer."
        else -> null
    }

    fun validateDescription(description: String?): String? {
        if (description == null) return null
        return if (description.length > Special.MAX_DESCRIPTION_LENGTH) {
            "Description must be ${Special.MAX_DESCRIPTION_LENGTH} characters or fewer."
        } else {
            null
        }
    }

    fun validateDates(startsAt: Instant, expiresAt: Instant): String? =
        if (!expiresAt.isAfter(startsAt)) "Expiration must be after the start time." else null

    /** Non-negativity plus "offer price should represent a real discount" —
     * the latter isn't enforced by `firestore.rules` (APP_SPEC.md only asks
     * for "offer-price logic"), so it's surfaced as a warning-style message
     * the caller may choose to block on or just display. */
    fun validatePrices(originalPrice: Double?, offerPrice: Double?): List<String> = buildList {
        if (originalPrice != null && originalPrice < 0) add("Original price must not be negative.")
        if (offerPrice != null && offerPrice < 0) add("Offer price must not be negative.")
        if (originalPrice != null && offerPrice != null && offerPrice >= originalPrice) {
            add("Offer price should be lower than the original price.")
        }
    }

    fun validateCouponCode(code: String?): String? {
        if (code.isNullOrBlank()) return null
        return if (code.length > Special.MAX_COUPON_CODE_LENGTH) {
            "Coupon code must be ${Special.MAX_COUPON_CODE_LENGTH} characters or fewer."
        } else {
            null
        }
    }

    fun validateRedemptionUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return if (!URL_SCHEME_REGEX.matches(url.trim())) "Redemption link must start with http:// or https://." else null
    }

    fun validateQuantityCap(quantityCap: Int?): String? =
        if (quantityCap != null && quantityCap <= 0) "Quantity cap must be a positive number." else null

    fun validateRedemptionChannel(inStore: Boolean, online: Boolean): String? =
        if (!inStore && !online) "Choose at least one redemption channel (in-store or online)." else null

    /** All errors for the full form, in field order; empty when the form can be submitted. */
    fun validate(
        title: String,
        description: String?,
        startsAt: Instant,
        expiresAt: Instant,
        originalPrice: Double?,
        offerPrice: Double?,
        couponCode: String?,
        redemptionUrl: String?,
        quantityCap: Int?,
        inStore: Boolean,
        online: Boolean,
    ): List<String> = listOfNotNull(
        validateTitle(title),
        validateDescription(description),
        validateDates(startsAt, expiresAt),
        validateCouponCode(couponCode),
        validateRedemptionUrl(redemptionUrl),
        validateQuantityCap(quantityCap),
        validateRedemptionChannel(inStore, online),
    ) + validatePrices(originalPrice, offerPrice)
}
