package com.localbuzz.app.feature.details.component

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Externally-discovered Event's visible source disclosure (`APP_SPEC.md`:
 * "externally discovered events must display a visible source card" — never
 * hidden, never a raw numeric confidence score). [onOpenSource] is only
 * offered when the caller has already confirmed [sourceUrl] passes
 * `SafeUrl.isSafe`.
 */
@Composable
fun SourceInformationCard(
    verificationLabel: String,
    sourceName: String?,
    retrievedAt: Instant?,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    onOpenSource: (() -> Unit)? = null,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        ) {
            Text(text = "Source-backed listing", style = MaterialTheme.typography.titleSmall)
            Text(text = verificationLabel, style = MaterialTheme.typography.bodyMedium)
            if (!sourceName.isNullOrBlank()) {
                Text(
                    text = "Source: $sourceName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (retrievedAt != null) {
                // LocalConfiguration.current (not Locale.getDefault()) so this
                // recomposes correctly on a locale change (Compose lint:
                // NonObservableLocale).
                val locale = LocalConfiguration.current.locales[0]
                val formatter = remember(locale) { DateTimeFormatter.ofPattern("MMM d, yyyy", locale) }
                Text(
                    text = "Last checked ${retrievedAt.atZone(zone).format(formatter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Verify event details before traveling or purchasing tickets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            if (onOpenSource != null) {
                SecondaryButton(
                    text = "Open Original Source",
                    onClick = onOpenSource,
                    fullWidth = false,
                    icon = LocalBuzzIcons.Source,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SourceInformationCardPreview() {
    LocalBuzzTheme {
        SourceInformationCard(
            verificationLabel = "Information from source",
            sourceName = "Downtown Events Calendar",
            retrievedAt = Instant.now(),
            zone = ZoneId.systemDefault(),
            onOpenSource = {},
        )
    }
}
