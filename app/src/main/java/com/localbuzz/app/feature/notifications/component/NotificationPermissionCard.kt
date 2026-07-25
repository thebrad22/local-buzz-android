package com.localbuzz.app.feature.notifications.component

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.notifications.NotificationPermissionChecker
import com.localbuzz.app.core.notifications.NotificationPermissionState

/**
 * Reflects and drives the OS-level `POST_NOTIFICATIONS` permission from the
 * Notification Settings screen. Deliberately never requests the permission
 * on first composition — only after the user explicitly taps "Enable
 * notifications" (spec requirement #2), matching the same rationale-first
 * shape `feature/onboarding/NotificationsScreen.kt` already established,
 * just with an added [NotificationPermissionState.PERMANENTLY_DENIED]
 * branch this screen needs that onboarding's simpler flow doesn't (spec
 * requirement #5: an "Open Settings" action after permanent denial).
 *
 * This card is the *only* thing gated by permission state on this screen —
 * the category preference toggles below it stay fully editable regardless
 * (spec requirement #7), so this composable never wraps or disables
 * anything else.
 */
@Composable
fun NotificationPermissionCard(
    permissionState: NotificationPermissionState,
    onPermissionStateChanged: (NotificationPermissionState) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (permissionState == NotificationPermissionState.NOT_APPLICABLE || permissionState == NotificationPermissionState.GRANTED) {
        if (permissionState == NotificationPermissionState.GRANTED) {
            Card(modifier = modifier.fillMaxWidth()) {
                Text(
                    text = "Notifications are enabled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(LocalBuzzDimens.space16),
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val checker = remember(context) { NotificationPermissionChecker(context.applicationContext) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val activity = context as? Activity
        val shouldShowRationale = activity?.let {
            androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
        } ?: false
        onPermissionStateChanged(checker.resolveState(shouldShowRationale))
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        ) {
            when (permissionState) {
                NotificationPermissionState.NOT_REQUESTED -> {
                    Text(
                        text = "Turn on notifications",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Get alerts for saved events, expiring specials, and Buzz replies. You choose exactly what to hear about below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton(
                        text = "Enable notifications",
                        onClick = {
                            checker.markRequested()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onPermissionStateChanged(NotificationPermissionState.GRANTED)
                            }
                        },
                        fullWidth = false,
                    )
                }
                NotificationPermissionState.DENIED -> {
                    Text(
                        text = "Notifications are off",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "You turned off notifications. You can turn them back on any time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton(
                        text = "Enable notifications",
                        onClick = {
                            checker.markRequested()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onPermissionStateChanged(NotificationPermissionState.GRANTED)
                            }
                        },
                        fullWidth = false,
                    )
                }
                NotificationPermissionState.PERMANENTLY_DENIED -> {
                    Text(
                        text = "Notifications are off",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Notifications are blocked in system settings. Open settings to turn them back on.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SecondaryButton(
                        text = "Open settings",
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        fullWidth = false,
                    )
                }
                NotificationPermissionState.NOT_APPLICABLE, NotificationPermissionState.GRANTED -> Unit
            }
        }
    }
}
