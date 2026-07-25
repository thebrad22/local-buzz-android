package com.localbuzz.app.feature.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.NotificationPreferences

private data class NotificationCategoryRow(
    val label: String,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit,
)

@Composable
fun NotificationsScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val prefs = uiState.notificationPreferences
    fun update(transform: NotificationPreferences.() -> NotificationPreferences) {
        onAction(OnboardingUiAction.NotificationPreferenceToggled(prefs.transform()))
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onAction(OnboardingUiAction.NotificationPermissionResult(granted))
    }

    val rows = listOf(
        NotificationCategoryRow("Event reminders", prefs.savedEventReminders) { update { copy(savedEventReminders = it) } },
        NotificationCategoryRow("Event changes", prefs.eventChanges) { update { copy(eventChanges = it) } },
        NotificationCategoryRow("Expiring specials", prefs.expiringSpecials) { update { copy(expiringSpecials = it) } },
        NotificationCategoryRow("Weekend recommendations", prefs.weekendRecommendations) {
            update { copy(weekendRecommendations = it) }
        },
        NotificationCategoryRow("Buzz replies", prefs.buzzReplies) { update { copy(buzzReplies = it) } },
        NotificationCategoryRow("Business verification updates", prefs.businessVerification) {
            update { copy(businessVerification = it) }
        },
        NotificationCategoryRow("Business post expiration", prefs.businessPostExpiration) {
            update { copy(businessPostExpiration = it) }
        },
        NotificationCategoryRow("Trip reminders", prefs.tripReminders) { update { copy(tripReminders = it) } },
        NotificationCategoryRow("Marketing and promotions", prefs.marketing) { update { copy(marketing = it) } },
    )

    OnboardingStepScaffold(
        step = OnboardingStep.NOTIFICATIONS,
        title = "Stay in the loop",
        subtitle = "Choose what you'd like to hear about — you can change this anytime in Account settings.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Column {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = row.label, style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = row.checked, onCheckedChange = row.onToggle)
                }
            }
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            HorizontalDivider()
            Spacer(Modifier.height(LocalBuzzDimens.space16))

            when (uiState.notificationPermissionState) {
                NotificationPermissionState.NOT_REQUESTED -> {
                    PrimaryButton(
                        text = "Enable notifications",
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onAction(OnboardingUiAction.NotificationPermissionResult(true))
                            }
                        },
                        fullWidth = false,
                    )
                    Spacer(Modifier.height(LocalBuzzDimens.space8))
                    SecondaryButton(
                        text = "Not now",
                        onClick = { onAction(OnboardingUiAction.NotificationPermissionSkipped) },
                        fullWidth = false,
                    )
                }
                NotificationPermissionState.GRANTED -> Text(
                    text = "Notifications enabled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                NotificationPermissionState.DENIED -> Text(
                    text = "You can turn on notifications later from Account settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NotificationPermissionState.NOT_APPLICABLE -> Unit
            }
        }
    }
}
