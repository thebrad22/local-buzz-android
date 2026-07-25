package com.localbuzz.app.domain.usecase.business

import com.localbuzz.app.domain.model.Business

/**
 * Weighted 0-100 completeness score shown on the Business dashboard's
 * profile-completeness card (APP_SPEC.md §4.5). Weights sum to 100; each
 * factor is binary (present/absent), not partial credit — simpler to reason
 * about and to unit test than a continuous scale, and this is a UI nudge,
 * not a stored/enforced business rule.
 */
object ProfileCompleteness {

    private const val WEIGHT_NAME = 10
    private const val WEIGHT_CATEGORY = 10
    private const val WEIGHT_DESCRIPTION = 15
    private const val WEIGHT_CONTACT = 15
    private const val WEIGHT_ADDRESS = 15
    private const val WEIGHT_HOURS = 15
    private const val WEIGHT_LOGO = 10
    private const val WEIGHT_COVER = 10

    fun calculate(business: Business): Int {
        var score = 0
        if (business.name.isNotBlank()) score += WEIGHT_NAME
        if (business.category.isNotBlank()) score += WEIGHT_CATEGORY
        if (!business.description.isNullOrBlank()) score += WEIGHT_DESCRIPTION
        if (!business.email.isNullOrBlank() || !business.phone.isNullOrBlank() || !business.websiteUrl.isNullOrBlank()) {
            score += WEIGHT_CONTACT
        }
        if (business.address != null) score += WEIGHT_ADDRESS
        if (business.hours != null && business.hours.weekly.values.any { !it.closed && it.intervals.isNotEmpty() }) {
            score += WEIGHT_HOURS
        }
        if (!business.logoUrl.isNullOrBlank()) score += WEIGHT_LOGO
        if (!business.coverImageUrl.isNullOrBlank()) score += WEIGHT_COVER
        return score
    }
}
