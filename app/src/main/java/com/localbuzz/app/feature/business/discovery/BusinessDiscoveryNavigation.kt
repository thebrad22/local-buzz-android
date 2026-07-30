package com.localbuzz.app.feature.business.discovery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import com.localbuzz.app.feature.business.BusinessManagementRoutes

/**
 * Self-contained nav graph for business discovery, registered on whatever
 * flat `NavHost` the caller passes -- mirrors
 * `feature/trips/discovery/TripEventDiscoveryNavigation.kt`'s own layering.
 * [onClaim]'s default wiring (used by [businessDiscoveryGraph]'s own
 * `NavGraphBuilder` receiver) sends the caller straight into
 * `BusinessManagementRoutes.RegisterBusiness` pre-filled from the claimed
 * candidate -- "claiming" is purely a navigation action with no Firestore
 * write of its own; the registration wizard that opens is the exact same
 * one any other user reaches, still starting `unverified`/`draft`.
 */
fun NavGraphBuilder.businessDiscoveryGraph(navController: NavHostController) {
    composable<BusinessDiscoverySetupRoute> {
        val viewModel: BusinessDiscoveryViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val route = it.toRoute<BusinessDiscoverySetupRoute>()
        BusinessDiscoverySearchScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = navController::popBackStack,
            onSearchStarted = {
                navController.navigate(
                    BusinessDiscoveryResultsRoute(route.destinationLabel, route.latitude, route.longitude, route.radiusMiles),
                ) { launchSingleTop = true }
            },
        )
    }
    composable<BusinessDiscoveryResultsRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<BusinessDiscoveryResultsRoute>()
        val parentEntry = remember(backStackEntry) {
            navController.getBackStackEntry(BusinessDiscoverySetupRoute(route.destinationLabel, route.latitude, route.longitude, route.radiusMiles))
        }
        val viewModel: BusinessDiscoveryViewModel = hiltViewModel(parentEntry)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        BusinessDiscoveryResultsScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = navController::popBackStack,
            onOpenDetail = { candidateId ->
                navController.navigate(
                    BusinessDiscoveryDetailRoute(route.destinationLabel, route.latitude, route.longitude, route.radiusMiles, candidateId),
                )
            },
            onClaim = { candidateId ->
                uiState.candidates.firstOrNull { it.candidateId == candidateId }?.let { candidate ->
                    navController.navigate(candidate.toRegisterBusinessRoute())
                }
            },
        )
    }
    composable<BusinessDiscoveryDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<BusinessDiscoveryDetailRoute>()
        val parentEntry = remember(backStackEntry) {
            navController.getBackStackEntry(BusinessDiscoverySetupRoute(route.destinationLabel, route.latitude, route.longitude, route.radiusMiles))
        }
        val viewModel: BusinessDiscoveryViewModel = hiltViewModel(parentEntry)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val candidate = uiState.candidates.firstOrNull { it.candidateId == route.candidateId }
        BusinessDiscoveryDetailScreen(
            candidate = candidate,
            onClaim = { navController.navigate(it.toRegisterBusinessRoute()) },
            onNavigateBack = navController::popBackStack,
        )
    }
}

/** [com.localbuzz.app.domain.usecase.business.BusinessCategory] doesn't cover every discovery category 1:1 (e.g. "cafe"/"restaurant" both map to "food") -- an honest best-effort mapping, never a fabricated exact match. */
private fun discoveryToBusinessCategoryValue(category: String?): String? = when (category) {
    "restaurant", "cafe" -> "food"
    "retail" -> "shopping"
    "nightlife" -> "nightlife"
    "fitness" -> "wellness"
    "arts_culture" -> "arts_culture"
    "outdoors" -> "outdoors"
    "lodging" -> "travel"
    "service", "other" -> "other"
    else -> null
}

private fun DiscoveredBusinessCandidate.toRegisterBusinessRoute(): BusinessManagementRoutes.RegisterBusiness =
    BusinessManagementRoutes.RegisterBusiness(
        prefillName = name,
        prefillCategory = discoveryToBusinessCategoryValue(category),
        prefillDescription = description,
        prefillEmail = email,
        prefillPhone = phone,
        prefillWebsiteUrl = websiteUrl,
        prefillAddressLine1 = address,
        prefillLatitude = latitude,
        prefillLongitude = longitude,
    )
