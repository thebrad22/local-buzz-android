package com.localbuzz.app.feature.details.event

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.core.navigation.LocalBuzzDeepLinks

/**
 * Registered directly on `MainScreen`'s single flat `NavHost`
 * (`MainScreen.kt`) alongside Home/Explore/Buzz/Trips/Account/Saved — never
 * nested inside Home's own sub-graph, since Event detail is reachable from
 * many places (`DETAIL_SCREENS.md`). `launchSingleTop = true` at every call
 * site avoids piling up duplicate back-stack entries when the same event is
 * opened again from a different surface (e.g. Similar Events).
 */
fun NavGraphBuilder.eventDetailScreen(navController: NavHostController) {
    composable<EventDetailRoute>(
        deepLinks = listOf(navDeepLink { uriPattern = LocalBuzzDeepLinks.EVENT_PATTERN }),
    ) {
        EventDetailScreen(
            onNavigateBack = navController::popBackStack,
            onOpenBusiness = { businessId -> navController.navigate(BusinessDetailRoute(businessId)) { launchSingleTop = true } },
            onOpenEvent = { eventId -> navController.navigate(EventDetailRoute(eventId)) { launchSingleTop = true } },
        )
    }
}
