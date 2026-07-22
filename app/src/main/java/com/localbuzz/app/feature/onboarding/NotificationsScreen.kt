package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun NotificationsScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.NOTIFICATIONS,
        title = "Stay in the loop",
        subtitle = "Get notified about nearby events, specials, and Buzz activity. You can " +
            "change this anytime in Account settings.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Enable notifications", style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = uiState.notificationsEnabled,
                onCheckedChange = { onAction(OnboardingUiAction.NotificationsToggled(it)) },
            )
        }
    }
}
