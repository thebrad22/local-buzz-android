package com.localbuzz.app.feature.onboarding

import androidx.compose.runtime.Composable
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField

@Composable
fun OptionalDetailsScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.OPTIONAL_DETAILS,
        title = "Anything else?",
        subtitle = "A short bio helps neighbors and businesses get to know you in Buzz. Totally optional.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        LocalBuzzTextField(
            value = uiState.bio,
            onValueChange = { onAction(OnboardingUiAction.BioChanged(it)) },
            label = "Bio",
            placeholder = "Tell us a bit about yourself",
            singleLine = false,
        )
    }
}
