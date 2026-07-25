package com.localbuzz.app.feature.trips

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.feature.trips.addevent.AddLocalBuzzEventRoute
import com.localbuzz.app.feature.trips.create.CreateTripRoute
import com.localbuzz.app.feature.trips.detail.TripDetailScreenRoute
import com.localbuzz.app.feature.trips.edit.EditTripRoute
import com.localbuzz.app.feature.trips.itemeditor.ItemEditorRoute
import com.localbuzz.app.feature.trips.map.TripMapScreenRoute
import com.localbuzz.app.feature.trips.optimize.OptimizeRoute

/**
 * Every Trips screen registered on the *same* flat `NavHost` [navController]
 * already hosts (`MainScreen`'s single `NavHost`, matching this codebase's
 * established "no nested sub-graphs" convention — see `PROJECT_STATE.md`
 * decisions #39/#41). [onOpenEvent] is how this self-contained graph reaches
 * `core.navigation.EventDetailRoute` without `feature/trips` importing it
 * directly — see `feature/trips/INTEGRATION_REQUIREMENTS.md` for exactly
 * how [MainScreen] should wire this in place of [tripsScreens] below.
 */
fun NavGraphBuilder.tripsGraph(navController: NavHostController, onOpenEvent: (String) -> Unit) {
    composable<MainRoutes.Trips> {
        TripsRoute(
            onCreateTrip = { navController.navigate(TripsCreateRoute) },
            onOpenTrip = { tripId -> navController.navigate(TripDetailRoute(tripId)) },
        )
    }
    composable<TripsCreateRoute> {
        CreateTripRoute(
            onNavigateBack = navController::popBackStack,
            onTripCreated = { tripId ->
                navController.navigate(TripDetailRoute(tripId)) {
                    popUpTo(MainRoutes.Trips) { inclusive = false }
                }
            },
        )
    }
    composable<TripDetailRoute> {
        TripDetailScreenRoute(
            onNavigateBack = navController::popBackStack,
            onEditTrip = { tripId -> navController.navigate(TripEditRoute(tripId)) },
            onOpenMap = { tripId -> navController.navigate(TripMapRoute(tripId)) },
            onFindEvents = { tripId -> navController.navigate(TripFindEventsRoute(tripId)) },
            onOptimize = { tripId -> navController.navigate(TripOptimizeRoute(tripId)) },
            onAddItem = { tripId -> navController.navigate(TripItemCreateRoute(tripId)) },
            onEditItem = { tripId, itemId -> navController.navigate(TripItemEditRoute(tripId, itemId)) },
        )
    }
    composable<TripEditRoute> {
        EditTripRoute(
            onNavigateBack = navController::popBackStack,
            onSaved = navController::popBackStack,
            onDeleted = { navController.popBackStack(MainRoutes.Trips, inclusive = false) },
        )
    }
    composable<TripItemCreateRoute> {
        ItemEditorRoute(onNavigateBack = navController::popBackStack, onSaved = navController::popBackStack, onDeleted = navController::popBackStack)
    }
    composable<TripItemEditRoute> {
        ItemEditorRoute(onNavigateBack = navController::popBackStack, onSaved = navController::popBackStack, onDeleted = navController::popBackStack)
    }
    composable<TripFindEventsRoute> {
        AddLocalBuzzEventRoute(onNavigateBack = navController::popBackStack, onOpenEvent = onOpenEvent)
    }
    composable<TripMapRoute> {
        TripMapScreenRoute(onNavigateBack = navController::popBackStack)
    }
    composable<TripOptimizeRoute> {
        OptimizeRoute(onNavigateBack = navController::popBackStack)
    }
}

/**
 * Backward-compatible shim matching [MainScreen]'s *current*, unmodified
 * call site (`tripsScreens(navController)` — see `core/navigation/MainNavigation.kt`
 * import list) — this chunk cannot edit `MainScreen.kt` (outside Trips
 * Core's file ownership). Delegates straight to [tripsGraph], resolving
 * [onOpenEvent] to `core.navigation.EventDetailRoute` itself. Once the
 * integrator updates `MainScreen.kt` to call [tripsGraph] directly (see
 * `feature/trips/INTEGRATION_REQUIREMENTS.md`), this function can be deleted.
 */
fun NavGraphBuilder.tripsScreens(navController: NavHostController) {
    tripsGraph(
        navController = navController,
        onOpenEvent = { eventId -> navController.navigate(com.localbuzz.app.core.navigation.EventDetailRoute(eventId)) },
    )
}
