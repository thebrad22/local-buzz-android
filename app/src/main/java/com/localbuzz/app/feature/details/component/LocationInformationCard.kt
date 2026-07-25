package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Shared venue/address/distance/directions card for Event and Special
 * detail (`APP_SPEC.md`). Never displays raw latitude/longitude — only
 * [addressLine] (already-formatted text) and [distanceText] (already
 * miles-formatted via `DistanceFormatter`). [onDirections] is only offered
 * when the caller has coordinates or an address to route from; when neither
 * exists, the caller passes `null` and this card shows
 * [noLocationMessage] instead of a broken action.
 */
@Composable
fun LocationInformationCard(
    venueName: String?,
    addressLine: String?,
    distanceText: String?,
    modifier: Modifier = Modifier,
    onDirections: (() -> Unit)? = null,
    onCopyAddress: (() -> Unit)? = null,
    noLocationMessage: String = "Location details are unavailable for this listing.",
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        ) {
            if (venueName.isNullOrBlank() && addressLine.isNullOrBlank()) {
                Text(
                    text = noLocationMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            if (!venueName.isNullOrBlank()) {
                Text(text = venueName, style = MaterialTheme.typography.titleSmall)
            }
            if (!addressLine.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                    Text(
                        text = addressLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (onCopyAddress != null) {
                        IconButton(onClick = onCopyAddress) {
                            Icon(imageVector = LocalBuzzIcons.Copy, contentDescription = "Copy address")
                        }
                    }
                }
            }
            if (!distanceText.isNullOrBlank()) {
                Text(
                    text = distanceText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onDirections != null) {
                SecondaryButton(text = "Directions", onClick = onDirections, fullWidth = false, icon = LocalBuzzIcons.Directions)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LocationInformationCardPreview() {
    LocalBuzzTheme {
        LocationInformationCard(
            venueName = "The Blue Note",
            addressLine = "123 Main St, Austin, TX",
            distanceText = "1.2 mi away",
            onDirections = {},
            onCopyAddress = {},
        )
    }
}
