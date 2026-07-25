package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

enum class DetailBannerTone { NEUTRAL, WARNING }

/**
 * The one visual shared by every "Cancelled"/"Expired"/"Unpublished"/
 * "Information may have changed"/"Source-backed listing"/"Starts soon"/
 * "Expiring soon"/"Removed" banner across Event/Special detail
 * (`APP_SPEC.md`) — each screen supplies its own text and [tone]; this only
 * owns the shared visual treatment (never color alone — the text itself
 * always states the status).
 */
@Composable
fun DetailStatusBanner(text: String, modifier: Modifier = Modifier, tone: DetailBannerTone = DetailBannerTone.WARNING) {
    val containerColor = when (tone) {
        DetailBannerTone.WARNING -> MaterialTheme.colorScheme.errorContainer
        DetailBannerTone.NEUTRAL -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (tone) {
        DetailBannerTone.WARNING -> MaterialTheme.colorScheme.onErrorContainer
        DetailBannerTone.NEUTRAL -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(modifier = modifier.fillMaxWidth(), color = containerColor) {
        Row(
            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = LocalBuzzIcons.Cancelled, contentDescription = null, tint = contentColor)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                modifier = Modifier.padding(start = LocalBuzzDimens.space8),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DetailStatusBannerPreview() {
    LocalBuzzTheme {
        DetailStatusBanner(text = "This event has been cancelled")
    }
}
