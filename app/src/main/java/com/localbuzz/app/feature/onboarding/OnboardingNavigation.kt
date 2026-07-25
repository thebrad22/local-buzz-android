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
import com.localbuzz.app.core.navigation.AppRoute
import com.localbuzz.app.core.navigation.OnboardingRoutes
import com.localbuzz.app.core.navigation.navigateToSplashAndResolve

/**
 * All 8 steps share one [OnboardingViewModel] instance scoped to this
 * graph's own back stack entry, so step data survives Back/Continue
 * navigation within the flow. Completion is the only step that performs a
 * real write (triggered on entering that screen, see [CompletionScreen]) —
 * every other step only updates in-memory/DataStore-persisted state.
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
                    navController.navigate(OnboardingRoutes.Review)
                },
            )
        }
        composable<OnboardingRoutes.Review> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            ReviewScreen(
                uiState = uiState,
                onAction = { action ->
                    onAction(action)
                    if (action is OnboardingUiAction.EditStep) {
                        navController.navigate(routeForStep(action.step))
                    }
                },
                onBack = navController::popBackStack,
                onContinue = {
                    onAction(OnboardingUiAction.Continue)
                    navController.navigate(OnboardingRoutes.Completion)
                },
            )
        }
        composable<OnboardingRoutes.Completion> { entry ->
            val (uiState, onAction) = onboardingState(navController, entry)
            CompletionScreen(
                uiState = uiState,
                onAction = onAction,
                onGetStarted = { navController.navigateToSplashAndResolve() },
            )
        }
    }
}

private fun routeForStep(step: OnboardingStep): AppRoute = when (step) {
    OnboardingStep.NAME_PHOTO -> OnboardingRoutes.NamePhoto
    OnboardingStep.LOCATION -> OnboardingRoutes.Location
    OnboardingStep.SEARCH_RADIUS -> OnboardingRoutes.SearchRadius
    OnboardingStep.INTERESTS -> OnboardingRoutes.Interests
    OnboardingStep.OPTIONAL_DETAILS -> OnboardingRoutes.OptionalDetails
    OnboardingStep.NOTIFICATIONS -> OnboardingRoutes.Notifications
    OnboardingStep.REVIEW -> OnboardingRoutes.Review
    OnboardingStep.COMPLETION -> OnboardingRoutes.Completion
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
