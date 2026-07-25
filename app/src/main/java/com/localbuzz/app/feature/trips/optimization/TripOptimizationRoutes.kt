package com.localbuzz.app.feature.trips.optimization

import kotlinx.serialization.Serializable

/**
 * The brief's own route list (`trips/{tripId}/optimize`,
 * `trips/{tripId}/optimize/preferences`, `trips/{tripId}/optimize/proposal`)
 * collapses to two actual screens here: [GeminiOptimizePreferencesRoute] is
 * both the flow's entry point and its preferences step (there's no
 * separate blank landing screen to show between them), and
 * [GeminiOptimizeProposalRoute] is the proposal preview/apply step. This
 * mirrors Trips Core's own "Find Events"/"Add LocalBuzz event" route
 * consolidation (`TRIPS.md` §3) — see `FEATURE_STATUS.md` for the full
 * rationale. Deliberately named `GeminiOptimize*`, not `TripOptimize*`
 * (Trips Core's `feature.trips.TripOptimizeRoute`/`OptimizeScreen`, the
 * separate deterministic Basic Optimization flow this package's "Use Basic
 * Optimization" action navigates to directly), so the two never collide.
 */
sealed interface TripOptimizationRoute

@Serializable
data class GeminiOptimizePreferencesRoute(val tripId: String) : TripOptimizationRoute

@Serializable
data class GeminiOptimizeProposalRoute(
    val tripId: String,
    val pace: String,
    val transportMode: String,
    val maximumActivitiesPerDay: Int? = null,
    val minimizeTravel: Boolean = true,
    val prioritizeInterests: List<String> = emptyList(),
    val budgetSensitivity: String? = null,
    val startDayPreference: String = "standard",
    val endDayPreference: String = "standard",
    val mealSpacingPreference: String = "standard",
    val additionalSafeConstraints: String? = null,
) : TripOptimizationRoute
