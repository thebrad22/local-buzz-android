package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.PrivateProfile

private val QUICK_OPTIONS_MILES = listOf(5, 10, 25, 50)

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
        subtitle = if (uiState.isLocationDeferred) {
            "This applies once you set a location — you can do that anytime from Account settings."
        } else {
            "You can change this anytime from Account settings."
        },
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Column {
            Row {
                QUICK_OPTIONS_MILES.forEach { miles ->
                    FilterChip(
                        selected = uiState.searchRadiusMiles == miles,
                        onClick = { onAction(OnboardingUiAction.SearchRadiusChanged(miles)) },
                        label = { Text("$miles mi") },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            Text(
                text = "${uiState.searchRadiusMiles} miles",
                style = MaterialTheme.typography.titleMedium,
            )
            Slider(
                value = uiState.searchRadiusMiles.toFloat(),
                onValueChange = { onAction(OnboardingUiAction.SearchRadiusChanged(it.toInt())) },
                valueRange = PrivateProfile.MIN_SEARCH_RADIUS_MILES.toFloat()..PrivateProfile.MAX_SEARCH_RADIUS_MILES.toFloat(),
                modifier = Modifier.semantics {
                    contentDescription = "Search radius, ${uiState.searchRadiusMiles} miles"
                },
            )
        }
    }
}
