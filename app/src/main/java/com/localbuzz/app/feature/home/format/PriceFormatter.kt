package com.localbuzz.app.feature.home.format

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.roundToInt

/** Currency-aware price text plus a strict, opt-in-only discount
 * calculation — every rule from `APP_SPEC.md`'s "Price display rules"
 * lives here so both the Special card and its tests share one
 * implementation. */
object PriceFormatter {
    private val fallbackCurrency: Currency = Currency.getInstance("USD")

    fun formatPrice(amount: Double, currencyCode: String?): String {
        val currency = currencyCode?.let { runCatching { Currency.getInstance(it) }.getOrNull() } ?: fallbackCurrency
        val format = NumberFormat.getCurrencyInstance(Locale.US).apply { this.currency = currency }
        return format.format(amount)
    }

    /**
     * A discount percentage only when both prices are present, non-negative,
     * and the offer is strictly cheaper than the original — never a
     * fabricated/misleading percentage (`APP_SPEC.md`: "do not calculate a
     * discount percentage unless both prices are valid").
     */
    fun discountPercent(originalPrice: Double?, offerPrice: Double?): Int? {
        if (originalPrice == null || offerPrice == null) return null
        if (originalPrice <= 0.0 || offerPrice < 0.0 || offerPrice >= originalPrice) return null
        return (((originalPrice - offerPrice) / originalPrice) * 100.0).roundToInt()
    }
}
