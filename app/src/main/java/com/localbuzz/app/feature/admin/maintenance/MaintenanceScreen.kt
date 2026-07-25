package com.localbuzz.app.feature.admin.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * App-level maintenance block (`ANALYTICS_AND_CONFIG.md`'s "Maintenance
 * mode" section). Pure display — the decision to show it comes from
 * `core.config.MaintenanceGate.shouldBlock`, evaluated wherever the app's
 * top-level content is composed (root `NavHost`, out of this chunk's
 * ownership — see `feature/admin/INTEGRATION_REQUIREMENTS.md` for the
 * exact integration point). [onRetry] re-checks Remote Config rather than
 * restarting the app; [onGetHelp] opens the existing Account > Help
 * screen. Never blocks [onCriticalAccountAction] — an intentionally
 * separate escape hatch for anything the brief calls out as needing to
 * stay reachable during maintenance (e.g. sign-out, data export request).
 */
@Composable
fun MaintenanceScreen(
    message: String,
    onRetry: () -> Unit,
    onGetHelp: () -> Unit,
    modifier: Modifier = Modifier,
    onCriticalAccountAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(LocalBuzzDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = LocalBuzzIcons.BrandMark,
            contentDescription = null,
            modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge),
        )
        Text(
            text = "Down for maintenance",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(text = "Try again", onClick = onRetry, fullWidth = false)
        SecondaryButton(text = "Get help", onClick = onGetHelp, fullWidth = false)
        if (onCriticalAccountAction != null) {
            SecondaryButton(text = "Account settings", onClick = onCriticalAccountAction, fullWidth = false)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MaintenanceScreenPreview() {
    LocalBuzzTheme {
        MaintenanceScreen(
            message = "LocalBuzz is temporarily down for maintenance. Please try again soon.",
            onRetry = {},
            onGetHelp = {},
        )
    }
}
