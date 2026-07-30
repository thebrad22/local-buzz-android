package com.localbuzz.app.core.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.feature.account.accountGraph
import com.localbuzz.app.feature.business.businessGraph
import com.localbuzz.app.feature.business.businessScreens
import com.localbuzz.app.feature.business.discovery.businessDiscoveryGraph
import com.localbuzz.app.feature.buzz.buzzScreen
import com.localbuzz.app.feature.debug.debugInfoScreen
import com.localbuzz.app.feature.details.business.businessDetailScreen
import com.localbuzz.app.feature.details.event.eventDetailScreen
import com.localbuzz.app.feature.details.placeholderScreen
import com.localbuzz.app.feature.details.report.reportScreen
import com.localbuzz.app.feature.details.special.specialDetailScreen
import com.localbuzz.app.feature.explore.exploreScreen
import com.localbuzz.app.feature.home.homeScreen
import com.localbuzz.app.feature.notifications.NotificationSettingsScreen
import com.localbuzz.app.feature.notifications.NotificationsSettingsRoute
import com.localbuzz.app.feature.saved.savedItemsScreen
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.core.navigation.BusinessRoutes
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.core.navigation.SavedItemsRoute
import com.localbuzz.app.core.navigation.SpecialDetailRoute
import com.localbuzz.app.core.navigation.SubscriptionRoute
import com.localbuzz.app.feature.subscription.subscriptionScreen
import com.localbuzz.app.feature.trips.tripsScreens

/**
 * Hosts the 5 bottom-navigation destinations plus every screen reached
 * "from" Main that isn't itself a tab (business management, subscription,
 * saved items, trip creation, debug tooling, generic placeholders). Uses its
 * own [NavHostController] so it never re-enters Splash/Auth/Onboarding.
 */
@Composable
fun MainScreen(onSignedOut: () -> Unit) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { destination ->
        currentDestination?.hasRoute(destination.route::class) == true
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                LocalBuzzBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = navController::navigateToTopLevel,
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = MainRoutes.Home,
            modifier = Modifier.padding(padding),
        ) {
            homeScreen(navController)
            exploreScreen(navController)
            buzzScreen(navController)
            tripsScreens(navController)
            accountGraph(
                navController = navController,
                onOpenSaved = { navController.navigate(SavedItemsRoute) },
                onOpenTrips = { navController.navigateToTopLevel(TopLevelDestination.TRIPS) },
                onOpenBusinesses = { navController.navigate(BusinessRoutes.MyBusinesses) },
                onOpenSubscription = { navController.navigate(SubscriptionRoute) },
                onOpenNotificationSettings = { navController.navigate(NotificationsSettingsRoute) },
                onSignedOut = onSignedOut,
            )
            composable<NotificationsSettingsRoute> {
                NotificationSettingsScreen(onNavigateBack = navController::popBackStack)
            }
            businessScreens(navController)
            businessGraph(
                navController = navController,
                onOpenPublishedEvent = { id -> navController.navigate(EventDetailRoute(id)) },
                onOpenPublishedSpecial = { id -> navController.navigate(SpecialDetailRoute(id)) },
                onOpenPublicBusiness = { id -> navController.navigate(BusinessDetailRoute(id)) },
            )
            businessDiscoveryGraph(navController)
            subscriptionScreen(navController)
            savedItemsScreen(navController)
            debugInfoScreen(navController)
            placeholderScreen(navController)
            eventDetailScreen(navController)
            specialDetailScreen(navController)
            businessDetailScreen(navController)
            reportScreen(navController)
        }
    }
}

@Composable
private fun LocalBuzzBottomBar(
    currentDestination: NavDestination?,
    onNavigate: (TopLevelDestination) -> Unit,
) {
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentDestination?.hasRoute(destination.route::class) == true
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigate(destination) },
                icon = {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = null,
                    )
                },
                label = { Text(stringResource(destination.labelRes)) },
            )
        }
    }
}
