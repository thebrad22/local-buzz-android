package com.localbuzz.app.feature.business.register

import androidx.lifecycle.SavedStateHandle
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.business.BusinessCategory

/**
 * Fields carried by `BusinessManagementRoutes.RegisterBusiness`'s optional
 * navigation args when a user "claims" a
 * [com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate]
 * from `feature/business/discovery/BusinessDiscoveryDetailScreen.kt` — never
 * present for a normal, un-prefilled registration. [addressLine1] carries the
 * candidate's single free-text address line unsplit (city/state/postal code
 * are left blank for the user to fill in), the same lossy-address tradeoff
 * `GeminiExternalEventDiscoveryService.kt` already documents for event
 * discovery: Gemini extraction doesn't reliably split an address into
 * structured components, and guessing a split point would mean inventing
 * data.
 */
data class RegisterBusinessPrefill(
    val name: String,
    val category: BusinessCategory?,
    val description: String?,
    val email: String?,
    val phone: String?,
    val websiteUrl: String?,
    val addressLine1: String?,
    val geo: GeoLocation?,
) {
    companion object {
        fun fromSavedStateHandle(savedStateHandle: SavedStateHandle): RegisterBusinessPrefill? {
            val name = savedStateHandle.get<String>("prefillName")?.takeIf { it.isNotBlank() } ?: return null
            val latitude = savedStateHandle.get<Double>("prefillLatitude")
            val longitude = savedStateHandle.get<Double>("prefillLongitude")
            return RegisterBusinessPrefill(
                name = name,
                category = savedStateHandle.get<String>("prefillCategory")?.let(BusinessCategory::fromValue),
                description = savedStateHandle.get<String>("prefillDescription"),
                email = savedStateHandle.get<String>("prefillEmail"),
                phone = savedStateHandle.get<String>("prefillPhone"),
                websiteUrl = savedStateHandle.get<String>("prefillWebsiteUrl"),
                addressLine1 = savedStateHandle.get<String>("prefillAddressLine1"),
                geo = if (latitude != null && longitude != null) GeoLocation(latitude, longitude) else null,
            )
        }
    }
}
