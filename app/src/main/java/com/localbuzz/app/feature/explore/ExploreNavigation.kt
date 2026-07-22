package com.localbuzz.app.feature.explore

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.MainRoutes

fun NavGraphBuilder.exploreScreen(navController: NavHostController) {
    composable<MainRoutes.Explore> {
        ExploreRoute()
    }
}
