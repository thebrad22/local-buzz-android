package com.localbuzz.app.feature.home

import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.core.navigation.HomeRoutes
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.SpecialDetailRoute
import com.localbuzz.app.core.navigation.TopLevelDestination
import com.localbuzz.app.core.navigation.navigateToTopLevel
import com.localbuzz.app.feature.business.BusinessManagementRoutes
import com.localbuzz.app.feature.details.PlaceholderScreen

/**
 * Home's own sub-graph (Chunk 5): the main feed plus card-tap/see-all
 * destinations. [HomeRoutes.SeeAll] is registered on the *same* `NavHost` as
 * [MainRoutes.Home] (not a nested graph) so
 * `navController.getBackStackEntry(MainRoutes.Home)` can locate the still-
 * on-the-back-stack Home entry and reuse its `HomeViewModel` instance for
 * "See all" — see `HomeSeeAllScreen.kt`. Card taps navigate directly to the
 * real `EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute`
 * (Chunk 6, registered on `MainScreen`'s NavHost) — the temporary
 * `HomeRoutes.DetailShell` placeholder from Chunk 5 is gone.
 */
fun NavGraphBuilder.homeScreen(navController: NavHostController) {
    composable<MainRoutes.Home> {
        HomeRoute(
            onOpenEvent = { id, _ -> navController.navigate(EventDetailRoute(id)) { launchSingleTop = true } },
            onOpenSpecial = { id, _ -> navController.navigate(SpecialDetailRoute(id)) { launchSingleTop = true } },
            onOpenBusiness = { id, _ -> navController.navigate(BusinessDetailRoute(id)) { launchSingleTop = true } },
            onOpenNotifications = { navController.navigate(HomeRoutes.Notifications) },
            onExplore = { navController.navigateToTopLevel(TopLevelDestination.EXPLORE) },
            onSeeAll = { section -> navController.navigate(HomeRoutes.SeeAll(section.name)) },
            onClaimBusiness = { businessId ->
                navController.navigate(BusinessManagementRoutes.RegisterBusiness(prefillBusinessId = businessId))
            },
        )
    }

    composable<HomeRoutes.Notifications> {
        PlaceholderScreen(
            title = "Notifications",
            message = "Your notification feed is coming in a future update.",
            onNavigateBack = navController::popBackStack,
        )
    }

    composable<HomeRoutes.SeeAll> { entry ->
        val route = entry.toRoute<HomeRoutes.SeeAll>()
        val section = runCatching { HomeSection.valueOf(route.sectionKey) }.getOrDefault(HomeSection.RECOMMENDED)
        val homeEntry = remember(entry) { navController.getBackStackEntry(MainRoutes.Home) }
        val viewModel: HomeViewModel = hiltViewModel(homeEntry)
        HomeSeeAllRoute(
            section = section,
            viewModel = viewModel,
            onOpenEvent = { id, _ -> navController.navigate(EventDetailRoute(id)) { launchSingleTop = true } },
            onOpenSpecial = { id, _ -> navController.navigate(SpecialDetailRoute(id)) { launchSingleTop = true } },
            onOpenBusiness = { id, _ -> navController.navigate(BusinessDetailRoute(id)) { launchSingleTop = true } },
            onNavigateBack = navController::popBackStack,
        )
    }
}
