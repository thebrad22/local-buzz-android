package com.localbuzz.app.feature.details

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import com.localbuzz.app.core.navigation.PlaceholderRoute

fun NavGraphBuilder.placeholderScreen(navController: NavHostController) {
    composable<PlaceholderRoute> { entry ->
        val route = entry.toRoute<PlaceholderRoute>()
        PlaceholderRouteContent(route = route, onNavigateBack = navController::popBackStack)
    }
}

@Composable
private fun PlaceholderRouteContent(route: PlaceholderRoute, onNavigateBack: () -> Unit) {
    PlaceholderScreen(
        title = stringResource(route.titleRes),
        message = stringResource(route.messageRes),
        onNavigateBack = onNavigateBack,
    )
}
