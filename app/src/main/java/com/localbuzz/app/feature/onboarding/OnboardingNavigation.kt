package com.localbuzz.app.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.OnboardingRoutes

/**
 * Onboarding placeholder graph. All 7 steps share one [OnboardingViewModel]
 * instance scoped to this graph's own back stack entry, so step data
 * survives Back/Continue navigation within the flow (APP_SPEC.md §3.2).
 */
fun NavGraphBuilder.onboardingGraph(navController: NavHostController) {
    navigation<OnboardingRoutes.Graph>(startDestination = OnboardingRoutes.NamePhoto) {
        composable<OnboardingRoutes.NamePhoto> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            NamePhotoScreen(
                uiState = uiState,
                onAction = onAction,
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.Location)
                },
            )
        }
        composable<OnboardingRoutes.Location> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            LocationScreen(
                uiState = uiState,
                onAction = onAction,
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.SearchRadius)
                },
            )
        }
        composable<OnboardingRoutes.SearchRadius> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            SearchRadiusScreen(
                uiState = uiState,
                onAction = onAction,
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.Interests)
                },
            )
        }
        composable<OnboardingRoutes.Interests> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            InterestsScreen(
                uiState = uiState,
                onAction = onAction,
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.OptionalDetails)
                },
            )
        }
        composable<OnboardingRoutes.OptionalDetails> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            OptionalDetailsScreen(
                uiState = uiState,
                onAction = onAction,
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.Notifications)
                },
            )
        }
        composable<OnboardingRoutes.Notifications> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            NotificationsScreen(
                uiState = uiState,
                onAction = onAction,
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.Completion)
                },
            )
        }
        composable<OnboardingRoutes.Completion> {
            CompletionScreen(
                onGetStarted = {
                    navController.navigate(MainRoutes.Graph) {
                        popUpTo(OnboardingRoutes.Graph) { inclusive = true }
                    }
                },
            )
        }
    }
}

@Composable
private fun onboardingState(
    navController: NavHostController,
    entry: NavBackStackEntry,
): Pair<OnboardingUiState, (OnboardingUiAction) -> Unit> {
    val parentEntry = remember(entry) { navController.getBackStackEntry(OnboardingRoutes.Graph) }
    val viewModel: OnboardingViewModel = hiltViewModel(parentEntry)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    return uiState to viewModel::onAction
}
