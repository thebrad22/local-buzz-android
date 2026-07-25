package com.localbuzz.app.feature.notifications

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable

/**
 * Feature-owned sub-graph for Notifications — deliberately **not** called
 * from anywhere in this codebase yet, since wiring it into `MainScreen.kt`
 * requires editing a file outside this chunk's ownership boundary. See
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md` for the exact
 * `notificationsGraph(...)` call another session needs to add.
 *
 * Follows the same shape as `feature/saved/SavedNavigation.kt`: one
 * `composable<Route> { Screen(...) }` block per route, [navController] used
 * directly for in-graph navigation (Center -> Settings, Center -> Detail),
 * and every "leaves this graph" destination expressed as a callback so this
 * file never references `core/navigation/AppRoutes.kt` types directly
 * (off-limits) — the caller (`MainScreen.kt`, per the integration doc)
 * supplies real navigation for each.
 */
fun NavGraphBuilder.notificationsGraph(
    navController: NavHostController,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenBuzzThread: (channelId: String, messageId: String) -> Unit,
    onOpenTrip: (String) -> Unit,
) {
    composable<NotificationsRoute> {
        NotificationCenterScreen(
            onNavigateBack = navController::popBackStack,
            onOpenEvent = onOpenEvent,
            onOpenSpecial = onOpenSpecial,
            onOpenBusiness = onOpenBusiness,
            onOpenBuzzThread = onOpenBuzzThread,
            onOpenTrip = onOpenTrip,
            onOpenSettings = { navController.navigate(NotificationsSettingsRoute) },
            onOpenDetail = { notificationId -> navController.navigate(NotificationDetailRoute(notificationId)) { launchSingleTop = true } },
        )
    }

    composable<NotificationsSettingsRoute> {
        NotificationSettingsScreen(onNavigateBack = navController::popBackStack)
    }

    composable<NotificationDetailRoute> {
        NotificationDetailScreen(
            onNavigateBack = navController::popBackStack,
            onOpenEvent = onOpenEvent,
            onOpenSpecial = onOpenSpecial,
            onOpenBusiness = onOpenBusiness,
            onOpenBuzzThread = onOpenBuzzThread,
            onOpenTrip = onOpenTrip,
        )
    }
}
