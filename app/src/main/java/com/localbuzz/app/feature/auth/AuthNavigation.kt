package com.localbuzz.app.feature.auth

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.localbuzz.app.core.navigation.AuthRoutes
import com.localbuzz.app.core.navigation.navigateToSplashAndResolve
import com.localbuzz.app.feature.details.PlaceholderScreen

/**
 * Required navigation: Welcome -> {CreateAccount, SignIn}; SignIn ->
 * {ResetPassword, CreateAccount}; CreateAccount -> {SignIn, VerifyEmail};
 * VerifyEmail -> SignIn (via Change Account/Sign Out). Every terminal
 * success (sign-in, registration, email verified, sign-out) navigates back
 * to [SplashRoute] with the whole back stack cleared rather than choosing
 * the next destination itself — see `AuthAppStartStateRepository`'s doc
 * comment for why.
 */
fun NavGraphBuilder.authGraph(navController: NavHostController) {
    navigation<AuthRoutes.Graph>(startDestination = AuthRoutes.Welcome) {
        composable<AuthRoutes.Welcome> {
            WelcomeScreen(
                onCreateAccount = { navController.navigate(AuthRoutes.CreateAccount) },
                onSignIn = { navController.navigate(AuthRoutes.SignIn) },
                onOpenTerms = { navController.navigate(AuthRoutes.Terms) },
                onOpenPrivacy = { navController.navigate(AuthRoutes.Privacy) },
            )
        }
        composable<AuthRoutes.Terms> {
            PlaceholderScreen(
                title = "Terms of Service",
                message = "The full LocalBuzz Terms of Service will be added in a later chunk.",
                onNavigateBack = navController::popBackStack,
            )
        }
        composable<AuthRoutes.Privacy> {
            PlaceholderScreen(
                title = "Privacy Policy",
                message = "The full LocalBuzz Privacy Policy will be added in a later chunk.",
                onNavigateBack = navController::popBackStack,
            )
        }
        composable<AuthRoutes.SignIn> {
            SignInRoute(
                onNavigateBack = navController::popBackStack,
                onNavigateToResetPassword = { navController.navigate(AuthRoutes.ResetPassword) },
                onNavigateToCreateAccount = { navController.navigate(AuthRoutes.CreateAccount) },
                onSignedIn = { navController.navigateToSplashAndResolve() },
            )
        }
        composable<AuthRoutes.CreateAccount> {
            CreateAccountRoute(
                onNavigateBack = navController::popBackStack,
                onNavigateToSignIn = { navController.navigate(AuthRoutes.SignIn) },
                onRegistered = { navController.navigateToSplashAndResolve() },
            )
        }
        composable<AuthRoutes.VerifyEmail> {
            VerifyEmailRoute(
                onVerified = { navController.navigateToSplashAndResolve() },
                onSignedOut = { navController.navigateToSplashAndResolve() },
            )
        }
        composable<AuthRoutes.ResetPassword> {
            ResetPasswordRoute(
                onNavigateBack = navController::popBackStack,
                onReturnToSignIn = navController::popBackStack,
            )
        }
    }
}

