package com.localbuzz.app.feature.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun SearchRadiusScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.SEARCH_RADIUS,
        title = "How far should we look?",
        subtitle = "You can change this anytime from Account settings.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Text(
            text = "${uiState.searchRadiusMiles.toInt()} miles",
            style = MaterialTheme.typography.titleMedium,
        )
        Slider(
            value = uiState.searchRadiusMiles,
            onValueChange = { onAction(OnboardingUiAction.SearchRadiusChanged(it)) },
            valueRange = 1f..50f,
            modifier = Modifier.semantics {
                contentDescription = "Search radius, ${uiState.searchRadiusMiles.toInt()} miles"
            },
        )
    }
}
