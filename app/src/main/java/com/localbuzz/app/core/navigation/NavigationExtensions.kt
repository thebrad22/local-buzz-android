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

/**
 * Every top-level auth/onboarding transition (sign-in success, registration
 * success, email verified, onboarding completed, sign-out, account status
 * resolved) routes through this — back to [SplashRoute] with the entire
 * back stack cleared — rather than navigating to a specific destination
 * itself. Splash re-resolves via `AuthAppStartStateRepository` and is the
 * only place that ever chooses among the top-level destinations; see that
 * repository's doc comment for why. This both clears the authenticated back
 * stack on sign-out and clears the auth back stack after onboarding
 * completes, satisfying "no Back reveals previously-authenticated content"
 * with one shared mechanism instead of a bespoke `popUpTo` at each call site.
 */
fun NavHostController.navigateToSplashAndResolve() {
    navigate(SplashRoute) { popUpTo(0) { inclusive = true } }
}
