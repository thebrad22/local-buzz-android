package com.localbuzz.app.feature.details

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Generic "coming later" destination shared by Account rows without a
 * dedicated feature module yet (Notifications settings, Privacy & Security,
 * Help). Event/special/business detail screens (also conceptually part of
 * this package per the project structure) will replace ad-hoc uses of this
 * once real content models exist.
 */
@Composable
fun PlaceholderScreen(
    title: String,
    message: String,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = title, onNavigateBack = onNavigateBack) },
    ) { padding ->
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaceholderScreenPreview() {
    LocalBuzzTheme {
        PlaceholderScreen(
            title = "Notifications",
            message = "Notification preferences will be added in a later chunk.",
            onNavigateBack = {},
        )
    }
}
