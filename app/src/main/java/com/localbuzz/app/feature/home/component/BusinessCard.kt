package com.localbuzz.app.feature.home.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.component.PlaceholderAccent
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.feature.business.discovery.businessDiscoveryCategoryAccent
import com.localbuzz.app.feature.business.discovery.businessDiscoveryCategoryIcon
import com.localbuzz.app.feature.home.format.BusinessOpenState
import com.localbuzz.app.feature.home.format.DistanceFormatter
import com.localbuzz.app.feature.trips.discovery.discoveryAccent
import com.localbuzz.app.feature.trips.discovery.discoveryIcon

/** Grouped actions for [BusinessCard] — [onCall]/[onWebsite] are `null` when
 * the business has no phone/website on file, in which case that menu item
 * is omitted entirely rather than shown disabled. */
data class BusinessCardActions(
    val onOpen: () -> Unit,
    val onToggleSave: () -> Unit,
    val onShare: () -> Unit,
    val onDirections: () -> Unit,
    val onCall: (() -> Unit)?,
    val onWebsite: (() -> Unit)?,
    val onReport: () -> Unit,
)

/** Reusable Business card (`APP_SPEC.md` §"Reusable Business card"). */
@Composable
fun BusinessCard(
    business: Business,
    distanceMiles: Double,
    isSaved: Boolean,
    isNew: Boolean,
    activeEventsCount: Int?,
    activeSpecialsCount: Int?,
    openState: BusinessOpenState,
    actions: BusinessCardActions,
    modifier: Modifier = Modifier,
) {
    val isVerified = business.verificationStatus == BusinessVerificationStatus.VERIFIED
    val distanceLabel = DistanceFormatter.format(distanceMiles)
    val openLabel = when (openState) {
        BusinessOpenState.OPEN -> "Open now"
        BusinessOpenState.CLOSED -> "Closed"
        BusinessOpenState.HOURS_UNAVAILABLE -> "Hours unavailable"
    }

    val accessibilityDescription = buildString {
        append(business.name)
        append(", ").append(business.category)
        append(", ").append(distanceLabel)
        append(", ").append(openLabel)
        if (isVerified) append(", Verified")
        if (isNew) append(", New on LocalBuzz")
        activeEventsCount?.takeIf { it > 0 }?.let { append(", $it active events") }
        activeSpecialsCount?.takeIf { it > 0 }?.let { append(", $it active specials") }
        append(", ").append(if (isSaved) "Saved" else "Not saved")
    }

    Surface(
        modifier = modifier
            .clickable(onClick = actions.onOpen)
            .semantics(mergeDescendants = true) { contentDescription = accessibilityDescription },
        shape = LocalBuzzShapes.medium,
        tonalElevation = 1.dp,
    ) {
        Column {
            AsyncImageCard(
                contentDescription = business.name,
                imageUrl = business.coverImageUrl ?: business.logoUrl,
                placeholderIcon = businessCategoryIcon(business.category),
                accent = businessCategoryAccent(business.category),
            )
            Column(modifier = Modifier.padding(LocalBuzzDimens.space12)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = business.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = business.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SaveIconButton(isSaved = isSaved, onToggle = actions.onToggleSave, itemLabel = "business")
                    BusinessOverflowMenu(actions)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = distanceLabel, style = MaterialTheme.typography.bodySmall)
                    Text(text = "•", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = openLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (openState == BusinessOpenState.OPEN) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if ((activeEventsCount != null && activeEventsCount > 0) || (activeSpecialsCount != null && activeSpecialsCount > 0)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                        activeEventsCount?.takeIf { it > 0 }?.let {
                            Text(text = "$it active event${if (it == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall)
                        }
                        activeSpecialsCount?.takeIf { it > 0 }?.let {
                            Text(text = "$it active special${if (it == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = LocalBuzzDimens.space4),
                ) {
                    if (isVerified) VerifiedBadge()
                    if (isNew) {
                        Text(
                            text = "New on LocalBuzz",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * [Business.category] is free text drawn from one of two taxonomies: the
 * registration wizard's [com.localbuzz.app.domain.usecase.business.BusinessCategory]
 * (which reuses [EventCategory]'s exact string vocabulary -- see that enum's
 * doc comment) for owner-registered businesses, or the separate Gemini
 * discovery-only vocabulary (`restaurant`, `cafe`, ...) for auto-published
 * discovered businesses. Tries the registered vocabulary first since it's
 * the richer icon set; falls back to the discovery vocabulary (which
 * defaults to a generic store icon) for anything that doesn't match.
 */
private fun businessCategoryIcon(category: String): ImageVector {
    val asEventCategory = EventCategory.fromValue(category)
    if (asEventCategory != EventCategory.UNKNOWN && asEventCategory != EventCategory.OTHER) {
        return asEventCategory.discoveryIcon()
    }
    return businessDiscoveryCategoryIcon(category)
}

/** Mirrors [businessCategoryIcon]'s same two-taxonomy fallback, for [AsyncImageCard]'s placeholder tint. */
private fun businessCategoryAccent(category: String): PlaceholderAccent {
    val asEventCategory = EventCategory.fromValue(category)
    if (asEventCategory != EventCategory.UNKNOWN && asEventCategory != EventCategory.OTHER) {
        return asEventCategory.discoveryAccent()
    }
    return businessDiscoveryCategoryAccent(category)
}

@Composable
private fun BusinessOverflowMenu(actions: BusinessCardActions) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }, modifier = Modifier.width(LocalBuzzDimens.minTouchTarget)) {
        Icon(imageVector = LocalBuzzIcons.OverflowMenu, contentDescription = "More actions")
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(LocalBuzzIcons.Share, contentDescription = null) },
            onClick = { expanded = false; actions.onShare() },
        )
        DropdownMenuItem(
            text = { Text("Directions") },
            leadingIcon = { Icon(LocalBuzzIcons.Directions, contentDescription = null) },
            onClick = { expanded = false; actions.onDirections() },
        )
        actions.onCall?.let { onCall ->
            DropdownMenuItem(
                text = { Text("Call") },
                leadingIcon = { Icon(LocalBuzzIcons.Call, contentDescription = null) },
                onClick = { expanded = false; onCall() },
            )
        }
        actions.onWebsite?.let { onWebsite ->
            DropdownMenuItem(
                text = { Text("Website") },
                leadingIcon = { Icon(LocalBuzzIcons.Website, contentDescription = null) },
                onClick = { expanded = false; onWebsite() },
            )
        }
        DropdownMenuItem(
            text = { Text("Report") },
            leadingIcon = { Icon(LocalBuzzIcons.Report, contentDescription = null) },
            onClick = { expanded = false; actions.onReport() },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun BusinessCardPreview() {
    LocalBuzzTheme {
        BusinessCard(
            business = Business(
                id = "sample-business", schemaVersion = 1, ownerUid = "owner", managerUids = emptyList(),
                name = "Sample Coffee House (Demo)", normalizedName = "sample coffee house demo", slug = "sample-coffee-house-demo",
                category = "Food & Drink", description = null, email = null, phone = "+15551234567",
                websiteUrl = "https://example.com", socialLinks = com.localbuzz.app.domain.model.SocialLinks(),
                address = null, geo = null, geohash = null, city = "Denver", state = "CO", country = "US",
                timezone = "America/Denver", hours = null, logoUrl = null, coverImageUrl = null,
                verificationStatus = BusinessVerificationStatus.VERIFIED, verificationMethod = null,
                status = com.localbuzz.app.domain.model.BusinessStatus.ACTIVE, profileCompleteness = 80,
                createdAt = null, updatedAt = null, publishedAt = null,
            ),
            distanceMiles = 0.8,
            isSaved = false,
            isNew = true,
            activeEventsCount = 2,
            activeSpecialsCount = 1,
            openState = com.localbuzz.app.feature.home.format.BusinessOpenState.OPEN,
            actions = BusinessCardActions({}, {}, {}, {}, {}, {}, {}),
            modifier = Modifier.width(240.dp),
        )
    }
}
