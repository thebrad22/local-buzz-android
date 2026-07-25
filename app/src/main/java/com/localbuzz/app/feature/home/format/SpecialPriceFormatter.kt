package com.localbuzz.app.feature.home.format

/** Everything the Special card needs to render its price row — computed
 * once, outside Compose, so it's directly unit-testable. */
data class SpecialPriceDisplay(
    /** Shown struck-through; null when [originalPrice] is missing or zero
     * (`APP_SPEC.md`: "do not show crossed-out original price when
     * missing"). */
    val originalPriceText: String?,
    /** The primary price shown; "Free" for a zero offer price, null when no
     * offer price exists at all (a non-price promotion). */
    val offerPriceText: String?,
    /** Only present when [PriceFormatter.discountPercent] can compute one. */
    val discountLabel: String?,
) {
    val hasPriceInfo: Boolean get() = offerPriceText != null || originalPriceText != null
}

object SpecialPriceFormatter {
    fun format(originalPrice: Double?, offerPrice: Double?, currencyCode: String?): SpecialPriceDisplay {
        val offerText = when {
            offerPrice == null -> null
            offerPrice <= 0.0 -> "Free"
            else -> PriceFormatter.formatPrice(offerPrice, currencyCode)
        }
        val originalText = if (originalPrice != null && originalPrice > 0.0) {
            PriceFormatter.formatPrice(originalPrice, currencyCode)
        } else {
            null
        }
        val discountPercent = PriceFormatter.discountPercent(originalPrice, offerPrice)
        return SpecialPriceDisplay(
            originalPriceText = originalText,
            offerPriceText = offerText,
            discountLabel = discountPercent?.let { "$it% off" },
        )
    }
}
