package com.localbuzz.app.feature.business

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.localbuzz.app.core.navigation.BusinessRoutes

/** Business management placeholder routes. Not part of bottom navigation —
 * reached only from Account -> My Businesses (APP_SPEC.md §3.1). */
fun NavGraphBuilder.businessScreens(navController: NavHostController) {
    composable<BusinessRoutes.MyBusinesses> {
        MyBusinessesScreen(
            onNavigateBack = navController::popBackStack,
            onRegisterBusiness = { navController.navigate(BusinessRoutes.Register) },
        )
    }
    composable<BusinessRoutes.Register> {
        RegisterBusinessScreen(onNavigateBack = navController::popBackStack)
    }
    composable<BusinessRoutes.Dashboard> { entry ->
        val route = entry.toRoute<BusinessRoutes.Dashboard>()
        BusinessDashboardScreen(
            businessId = route.businessId,
            onNavigateBack = navController::popBackStack,
            onCreateEvent = { navController.navigate(BusinessRoutes.CreateEvent) },
            onCreateSpecial = { navController.navigate(BusinessRoutes.CreateSpecial) },
        )
    }
    composable<BusinessRoutes.CreateEvent> {
        CreateEventScreen(onNavigateBack = navController::popBackStack)
    }
    composable<BusinessRoutes.CreateSpecial> {
        CreateSpecialScreen(onNavigateBack = navController::popBackStack)
    }
}
