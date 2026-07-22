package com.localbuzz.app.feature.saved

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.SavedItemsRoute

fun NavGraphBuilder.savedItemsScreen(navController: NavHostController) {
    composable<SavedItemsRoute> {
        SavedItemsScreen(onNavigateBack = navController::popBackStack)
    }
}
