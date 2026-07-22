package com.localbuzz.app.feature.debug

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.DebugInfoRoute

fun NavGraphBuilder.debugInfoScreen(navController: NavHostController) {
    composable<DebugInfoRoute> {
        DebugInfoRoute(onNavigateBack = navController::popBackStack)
    }
}
