package com.localbuzz.app.feature.home.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes

/** The 5 standard discovery-card actions (`APP_SPEC.md`), grouped so every
 * card composable takes one parameter instead of 5 separate lambdas. */
data class DiscoveryCardActions(
    val onOpen: () -> Unit,
    val onToggleSave: () -> Unit,
    val onShare: () -> Unit,
    val onDirections: () -> Unit,
    val onReport: () -> Unit,
)

/** Visibly labeled, never disguised as an organic card (`APP_SPEC.md`:
 * "support sponsored content without disguising it"). */
@Composable
fun SponsoredLabel(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = LocalBuzzShapes.pill,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = "Sponsored",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space8, vertical = LocalBuzzDimens.space4),
        )
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, label: String = "Verified") {
    androidx.compose.foundation.layout.Row(
        modifier = modifier,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(LocalBuzzDimens.space4),
    ) {
        Icon(
            imageVector = LocalBuzzIcons.Verified,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(LocalBuzzDimens.iconSizeSmall),
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** Mirrors [VerifiedBadge]'s exact shape (`Row { Icon + Text }`) — a
 * distinct icon/color pairing so "Unclaimed" is never confusable with
 * "Verified" even for a colorblind user (icon + text label, never color
 * alone). Shown on [com.localbuzz.app.domain.model.BusinessStatus.UNCLAIMED]
 * businesses discovered by `discoverExternalBusinesses`
 * (`BUSINESS_DISCOVERY.md`) — real local businesses found on the web that
 * haven't registered with LocalBuzz yet. */
@Composable
fun UnclaimedBadge(modifier: Modifier = Modifier, label: String = "Unclaimed") {
    androidx.compose.foundation.layout.Row(
        modifier = modifier,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(LocalBuzzDimens.space4),
    ) {
        Icon(
            imageVector = LocalBuzzIcons.Unclaimed,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(LocalBuzzDimens.iconSizeSmall),
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Small rounded month/day date badge (event cards). */
@Composable
fun DateBadge(month: String, day: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = LocalBuzzShapes.small,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space8, vertical = LocalBuzzDimens.space4),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            Text(text = month, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            Text(text = day, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

/** Save/unsave toggle — a distinct icon and content description per state,
 * announced by screen readers (`APP_SPEC.md`: "announce saved state"). */
@Composable
fun SaveIconButton(isSaved: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, itemLabel: String = "item") {
    IconButton(onClick = onToggle, modifier = modifier.size(LocalBuzzDimens.minTouchTarget)) {
        Icon(
            imageVector = if (isSaved) LocalBuzzIcons.Saved else LocalBuzzIcons.Unsaved,
            contentDescription = if (isSaved) "Unsave $itemLabel" else "Save $itemLabel",
            tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Overflow menu shared by every card: Share, Directions, Report — each
 * item exposes its own content description via its visible text. */
@Composable
fun CardOverflowMenu(
    onShare: () -> Unit,
    onDirections: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }, modifier = modifier.size(LocalBuzzDimens.minTouchTarget)) {
        Icon(imageVector = LocalBuzzIcons.OverflowMenu, contentDescription = "More actions")
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(LocalBuzzIcons.Share, contentDescription = null) },
            onClick = { expanded = false; onShare() },
        )
        DropdownMenuItem(
            text = { Text("Directions") },
            leadingIcon = { Icon(LocalBuzzIcons.Directions, contentDescription = null) },
            onClick = { expanded = false; onDirections() },
        )
        DropdownMenuItem(
            text = { Text("Report") },
            leadingIcon = { Icon(LocalBuzzIcons.Report, contentDescription = null) },
            onClick = { expanded = false; onReport() },
        )
    }
}

/** Status label shown when a card can't be opened normally — cancelled
 * events, expired specials — announced in the card's merged accessibility
 * description, never conveyed by color alone. */
@Composable
fun StatusLabel(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = LocalBuzzShapes.pill,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(horizontal = LocalBuzzDimens.space8, vertical = LocalBuzzDimens.space4),
        )
    }
}
