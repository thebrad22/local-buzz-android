package com.localbuzz.app.feature.trips

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.CreateTripRoute
import com.localbuzz.app.core.navigation.MainRoutes

fun NavGraphBuilder.tripsScreens(navController: NavHostController) {
    composable<MainRoutes.Trips> {
        TripsRoute(onCreateTrip = { navController.navigate(CreateTripRoute) })
    }
    composable<CreateTripRoute> {
        CreateTripScreen(onNavigateBack = navController::popBackStack)
    }
}
