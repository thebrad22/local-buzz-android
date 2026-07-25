package com.localbuzz.app.core.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable

fun NavGraphBuilder.mainGraph(navController: NavHostController) {
    composable<MainRoutes.Graph> {
        // MainScreen owns its own nested NavHostController for the 5
        // bottom-nav tabs — sign-out needs to escape back to *this* root
        // controller to reach Splash, since SplashRoute is only registered
        // there, not on the nested one.
        MainScreen(onSignedOut = { navController.navigateToSplashAndResolve() })
    }
}
