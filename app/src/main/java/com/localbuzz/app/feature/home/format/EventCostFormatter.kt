package com.localbuzz.app.feature.home.format

import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType

/** Event card cost-label text. Never fabricates a price — an event with no
 * [Cost] at all (or an incomplete range) shows "Cost unknown" rather than
 * assuming free or guessing a number. */
object EventCostFormatter {
    fun format(cost: Cost?): String {
        if (cost == null) return "Cost unknown"
        if (!cost.displayLabel.isNullOrBlank()) return cost.displayLabel
        return when (cost.type) {
            CostType.FREE -> "Free"
            CostType.FIXED -> cost.minAmount?.let { PriceFormatter.formatPrice(it, cost.currency) } ?: "Cost unknown"
            CostType.RANGE -> {
                val min = cost.minAmount
                val max = cost.maxAmount
                if (min != null && max != null) {
                    "${PriceFormatter.formatPrice(min, cost.currency)}–${PriceFormatter.formatPrice(max, cost.currency)}"
                } else {
                    "Cost unknown"
                }
            }
            CostType.UNKNOWN -> "Cost unknown"
        }
    }
}
