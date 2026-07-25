package com.localbuzz.app.feature.trips

import kotlinx.serialization.Serializable

/**
 * Trips' own typed sub-routes (Navigation Compose 2.8+ type-safe routes).
 * `trips` itself is [com.localbuzz.app.core.navigation.MainRoutes.Trips],
 * owned by `core/navigation` (out of this chunk's file-ownership) — every
 * route below it is defined here instead, inside `feature/trips/`, so this
 * package never needs to add anything to the shared route registry. See
 * `feature/trips/INTEGRATION_REQUIREMENTS.md` for how [tripsGraph] wires
 * into the root `NavHost`.
 */
sealed interface TripsRoute

@Serializable
data object TripsCreateRoute : TripsRoute

@Serializable
data class TripDetailRoute(val tripId: String) : TripsRoute

@Serializable
data class TripEditRoute(val tripId: String) : TripsRoute

@Serializable
data class TripItemCreateRoute(val tripId: String) : TripsRoute

@Serializable
data class TripItemEditRoute(val tripId: String, val itemId: String) : TripsRoute

@Serializable
data class TripMapRoute(val tripId: String) : TripsRoute

@Serializable
data class TripFindEventsRoute(val tripId: String) : TripsRoute

@Serializable
data class TripOptimizeRoute(val tripId: String) : TripsRoute
