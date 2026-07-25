package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.localbuzz.app.domain.model.InterestCategory

@Composable
fun ReviewScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.REVIEW,
        title = "Review your profile",
        subtitle = "Everything looks good? You can always change these later in Account settings.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
        continueLabel = "Looks good",
    ) {
        Column {
            ReviewRow("Name", uiState.displayName.ifBlank { "Not set" }) {
                onAction(OnboardingUiAction.EditStep(OnboardingStep.NAME_PHOTO))
            }
            HorizontalDivider()
            ReviewRow("Location", uiState.locationSelection?.label ?: "Not set") {
                onAction(OnboardingUiAction.EditStep(OnboardingStep.LOCATION))
            }
            HorizontalDivider()
            ReviewRow("Search radius", "${uiState.searchRadiusMiles} miles") {
                onAction(OnboardingUiAction.EditStep(OnboardingStep.SEARCH_RADIUS))
            }
            HorizontalDivider()
            ReviewRow(
                "Interests",
                InterestCategory.entries.filter { it.id in uiState.selectedInterestIds }
                    .joinToString(", ") { it.displayName }.ifBlank { "None selected" },
            ) { onAction(OnboardingUiAction.EditStep(OnboardingStep.INTERESTS)) }
            HorizontalDivider()
            ReviewRow(
                "Optional details",
                listOfNotNull(
                    uiState.dateOfBirth.ifBlank { null }?.let { "DOB set" },
                    uiState.gender?.displayName,
                ).joinToString(", ").ifBlank { "Not provided" },
            ) { onAction(OnboardingUiAction.EditStep(OnboardingStep.OPTIONAL_DETAILS)) }
            HorizontalDivider()
            ReviewRow(
                "Notifications",
                when (uiState.notificationPermissionState) {
                    NotificationPermissionState.GRANTED -> "Enabled"
                    NotificationPermissionState.NOT_APPLICABLE -> "Preferences saved"
                    else -> "Not enabled"
                },
            ) { onAction(OnboardingUiAction.EditStep(OnboardingStep.NOTIFICATIONS)) }
        }
    }
}

@Composable
private fun ReviewRow(label: String, value: String, onEdit: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = onEdit) { Text("Edit") }
    }
}
