package com.localbuzz.app.feature.business.discovery

import kotlinx.serialization.Serializable

/**
 * Self-contained typed sub-routes for the business-discovery flow, mirroring
 * `feature/trips/discovery/TripEventDiscoveryRoutes.kt`'s layering. Unlike
 * that flow, there's no `tripId` — a discovered business isn't scoped to a
 * trip, so [BusinessDiscoverySetupRoute]'s own destination/radius fields are
 * what every other route in the flow reconstructs to find the shared
 * [BusinessDiscoveryViewModel] instance's back-stack entry.
 */
sealed interface BusinessDiscoveryRoute

@Serializable
data class BusinessDiscoverySetupRoute(
    val destinationLabel: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMiles: Double = 25.0,
) : BusinessDiscoveryRoute

@Serializable
data class BusinessDiscoveryResultsRoute(
    val destinationLabel: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMiles: Double,
) : BusinessDiscoveryRoute

@Serializable
data class BusinessDiscoveryDetailRoute(
    val destinationLabel: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMiles: Double,
    val candidateId: String,
) : BusinessDiscoveryRoute
