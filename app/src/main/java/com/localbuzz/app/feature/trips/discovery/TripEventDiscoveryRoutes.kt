package com.localbuzz.app.feature.trips.discovery

import kotlinx.serialization.Serializable

/**
 * This chunk's own typed sub-routes, entirely inside
 * `feature/trips/discovery/` — deliberately separate Kotlin route types
 * from Trips Core's existing `feature/trips/TripsRoutes.kt` (a file outside
 * this chunk's file ownership), even though both describe a conceptual
 * `trips/{tripId}/find-events` path. See
 * `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` for the merge
 * decision this overlap needs from whoever integrates both chunks.
 */
sealed interface TripEventDiscoveryRoute

@Serializable
data class TripEventDiscoverySetupRoute(val tripId: String) : TripEventDiscoveryRoute

@Serializable
data class TripEventDiscoveryResultsRoute(val tripId: String) : TripEventDiscoveryRoute

@Serializable
data class TripEventDiscoveryFiltersRoute(val tripId: String) : TripEventDiscoveryRoute

@Serializable
data class TripEventDiscoveryDetailRoute(val tripId: String, val candidateId: String) : TripEventDiscoveryRoute
