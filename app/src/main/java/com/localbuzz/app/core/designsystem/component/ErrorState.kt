package com.localbuzz.app.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Standard error state: concise message, retry action, and debug-build-only
 * technical details (APP_SPEC.md §9: errors are surfaced honestly, never
 * silently swallowed, but end users don't need a stack trace).
 */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    debugDetails: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(LocalBuzzDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
    ) {
        Icon(
            imageVector = LocalBuzzIcons.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(text = "Try again", onClick = onRetry, fullWidth = false)
        if (BuildConfig.DEBUG && debugDetails != null) {
            Text(
                text = debugDetails,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ErrorStatePreview() {
    LocalBuzzTheme {
        ErrorState(
            message = "We couldn't load events right now.",
            onRetry = {},
            debugDetails = "HTTP 503 from geminiSearchCache proxy",
        )
    }
}
