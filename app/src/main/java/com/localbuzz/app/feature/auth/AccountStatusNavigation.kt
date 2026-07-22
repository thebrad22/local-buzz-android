package com.localbuzz.app.feature.auth

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.AccountStatusRoute
import com.localbuzz.app.core.navigation.DeletionPendingRoute
import com.localbuzz.app.core.navigation.SplashRoute

/**
 * Both routes render the same [AccountStatusScreen]/[AccountStatusViewModel]
 * (which observes the live account document itself, see that ViewModel's
 * doc comment) — kept as two distinct [com.localbuzz.app.core.navigation.AppRoute]
 * types to match APP_SPEC.md's routing table naming both destinations
 * explicitly, without duplicating the screen implementation.
 */
fun NavGraphBuilder.accountStatusScreens(navController: NavHostController) {
    composable<AccountStatusRoute> {
        AccountStatusRoute(
            onSignedOut = {
                navController.navigate(SplashRoute) { popUpTo(0) { inclusive = true } }
            },
        )
    }
    composable<DeletionPendingRoute> {
        AccountStatusRoute(
            onSignedOut = {
                navController.navigate(SplashRoute) { popUpTo(0) { inclusive = true } }
            },
        )
    }
}
