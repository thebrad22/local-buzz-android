package com.localbuzz.app.core.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

/**
 * Switches to a bottom-nav tab the same way tapping its [NavigationBarItem]
 * would (single top, saved/restored state) — shared by the bottom bar itself
 * and by any screen that jumps to a tab programmatically (e.g. Home's
 * "See all" -> Explore, Account's "My trips" -> Trips).
 */
fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
