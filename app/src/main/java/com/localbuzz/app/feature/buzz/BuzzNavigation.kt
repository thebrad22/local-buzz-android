package com.localbuzz.app.feature.buzz

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.SubscriptionRoute

fun NavGraphBuilder.buzzScreen(navController: NavHostController) {
    composable<MainRoutes.Buzz> {
        BuzzRoute(onNavigateToSubscription = { navController.navigate(SubscriptionRoute) })
    }
}
