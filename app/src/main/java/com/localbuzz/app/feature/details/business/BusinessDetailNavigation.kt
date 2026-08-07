package com.localbuzz.app.feature.details.business

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.core.navigation.LocalBuzzDeepLinks
import com.localbuzz.app.core.navigation.SpecialDetailRoute
import com.localbuzz.app.feature.business.BusinessManagementRoutes

fun NavGraphBuilder.businessDetailScreen(navController: NavHostController) {
    composable<BusinessDetailRoute>(
        deepLinks = listOf(navDeepLink { uriPattern = LocalBuzzDeepLinks.BUSINESS_PATTERN }),
    ) {
        BusinessDetailScreen(
            onNavigateBack = navController::popBackStack,
            onOpenEvent = { eventId -> navController.navigate(EventDetailRoute(eventId)) { launchSingleTop = true } },
            onOpenSpecial = { specialId -> navController.navigate(SpecialDetailRoute(specialId)) { launchSingleTop = true } },
            onClaimBusiness = { businessId ->
                navController.navigate(BusinessManagementRoutes.RegisterBusiness(prefillBusinessId = businessId))
            },
        )
    }
}
