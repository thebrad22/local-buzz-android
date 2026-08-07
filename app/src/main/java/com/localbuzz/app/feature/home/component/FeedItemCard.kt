package com.localbuzz.app.feature.home.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.localbuzz.app.feature.home.format.BusinessHoursCalculator
import com.localbuzz.app.feature.home.model.FeedItem
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Every action a card in a Home feed section can trigger, grouped so
 * `HomeScreen` builds this bag once instead of threading 7 lambdas through
 * every call site. */
data class FeedItemCallbacks(
    val onOpen: (FeedItem) -> Unit,
    val onToggleSave: (FeedItem) -> Unit,
    val onShare: (FeedItem) -> Unit,
    val onDirections: (FeedItem) -> Unit,
    val onReport: (FeedItem) -> Unit,
    val onCallBusiness: (FeedItem.BusinessItem) -> Unit,
    val onOpenWebsite: (FeedItem.BusinessItem) -> Unit,
    /** Only ever invoked for an [com.localbuzz.app.domain.model.BusinessStatus.UNCLAIMED]
     * business (`BusinessCard` only renders the CTA that triggers this in
     * that case) — walks the user into `RegisterBusinessScreen(prefillBusinessId
     * = item.business.id)` (`BUSINESS_DISCOVERY.md`). Defaults to a no-op so
     * every existing call site keeps compiling unchanged. */
    val onClaimBusiness: (FeedItem.BusinessItem) -> Unit = {},
)

/** Dispatches a [FeedItem] to the matching reusable card — the one place
 * Home's mixed sections (Recommended, and every "See all" list) need to
 * branch on the sealed type. */
@Composable
fun FeedItemCard(
    item: FeedItem,
    isSaved: Boolean,
    zone: ZoneId,
    now: Instant,
    callbacks: FeedItemCallbacks,
    modifier: Modifier = Modifier,
) {
    when (item) {
        is FeedItem.EventItem -> EventCard(
            event = item.event,
            distanceMiles = item.distanceMiles,
            isSaved = isSaved,
            actions = DiscoveryCardActions(
                onOpen = { callbacks.onOpen(item) },
                onToggleSave = { callbacks.onToggleSave(item) },
                onShare = { callbacks.onShare(item) },
                onDirections = { callbacks.onDirections(item) },
                onReport = { callbacks.onReport(item) },
            ),
            modifier = modifier,
            zone = zone,
        )
        is FeedItem.SpecialItem -> SpecialCard(
            special = item.special,
            businessName = item.businessName,
            distanceMiles = item.distanceMiles,
            isSaved = isSaved,
            isBusinessVerified = item.isBusinessVerified,
            actions = DiscoveryCardActions(
                onOpen = { callbacks.onOpen(item) },
                onToggleSave = { callbacks.onToggleSave(item) },
                onShare = { callbacks.onShare(item) },
                onDirections = { callbacks.onDirections(item) },
                onReport = { callbacks.onReport(item) },
            ),
            modifier = modifier,
            now = now,
            zone = zone,
        )
        is FeedItem.BusinessItem -> {
            val openState = remember(item.business.hours, now, zone) {
                BusinessHoursCalculator.currentState(item.business.hours, Clock.fixed(now, zone))
            }
            val isNew = remember(item.business.createdAt, now) {
                item.business.createdAt?.let { Duration.between(it, now).toDays() <= NEW_BUSINESS_WINDOW_DAYS } ?: false
            }
            BusinessCard(
                business = item.business,
                distanceMiles = item.distanceMiles,
                isSaved = isSaved,
                isNew = isNew,
                // Active event/special counts aren't computed this chunk --
                // doing so would require an extra per-business query per
                // card; documented as a known limitation (HOME_FEED.md).
                activeEventsCount = null,
                activeSpecialsCount = null,
                openState = openState,
                actions = BusinessCardActions(
                    onOpen = { callbacks.onOpen(item) },
                    onToggleSave = { callbacks.onToggleSave(item) },
                    onShare = { callbacks.onShare(item) },
                    onDirections = { callbacks.onDirections(item) },
                    onCall = item.business.phone?.takeIf { it.isNotBlank() }?.let { { callbacks.onCallBusiness(item) } },
                    onWebsite = item.business.websiteUrl?.takeIf { it.isNotBlank() }?.let { { callbacks.onOpenWebsite(item) } },
                    onReport = { callbacks.onReport(item) },
                    onClaim = if (item.business.status == com.localbuzz.app.domain.model.BusinessStatus.UNCLAIMED) {
                        { callbacks.onClaimBusiness(item) }
                    } else {
                        null
                    },
                ),
                modifier = modifier,
            )
        }
    }
}

private const val NEW_BUSINESS_WINDOW_DAYS = 60L
