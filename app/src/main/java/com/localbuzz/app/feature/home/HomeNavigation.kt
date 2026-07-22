package com.localbuzz.app.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.TopLevelDestination
import com.localbuzz.app.core.navigation.navigateToTopLevel

fun NavGraphBuilder.homeScreen(navController: NavHostController) {
    composable<MainRoutes.Home> {
        HomeRoute(onSeeAllCategory = { navController.navigateToTopLevel(TopLevelDestination.EXPLORE) })
    }
}
