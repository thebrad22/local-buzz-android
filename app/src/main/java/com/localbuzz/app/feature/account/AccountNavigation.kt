package com.localbuzz.app.feature.account

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.BusinessRoutes
import com.localbuzz.app.core.navigation.DebugInfoRoute
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.PlaceholderRoute
import com.localbuzz.app.core.navigation.SavedItemsRoute
import com.localbuzz.app.core.navigation.SubscriptionRoute

fun NavGraphBuilder.accountScreen(
    navController: NavHostController,
    onNavigateToMyTrips: () -> Unit,
) {
    composable<MainRoutes.Account> {
        AccountRoute(
            onNavigateToSavedItems = { navController.navigate(SavedItemsRoute) },
            onNavigateToMyTrips = onNavigateToMyTrips,
            onNavigateToMyBusinesses = { navController.navigate(BusinessRoutes.MyBusinesses) },
            onNavigateToSubscription = { navController.navigate(SubscriptionRoute) },
            onNavigateToPlaceholder = { titleRes, messageRes ->
                navController.navigate(PlaceholderRoute(titleRes, messageRes))
            },
            onNavigateToDebugInfo = { navController.navigate(DebugInfoRoute) },
        )
    }
}
