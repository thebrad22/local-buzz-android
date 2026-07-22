package com.localbuzz.app.feature.onboarding

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.runtime.Composable
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField

/** The only mandatory onboarding step — see PROJECT_STATE.md decision #9.
 * No real location permission/geocoding yet; see [com.localbuzz.app.core.location.LocationProvider]. */
@Composable
fun LocationScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.LOCATION,
        title = "Where are you exploring from?",
        subtitle = "This powers everything nearby — required to continue. Device location " +
            "and manual search are wired up in a later chunk.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        LocalBuzzTextField(
            value = uiState.locationQuery,
            onValueChange = { onAction(OnboardingUiAction.LocationQueryChanged(it)) },
            label = "City or ZIP code",
            placeholder = "e.g. Austin, TX",
            leadingIcon = Icons.Filled.LocationOn,
        )
    }
}
