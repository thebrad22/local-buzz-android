package com.localbuzz.app.feature.business

import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation Compose routes (kotlinx.serialization, matching this
 * codebase's `core/navigation/AppRoutes.kt` convention — see
 * `DETAIL_SCREENS.md`'s recommendation to use `SavedStateHandle.toRoute<>()`
 * rather than plain Composable parameters) for the business-management
 * feature. Conceptually these are the routes named in this chunk's spec:
 * ```
 * business/list
 * business/register
 * business/{businessId}/dashboard
 * business/{businessId}/edit
 * business/{businessId}/verification
 * business/{businessId}/events/create
 * business/{businessId}/events/{eventId}/edit
 * business/{businessId}/specials/create
 * business/{businessId}/specials/{specialId}/edit
 * business/{businessId}/analytics
 * ```
 * Deliberately a **separate object from `core.navigation.AppRoutes.BusinessRoutes`**
 * (not owned by this chunk) rather than replacing it in place — see
 * `feature/business/INTEGRATION_REQUIREMENTS.md`'s "Resource conflicts" for
 * how the two reconcile post-merge.
 */
object BusinessManagementRoutes {
    @Serializable
    data object BusinessList

    /**
     * The `prefill*` fields are set only when reached via "Claim this
     * business" from `feature/business/discovery/BusinessDiscoveryDetailScreen.kt`
     * -- see `RegisterBusinessPrefill.fromSavedStateHandle`. All default to
     * `null` so every existing `navigate(RegisterBusiness())` call site (a
     * normal, un-prefilled registration) is unaffected.
     */
    @Serializable
    data class RegisterBusiness(
        val prefillName: String? = null,
        val prefillCategory: String? = null,
        val prefillDescription: String? = null,
        val prefillEmail: String? = null,
        val prefillPhone: String? = null,
        val prefillWebsiteUrl: String? = null,
        val prefillAddressLine1: String? = null,
        val prefillLatitude: Double? = null,
        val prefillLongitude: Double? = null,
    )

    @Serializable
    data class BusinessDashboard(val businessId: String)

    @Serializable
    data class EditBusiness(val businessId: String)

    @Serializable
    data class BusinessVerification(val businessId: String)

    @Serializable
    data class CreateEvent(val businessId: String)

    @Serializable
    data class EditEvent(val businessId: String, val eventId: String)

    @Serializable
    data class CreateSpecial(val businessId: String)

    @Serializable
    data class EditSpecial(val businessId: String, val specialId: String)

    @Serializable
    data class BusinessAnalytics(val businessId: String)
}
