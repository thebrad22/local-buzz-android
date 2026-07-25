package com.localbuzz.app.feature.account.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/** Static About screen — no ViewModel/UiState (project convention #14). */
@Composable
fun AboutRoute(
    onNavigateBack: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
) {
    Scaffold(topBar = { LocalBuzzTopBar(title = "About", onNavigateBack = onNavigateBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16)) {
            Text(text = "LocalBuzz", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            Text(
                text = "Discover local events, specials, and businesses near you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            ListItem(headlineContent = { Text("Version") }, trailingContent = { Text(BuildConfig.VERSION_NAME) })
            ListItem(headlineContent = { Text("Build number") }, trailingContent = { Text(BuildConfig.VERSION_CODE.toString()) })
            ListItem(
                headlineContent = { Text("Privacy and terms") },
                modifier = Modifier.clickable(onClick = onNavigateToPrivacy),
            )
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Text(
                text = "© ${java.time.Year.now()} LocalBuzz. All rights reserved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AboutScreenPreview() {
    LocalBuzzTheme {
        AboutRoute(onNavigateBack = {}, onNavigateToPrivacy = {})
    }
}
