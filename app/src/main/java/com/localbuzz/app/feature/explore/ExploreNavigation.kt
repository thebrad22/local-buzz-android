package com.localbuzz.app.feature.explore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.ReportRoute
import com.localbuzz.app.core.navigation.SpecialDetailRoute
import com.localbuzz.app.feature.business.discovery.BusinessDiscoverySetupRoute
import kotlinx.serialization.Serializable

/**
 * Explore's own sub-destinations (`explore/results`, `explore/filters`,
 * `explore/map`, `explore/destination`). Defined here rather than in the
 * central `core.navigation.AppRoutes` since this chunk's file ownership only
 * covers `feature/explore/` -- Navigation Compose's type-safe `composable<T>()`
 * only requires `T` to be `@Serializable` and reachable from the
 * `NavGraphBuilder` that registers it, not declared in any particular file.
 * See `EXPLORE.md`'s architecture-decisions section.
 */
object ExploreRoutes {
    @Serializable
    data object Results

    @Serializable
    data object Filters

    @Serializable
    data object Map

    @Serializable
    data object Destination
}

/**
 * Registers `MainRoutes.Explore` plus every Explore sub-route on the same
 * flat `NavHost` `MainScreen.kt` already builds -- this function's name and
 * signature (`exploreScreen(navController)`) already match what
 * `MainScreen.kt` calls today, so **no change to `MainScreen.kt` is
 * needed** to pick up this rewrite. Detail navigation
 * (`EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute`/`ReportRoute`)
 * targets routes already registered on that same flat graph
 * (`feature/details/...`, Chunk 6) -- see `EXPLORE.md` for why this means no
 * `onOpenEvent`/`onOpenSpecial`/`onOpenBusiness` callback threading is
 * required either, unlike this chunk's original brief assumed.
 */
fun NavGraphBuilder.exploreScreen(navController: NavHostController) {
    composable<MainRoutes.Explore> { entry ->
        val viewModel = rememberExploreViewModel(navController, entry)
        ExploreRoute(
            viewModel = viewModel,
            onNavigateToResults = { navController.navigate(ExploreRoutes.Results) },
            onNavigateToDestination = { navController.navigate(ExploreRoutes.Destination) },
            onOpenEvent = { id -> navController.navigate(EventDetailRoute(id)) },
            onOpenSpecial = { id -> navController.navigate(SpecialDetailRoute(id)) },
            onOpenBusiness = { id -> navController.navigate(BusinessDetailRoute(id)) },
            onOpenReport = { entityType, entityId -> navController.navigate(ReportRoute(entityType, entityId)) },
        )
    }
    composable<ExploreRoutes.Results> { entry ->
        val viewModel = rememberExploreViewModel(navController, entry)
        ExploreResultsRoute(
            viewModel = viewModel,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToFilters = { navController.navigate(ExploreRoutes.Filters) },
            onNavigateToMap = { navController.navigate(ExploreRoutes.Map) },
            onOpenEvent = { id -> navController.navigate(EventDetailRoute(id)) },
            onOpenSpecial = { id -> navController.navigate(SpecialDetailRoute(id)) },
            onOpenBusiness = { id -> navController.navigate(BusinessDetailRoute(id)) },
            onOpenReport = { entityType, entityId -> navController.navigate(ReportRoute(entityType, entityId)) },
            onDiscoverBusinesses = {
                val geo = viewModel.uiState.value.activeLocation?.geo
                if (geo != null) {
                    navController.navigate(
                        BusinessDiscoverySetupRoute(
                            destinationLabel = viewModel.uiState.value.activeLocation?.label.orEmpty(),
                            latitude = geo.latitude,
                            longitude = geo.longitude,
                        ),
                    )
                }
            },
        )
    }
    composable<ExploreRoutes.Filters> { entry ->
        val viewModel = rememberExploreViewModel(navController, entry)
        ExploreFiltersRoute(viewModel = viewModel, onNavigateBack = { navController.popBackStack() })
    }
    composable<ExploreRoutes.Map> { entry ->
        val viewModel = rememberExploreViewModel(navController, entry)
        ExploreMapRoute(
            viewModel = viewModel,
            onNavigateBack = { navController.popBackStack() },
            onOpenEvent = { id -> navController.navigate(EventDetailRoute(id)) },
            onOpenSpecial = { id -> navController.navigate(SpecialDetailRoute(id)) },
            onOpenBusiness = { id -> navController.navigate(BusinessDetailRoute(id)) },
        )
    }
    composable<ExploreRoutes.Destination> { entry ->
        val viewModel = rememberExploreViewModel(navController, entry)
        ExploreDestinationRoute(viewModel = viewModel, onNavigateBack = { navController.popBackStack() })
    }
}

/** Every Explore sub-route shares one [ExploreViewModel] instance scoped to
 * the `MainRoutes.Explore` back-stack entry -- mirrors
 * `feature.home.HomeNavigation`'s `getBackStackEntry(MainRoutes.Home)`
 * pattern (`HOME_FEED.md` §1) so search/filter/sort/destination state
 * survives navigating between the landing, results, filters, map, and
 * destination screens instead of each one re-querying from scratch.
 *
 * [currentEntry] (the calling `composable<T> { entry -> ... }` lambda's own
 * entry, not [navController] itself) is the `remember` key lint requires
 * ([UnrememberedGetBackStackEntry] from `androidx.navigation.compose`) --
 * matches `HomeNavigation.kt`'s identical `remember(entry) { ... }` pattern.
 */
@Composable
private fun rememberExploreViewModel(navController: NavHostController, currentEntry: NavBackStackEntry): ExploreViewModel {
    val exploreEntry = remember(currentEntry) { navController.getBackStackEntry(MainRoutes.Explore) }
    return hiltViewModel(exploreEntry)
}
