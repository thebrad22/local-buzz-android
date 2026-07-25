package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * The standardized Save/Share/Directions/Report row shared by all three
 * detail screens' headers — the primary, entity-specific CTAs (Get
 * Tickets, Claim Offer, Call, ...) live in each screen's own layout instead
 * of here, since those genuinely differ per entity type
 * (`DETAIL_SCREENS.md`).
 */
@Composable
fun EngagementActionBar(
    isSaved: Boolean,
    onToggleSave: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onDirections: (() -> Unit)? = null,
    onReport: (() -> Unit)? = null,
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        IconButton(onClick = onToggleSave, modifier = Modifier) {
            Icon(
                imageVector = if (isSaved) LocalBuzzIcons.Saved else LocalBuzzIcons.Unsaved,
                contentDescription = if (isSaved) "Unsave" else "Save",
                tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onShare) {
            Icon(imageVector = LocalBuzzIcons.Share, contentDescription = "Share")
        }
        if (onDirections != null) {
            IconButton(onClick = onDirections) {
                Icon(imageVector = LocalBuzzIcons.Directions, contentDescription = "Directions")
            }
        }
        if (onReport != null) {
            IconButton(onClick = onReport) {
                Icon(imageVector = LocalBuzzIcons.Report, contentDescription = "Report")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EngagementActionBarPreview() {
    LocalBuzzTheme {
        EngagementActionBar(isSaved = true, onToggleSave = {}, onShare = {}, onDirections = {}, onReport = {})
    }
}
