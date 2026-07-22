package com.localbuzz.app.core.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable

fun NavGraphBuilder.mainGraph(navController: NavHostController) {
    composable<MainRoutes.Graph> {
        MainScreen()
    }
}
