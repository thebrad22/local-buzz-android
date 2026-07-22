package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.model.Category

@Composable
fun InterestsScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.INTERESTS,
        title = "What are you into?",
        subtitle = "Pick a few to personalize Home. Skip if you'd rather see everything.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 140.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(items = Category.entries, key = { it.name }) { category ->
                val selected = uiState.selectedInterests.contains(category)
                FilterChip(
                    selected = selected,
                    onClick = { onAction(OnboardingUiAction.InterestToggled(category)) },
                    label = { Text(category.displayName) },
                    modifier = Modifier.padding(4.dp),
                )
            }
        }
    }
}
