package com.localbuzz.app.feature.account.help

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/** Static Help center — no ViewModel/UiState (project convention #14). FAQ
 * and Contact support open external URLs/mailto (no hosted FAQ content
 * exists yet — same "not configured" status as Privacy Policy/Terms; see
 * `INTEGRATION_REQUIREMENTS.md`); Send feedback and Report a problem both
 * hand off to the real Feedback screen, the latter pre-selecting the
 * technical-problem category. */
@Composable
fun HelpRoute(
    onNavigateBack: () -> Unit,
    onNavigateToFeedback: () -> Unit,
) {
    val context = LocalContext.current

    Scaffold(topBar = { LocalBuzzTopBar(title = "Help", onNavigateBack = onNavigateBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            ListItem(
                headlineContent = { Text("FAQ") },
                leadingContent = { Icon(imageVector = Icons.Filled.HelpOutline, contentDescription = null) },
                trailingContent = { Icon(imageVector = Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                modifier = Modifier.clickable { ExternalIntents.launchWebsite(context, FAQ_URL) },
            )
            ListItem(
                headlineContent = { Text("Contact support") },
                leadingContent = { Icon(imageVector = Icons.Filled.Email, contentDescription = null) },
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                data = android.net.Uri.parse("mailto:$SUPPORT_EMAIL")
                            },
                        )
                    }
                },
            )
            ListItem(
                headlineContent = { Text("Send feedback") },
                leadingContent = { Icon(imageVector = Icons.Filled.Feedback, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onNavigateToFeedback),
            )
            ListItem(
                headlineContent = { Text("Report a technical problem") },
                leadingContent = { Icon(imageVector = Icons.Filled.BugReport, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onNavigateToFeedback),
            )
            Text(
                text = "LocalBuzz ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(LocalBuzzDimens.space16),
            )
        }
    }
}

private const val FAQ_URL = "https://localbuzz.app/help"
private const val SUPPORT_EMAIL = "support@localbuzz.app"

@Preview(showBackground = true)
@Composable
private fun HelpScreenPreview() {
    LocalBuzzTheme {
        HelpRoute(onNavigateBack = {}, onNavigateToFeedback = {})
    }
}
