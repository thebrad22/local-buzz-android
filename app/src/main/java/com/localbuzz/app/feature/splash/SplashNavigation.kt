package com.localbuzz.app.feature.splash

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.AccountStatusRoute
import com.localbuzz.app.core.navigation.AppRoute
import com.localbuzz.app.core.navigation.AppStartDestination
import com.localbuzz.app.core.navigation.AuthRoutes
import com.localbuzz.app.core.navigation.DeletionPendingRoute
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.OnboardingRoutes
import com.localbuzz.app.core.navigation.SplashRoute

/**
 * Splash is the only place any of these six destinations is chosen — every
 * other screen that needs to "resolve and route again" (sign-in success,
 * registration success, verification confirmed, onboarding completion,
 * sign-out) navigates back to [SplashRoute] with the entire back stack
 * cleared, rather than re-deriving the destination itself (see
 * `AuthAppStartStateRepository`'s doc comment). This keeps the routing table
 * in exactly one place and makes "no navigation loops" easy to reason about.
 */
fun NavGraphBuilder.splashScreen(navController: NavHostController) {
    composable<SplashRoute> {
        SplashRoute(
            onResolved = { destination ->
                val target: AppRoute = when (destination) {
                    AppStartDestination.AUTHENTICATION -> AuthRoutes.Graph
                    AppStartDestination.VERIFY_EMAIL -> AuthRoutes.VerifyEmail
                    AppStartDestination.ONBOARDING -> OnboardingRoutes.Graph
                    AppStartDestination.MAIN -> MainRoutes.Graph
                    // AccountStatus.UNKNOWN never resolves here (see
                    // AuthAppStartStateRepository — UNKNOWN falls through to
                    // the onboarding/main branch), so SUSPENDED is a safe,
                    // honest default label rather than a reachable no-op case.
                    AppStartDestination.ACCOUNT_STATUS -> AccountStatusRoute(AccountStatus.SUSPENDED.value)
                    AppStartDestination.DELETION_PENDING -> DeletionPendingRoute
                }
                navController.navigate(target) {
                    popUpTo(SplashRoute) { inclusive = true }
                }
            },
        )
    }
}
