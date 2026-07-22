package com.localbuzz.app

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.core.navigation.SplashRoute
import com.localbuzz.app.core.navigation.mainGraph
import com.localbuzz.app.feature.auth.accountStatusScreens
import com.localbuzz.app.feature.auth.authGraph
import com.localbuzz.app.feature.onboarding.onboardingGraph
import com.localbuzz.app.feature.splash.splashScreen

/** Root composable: one [androidx.navigation.NavHostController] spanning
 * Splash -> {Authentication, Verify Email, Onboarding, Account Status,
 * Deletion Pending} -> Main, per APP_SPEC.md §3.2. */
@Composable
fun LocalBuzzApp() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = SplashRoute) {
        splashScreen(navController)
        authGraph(navController)
        onboardingGraph(navController)
        accountStatusScreens(navController)
        mainGraph(navController)
    }
}
