package com.localbuzz.app.feature.saved

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.core.navigation.SavedItemsRoute
import com.localbuzz.app.core.navigation.SpecialDetailRoute

fun NavGraphBuilder.savedItemsScreen(navController: NavHostController) {
    composable<SavedItemsRoute> {
        SavedItemsScreen(
            onNavigateBack = navController::popBackStack,
            onOpenEvent = { eventId -> navController.navigate(EventDetailRoute(eventId)) { launchSingleTop = true } },
            onOpenSpecial = { specialId -> navController.navigate(SpecialDetailRoute(specialId)) { launchSingleTop = true } },
            onOpenBusiness = { businessId -> navController.navigate(BusinessDetailRoute(businessId)) { launchSingleTop = true } },
        )
    }
}
