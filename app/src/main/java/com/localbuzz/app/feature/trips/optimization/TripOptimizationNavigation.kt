package com.localbuzz.app.feature.trips.optimization

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.feature.trips.TripOptimizeRoute
import com.localbuzz.app.feature.trips.optimization.preferences.GeminiOptimizePreferencesScreenRoute
import com.localbuzz.app.feature.trips.optimization.proposal.GeminiOptimizeProposalScreenRoute

/**
 * Registered on the same flat `NavHost` [navController] already hosts
 * (`MainScreen`'s single `NavHost` — `PROJECT_STATE.md` decisions #39/#41),
 * exactly like `feature.trips.tripsGraph`. [onReturnToTrip] is how this
 * self-contained graph reaches back to `feature.trips.TripDetailRoute`
 * without importing it for every exit path — used once a proposal is
 * actually applied (or the flow is cancelled from the very first screen),
 * so the user lands back on Trip Detail rather than retracing every step of
 * this flow's own back stack.
 *
 * This graph *does* directly import and navigate to Trips Core's
 * `feature.trips.TripOptimizeRoute` (Basic Optimization's own screen) for
 * the "Use Basic Optimization" action — a deliberate, narrow exception:
 * "reuse deterministic Basic Optimization" only means something if this
 * package actually navigates to the real screen instead of reimplementing
 * it. No file under Trips Core's ownership is modified by this reference.
 */
fun NavGraphBuilder.tripOptimizationGraph(navController: NavHostController, onReturnToTrip: (String) -> Unit) {
    composable<GeminiOptimizePreferencesRoute> {
        GeminiOptimizePreferencesScreenRoute(
            onNavigateBack = navController::popBackStack,
            onGenerate = { generatedRoute -> navController.navigate(generatedRoute) },
            onUseBasicOptimization = { tripId -> navController.navigate(TripOptimizeRoute(tripId)) },
        )
    }
    composable<GeminiOptimizeProposalRoute> {
        GeminiOptimizeProposalScreenRoute(
            onNavigateBack = navController::popBackStack,
            onDone = onReturnToTrip,
            onUseBasicOptimization = { tripId -> navController.navigate(TripOptimizeRoute(tripId)) },
        )
    }
}
