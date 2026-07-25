package com.localbuzz.app.feature.home.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.feature.home.format.DistanceFormatter
import com.localbuzz.app.feature.home.format.HomeDateTimeFormatter
import com.localbuzz.app.feature.home.format.SpecialPriceFormatter
import java.time.Instant
import java.time.ZoneId

/** Reusable Special card (`APP_SPEC.md` §"Reusable Special card"). */
@Composable
fun SpecialCard(
    special: Special,
    businessName: String?,
    distanceMiles: Double,
    isSaved: Boolean,
    isBusinessVerified: Boolean,
    actions: DiscoveryCardActions,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val price = SpecialPriceFormatter.format(special.originalPrice, special.offerPrice, special.currency)
    val distanceLabel = DistanceFormatter.format(distanceMiles)
    val expirationLabel = HomeDateTimeFormatter.expirationLabel(special.expiresAt, now, zone)
    val isExpired = expirationLabel == "Expired"

    val displayBusinessName = businessName ?: "Local business"
    val accessibilityDescription = buildString {
        append(special.title)
        append(", ").append(displayBusinessName)
        if (price.hasPriceInfo) {
            price.offerPriceText?.let { append(", ").append(it) }
            price.discountLabel?.let { append(", ").append(it) }
        }
        append(", ").append(expirationLabel)
        append(", ").append(distanceLabel)
        if (special.sponsored) append(", Sponsored")
        if (isBusinessVerified) append(", Verified business")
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
            Box(modifier = Modifier.fillMaxWidth()) {
                AsyncImageCard(contentDescription = special.title, imageUrl = special.imageUrl)
                if (special.sponsored) {
                    SponsoredLabel(modifier = Modifier.align(Alignment.TopEnd).padding(LocalBuzzDimens.space8))
                }
            }
            Column(modifier = Modifier.padding(LocalBuzzDimens.space12)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayBusinessName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = special.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SaveIconButton(isSaved = isSaved, onToggle = actions.onToggleSave, itemLabel = "special")
                    CardOverflowMenu(onShare = actions.onShare, onDirections = actions.onDirections, onReport = actions.onReport)
                }
                if (price.hasPriceInfo) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        price.originalPriceText?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        price.offerPriceText?.let {
                            Text(text = it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        price.discountLabel?.let {
                            Text(text = it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else {
                    Text(text = "Special offer", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = expirationLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(text = "•", style = MaterialTheme.typography.bodySmall)
                    Text(text = distanceLabel, style = MaterialTheme.typography.bodySmall)
                }
                if (isBusinessVerified) {
                    VerifiedBadge(modifier = Modifier.padding(top = LocalBuzzDimens.space4), label = "Verified business")
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SpecialCardPreview() {
    LocalBuzzTheme {
        SpecialCard(
            special = Special(
                id = "sample-special", schemaVersion = 1, ownerUid = "owner", businessId = "biz",
                title = "Sample Happy Hour (Demo)", normalizedTitle = "sample happy hour demo", description = null,
                imageUrl = null, originalPrice = 12.0, offerPrice = 8.0, currency = "USD", couponCode = null,
                terms = null, startsAt = Instant.now(), expiresAt = Instant.now().plusSeconds(3600 * 5),
                redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false,
                quantityCap = null, address = null, geo = null, geohash = null, city = "Denver", state = "CO",
                country = "US", timezone = "America/Denver",
                status = com.localbuzz.app.domain.model.SpecialStatus.PUBLISHED, sponsored = false,
                popularityScore = 0.0, createdAt = null, updatedAt = null, publishedAt = null,
            ),
            businessName = "Demo Cafe",
            distanceMiles = 1.2,
            isSaved = true,
            isBusinessVerified = true,
            actions = DiscoveryCardActions({}, {}, {}, {}, {}),
            modifier = Modifier.width(240.dp),
        )
    }
}
