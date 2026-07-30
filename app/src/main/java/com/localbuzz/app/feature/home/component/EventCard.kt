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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.feature.home.format.DistanceFormatter
import com.localbuzz.app.feature.home.format.EventCostFormatter
import com.localbuzz.app.feature.home.format.HomeDateTimeFormatter
import com.localbuzz.app.feature.trips.discovery.discoveryAccent
import com.localbuzz.app.feature.trips.discovery.discoveryIcon
import java.time.Instant
import java.time.ZoneId

/**
 * Reusable Event card (`APP_SPEC.md` §"Reusable Event card") — every field,
 * state, and action the spec lists. Used both in Home's horizontal rails
 * (fixed `width`) and in a full-width "See all" list (`fillMaxWidth`); the
 * caller controls layout via [modifier].
 */
@Composable
fun EventCard(
    event: Event,
    distanceMiles: Double,
    isSaved: Boolean,
    actions: DiscoveryCardActions,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val isCancelled = event.status == EventStatus.CANCELLED
    val isExpired = event.status == EventStatus.EXPIRED
    val isVerified = event.verificationStatus in VERIFIED_EVENT_STATUSES
    val sourceLabel = event.sourceType.toSourceLabel()
    val costLabel = EventCostFormatter.format(event.cost)
    val distanceLabel = DistanceFormatter.format(distanceMiles)
    val (month, day) = HomeDateTimeFormatter.dateBadge(event.startAt, zone)

    val accessibilityDescription = buildString {
        append(event.title)
        append(", ").append(event.category.toDisplayLabel())
        append(", ").append(HomeDateTimeFormatter.startDateTime(event.startAt, zone))
        append(", ").append(distanceLabel)
        append(", ").append(costLabel)
        if (event.sponsored) append(", Sponsored")
        if (isVerified) append(", Verified")
        if (isCancelled) append(", Cancelled")
        if (isExpired) append(", Expired")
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
                AsyncImageCard(
                    contentDescription = event.title,
                    imageUrl = event.imageUrl,
                    placeholderIcon = event.category.discoveryIcon(),
                    accent = event.category.discoveryAccent(),
                )
                DateBadge(
                    month = month,
                    day = day,
                    modifier = Modifier.align(Alignment.TopStart).padding(LocalBuzzDimens.space8),
                )
                if (event.sponsored) {
                    SponsoredLabel(modifier = Modifier.align(Alignment.TopEnd).padding(LocalBuzzDimens.space8))
                }
            }
            Column(modifier = Modifier.padding(LocalBuzzDimens.space12)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SaveIconButton(isSaved = isSaved, onToggle = actions.onToggleSave, itemLabel = "event")
                    CardOverflowMenu(onShare = actions.onShare, onDirections = actions.onDirections, onReport = actions.onReport)
                }
                if (!event.organizerName.isNullOrBlank()) {
                    Text(
                        text = event.organizerName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = event.category.toDisplayLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(text = HomeDateTimeFormatter.startDateTime(event.startAt, zone), style = MaterialTheme.typography.bodySmall)
                if (!event.venueName.isNullOrBlank()) {
                    Text(text = event.venueName, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = distanceLabel, style = MaterialTheme.typography.bodySmall)
                    Text(text = "•", style = MaterialTheme.typography.bodySmall)
                    Text(text = costLabel, style = MaterialTheme.typography.bodySmall)
                }
                if (isCancelled || isExpired || isVerified || sourceLabel != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = LocalBuzzDimens.space4),
                    ) {
                        when {
                            isCancelled -> StatusLabel("Cancelled")
                            isExpired -> StatusLabel("Expired")
                        }
                        if (isVerified) VerifiedBadge()
                        if (sourceLabel != null) {
                            Text(
                                text = sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EventCardPreview() {
    LocalBuzzTheme {
        EventCard(
            event = Event(
                id = "sample-event", schemaVersion = 1, ownerUid = "owner", businessId = "biz",
                organizerName = "Demo Cafe", title = "Sample Food Truck Friday (Demo)",
                normalizedTitle = "sample food truck friday demo", description = null,
                category = com.localbuzz.app.domain.model.EventCategory.FOOD, imageUrl = null,
                venueName = "Demo Park", address = null, geo = null, geohash = null,
                city = "Denver", state = "CO", country = "US", timezone = "America/Denver",
                startAt = Instant.now(), endAt = null, recurrence = null,
                cost = com.localbuzz.app.domain.model.Cost(com.localbuzz.app.domain.model.CostType.FREE),
                ticketUrl = null, familyFriendly = true, ageRestriction = null, capacity = null,
                sourceType = com.localbuzz.app.domain.model.SourceType.BUSINESS, sourceUrl = null,
                sourceName = null, sourceRetrievedAt = null, sourceConfidence = null,
                verificationStatus = com.localbuzz.app.domain.model.EventVerificationStatus.BUSINESS_VERIFIED,
                status = EventStatus.PUBLISHED, sponsored = false, popularityScore = 0.0,
                createdAt = null, updatedAt = null, publishedAt = null, cancelledAt = null,
            ),
            distanceMiles = 2.3,
            isSaved = false,
            actions = DiscoveryCardActions({}, {}, {}, {}, {}),
            modifier = Modifier.width(240.dp),
        )
    }
}
