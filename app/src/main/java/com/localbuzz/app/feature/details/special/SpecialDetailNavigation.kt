package com.localbuzz.app.feature.details.special

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.LocalBuzzDeepLinks
import com.localbuzz.app.core.navigation.SpecialDetailRoute

fun NavGraphBuilder.specialDetailScreen(navController: NavHostController) {
    composable<SpecialDetailRoute>(
        deepLinks = listOf(navDeepLink { uriPattern = LocalBuzzDeepLinks.SPECIAL_PATTERN }),
    ) {
        SpecialDetailScreen(
            onNavigateBack = navController::popBackStack,
            onOpenBusiness = { businessId -> navController.navigate(BusinessDetailRoute(businessId)) { launchSingleTop = true } },
            onOpenSpecial = { specialId -> navController.navigate(SpecialDetailRoute(specialId)) { launchSingleTop = true } },
        )
    }
}
