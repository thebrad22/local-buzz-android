package com.localbuzz.app.feature.auth

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.localbuzz.app.core.navigation.AuthRoutes

/**
 * Authentication placeholder graph (APP_SPEC.md §3.2). Required navigation:
 * Welcome -> {CreateAccount, SignIn}; SignIn -> {ResetPassword, CreateAccount};
 * CreateAccount -> {SignIn, VerifyEmail}; VerifyEmail -> SignIn.
 */
fun NavGraphBuilder.authGraph(navController: NavHostController) {
    navigation<AuthRoutes.Graph>(startDestination = AuthRoutes.Welcome) {
        composable<AuthRoutes.Welcome> {
            WelcomeScreen(
                onCreateAccount = { navController.navigate(AuthRoutes.CreateAccount) },
                onSignIn = { navController.navigate(AuthRoutes.SignIn) },
            )
        }
        composable<AuthRoutes.SignIn> {
            SignInRoute(
                onNavigateBack = navController::popBackStack,
                onNavigateToResetPassword = { navController.navigate(AuthRoutes.ResetPassword) },
                onNavigateToCreateAccount = { navController.navigate(AuthRoutes.CreateAccount) },
            )
        }
        composable<AuthRoutes.CreateAccount> {
            CreateAccountRoute(
                onNavigateBack = navController::popBackStack,
                onNavigateToSignIn = { navController.navigate(AuthRoutes.SignIn) },
                onNavigateToVerifyEmail = { navController.navigate(AuthRoutes.VerifyEmail) },
            )
        }
        composable<AuthRoutes.VerifyEmail> {
            VerifyEmailScreen(
                onReturnToSignIn = {
                    navController.navigate(AuthRoutes.SignIn) {
                        popUpTo(AuthRoutes.Welcome)
                    }
                },
            )
        }
        composable<AuthRoutes.ResetPassword> {
            ResetPasswordRoute(onNavigateBack = navController::popBackStack)
        }
    }
}
