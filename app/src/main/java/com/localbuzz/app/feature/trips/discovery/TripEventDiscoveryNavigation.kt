package com.localbuzz.app.feature.trips.discovery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute

/**
 * This chunk's own self-contained nav graph, registered on whatever flat
 * `NavHost` the caller passes — matching this codebase's established
 * "no nested sub-graphs" convention (`PROJECT_STATE.md` decisions #39/#41).
 * [onOpenTrip] lets a caller (e.g. a "back to trip" action) reach
 * `TripDetailRoute` without this package importing `feature/trips`
 * directly.
 *
 * **Not registered anywhere yet** — this brief's route paths
 * (`trips/{tripId}/find-events`, `.../results`, `.../filters`,
 * `.../detail/{candidateId}`) overlap in name only with Trips Core's
 * already-shipped, already-wired `TripFindEventsRoute` (which opens
 * `AddLocalBuzzEventRoute`, a saved/nearby-LocalBuzz-events list with a
 * `NOT_CONFIGURED` placeholder card). They are distinct Kotlin route types
 * with no runtime collision, but a real integration decision is needed —
 * see `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md`.
 */
fun NavGraphBuilder.tripEventDiscoveryGraph(
    navController: NavHostController,
    onOpenTrip: (String) -> Unit,
) {
    composable<TripEventDiscoverySetupRoute> {
        val viewModel: TripEventDiscoveryViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val route = it.toRoute<TripEventDiscoverySetupRoute>()
        TripEventDiscoverySearchScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = { onOpenTrip(route.tripId) },
            onOpenFilters = { navController.navigate(TripEventDiscoveryFiltersRoute(route.tripId)) },
            onSearchStarted = {
                navController.navigate(TripEventDiscoveryResultsRoute(route.tripId)) {
                    launchSingleTop = true
                }
            },
        )
    }
    composable<TripEventDiscoveryFiltersRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<TripEventDiscoveryFiltersRoute>()
        val parentEntry = remember(backStackEntry) { navController.getBackStackEntry(TripEventDiscoverySetupRoute(route.tripId)) }
        val viewModel: TripEventDiscoveryViewModel = hiltViewModel(parentEntry)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        TripEventDiscoveryFiltersScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = navController::popBackStack,
        )
    }
    composable<TripEventDiscoveryResultsRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<TripEventDiscoveryResultsRoute>()
        val parentEntry = remember(backStackEntry) { navController.getBackStackEntry(TripEventDiscoverySetupRoute(route.tripId)) }
        val viewModel: TripEventDiscoveryViewModel = hiltViewModel(parentEntry)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        TripEventDiscoveryResultsScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = navController::popBackStack,
            onOpenFilters = { navController.navigate(TripEventDiscoveryFiltersRoute(route.tripId)) },
            onOpenDetail = { candidateId -> navController.navigate(TripEventDiscoveryDetailRoute(route.tripId, candidateId)) },
            isAlreadySaved = viewModel::isAlreadySaved,
        )
    }
    composable<TripEventDiscoveryDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<TripEventDiscoveryDetailRoute>()
        val parentEntry = remember(backStackEntry) { navController.getBackStackEntry(TripEventDiscoverySetupRoute(route.tripId)) }
        val viewModel: TripEventDiscoveryViewModel = hiltViewModel(parentEntry)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val candidate = uiState.candidates.firstOrNull { it.candidateId == route.candidateId }
        TripEventDiscoveryDetailScreen(
            candidate = candidate,
            alreadySaved = candidate?.let(viewModel::isAlreadySaved) ?: false,
            isSaving = uiState.savingCandidateId == route.candidateId,
            transientMessage = uiState.transientMessage,
            onTransientMessageShown = { viewModel.onAction(TripEventDiscoveryUiAction.TransientMessageShown) },
            onSave = { candidate?.let { viewModel.onAction(TripEventDiscoveryUiAction.SaveCandidate(it)) } },
            onNavigateBack = navController::popBackStack,
        )
    }
}
