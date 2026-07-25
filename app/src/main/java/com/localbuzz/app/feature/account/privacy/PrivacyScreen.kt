package com.localbuzz.app.feature.account.privacy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Static legal-document hub — no ViewModel/UiState (matches project
 * convention #14: static screens with no real state skip the ceremony).
 * Privacy Policy / Terms of Service open external URLs — this project has no
 * hosted legal content yet (same "not configured yet" status as
 * `feature/auth`'s own Terms/Privacy placeholders), so these are placeholder
 * `localbuzz.app` URLs that don't currently resolve; see
 * `INTEGRATION_REQUIREMENTS.md`'s "Required legal-document URLs". Community
 * Guidelines reuses the real, already-built `BuzzRoutes.Guidelines` screen
 * rather than duplicating it.
 */
@Composable
fun PrivacyRoute(
    onNavigateBack: () -> Unit,
    onNavigateToGuidelines: () -> Unit,
) {
    val context = LocalContext.current

    Scaffold(topBar = { LocalBuzzTopBar(title = "Privacy and terms", onNavigateBack = onNavigateBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            ListItem(
                headlineContent = { Text("Privacy Policy") },
                trailingContent = { Icon(imageVector = Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                modifier = Modifier.clickable { ExternalIntents.launchWebsite(context, PRIVACY_POLICY_URL) },
            )
            ListItem(
                headlineContent = { Text("Terms of Service") },
                trailingContent = { Icon(imageVector = Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                modifier = Modifier.clickable { ExternalIntents.launchWebsite(context, TERMS_OF_SERVICE_URL) },
            )
            ListItem(
                headlineContent = { Text("Community Guidelines") },
                leadingContent = { Icon(imageVector = Icons.Filled.Groups, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onNavigateToGuidelines),
            )
            Text(
                text = "LocalBuzz never sells your personal data. Precise location, date of birth, and gender are private and never shown to other users.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(LocalBuzzDimens.space16),
            )
        }
    }
}

private const val PRIVACY_POLICY_URL = "https://localbuzz.app/privacy"
private const val TERMS_OF_SERVICE_URL = "https://localbuzz.app/terms"

@Preview(showBackground = true)
@Composable
private fun PrivacyScreenPreview() {
    LocalBuzzTheme {
        PrivacyRoute(onNavigateBack = {}, onNavigateToGuidelines = {})
    }
}
