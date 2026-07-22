package com.localbuzz.app.feature.subscription

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.SubscriptionRoute

fun NavGraphBuilder.subscriptionScreen(navController: NavHostController) {
    composable<SubscriptionRoute> {
        SubscriptionRoute(onNavigateBack = navController::popBackStack)
    }
}
