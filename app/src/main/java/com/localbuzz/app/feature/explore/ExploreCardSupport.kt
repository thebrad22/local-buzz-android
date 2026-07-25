package com.localbuzz.app.feature.explore

import android.content.Context
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.usecase.explore.ExploreMapMarker
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.feature.home.format.HomeShareTextBuilder
import com.localbuzz.app.feature.home.model.FeedItem
import com.localbuzz.app.feature.home.component.FeedItemCallbacks
import java.time.ZoneId

/** Shared by every screen that renders a [FeedItem] list (landing's Trending
 * rail, Results list mode, Map mode's selected-result card) so save/share/
 * directions/report/call/website wiring is written exactly once. Mirrors
 * `HomeViewModel`'s documented split: the ViewModel only logs analytics for
 * share/directions, the Composable (which has a real [Context]) performs the
 * actual `Intent`. */
fun buildExploreFeedItemCallbacks(
    context: Context,
    savedItemIds: Set<String>,
    zone: ZoneId,
    onAction: (ExploreUiAction) -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenReport: (entityType: String, entityId: String) -> Unit,
): FeedItemCallbacks = FeedItemCallbacks(
    onOpen = { item ->
        when (item) {
            is FeedItem.EventItem -> onOpenEvent(item.event.id)
            is FeedItem.SpecialItem -> onOpenSpecial(item.special.id)
            is FeedItem.BusinessItem -> onOpenBusiness(item.business.id)
        }
    },
    onToggleSave = { item ->
        val (type, id) = item.entityTypeAndId()
        val savedId = FirestorePaths.savedItemId(type.value, id)
        onAction(if (savedId in savedItemIds) ExploreUiAction.UnsaveItem(type, id) else ExploreUiAction.SaveItem(type, id))
    },
    onShare = { item ->
        val text = when (item) {
            is FeedItem.EventItem -> HomeShareTextBuilder.forEvent(item.event, zone)
            is FeedItem.SpecialItem -> HomeShareTextBuilder.forSpecial(item.special, item.businessName, zone)
            is FeedItem.BusinessItem -> HomeShareTextBuilder.forBusiness(item.business)
        }
        ExternalIntents.launchShare(context, text)
        onAction(ExploreUiAction.ShareItem(item.entityTypeAndId().first))
    },
    onDirections = { item ->
        val (geo, address, label) = when (item) {
            is FeedItem.EventItem -> Triple(item.event.geo, item.event.address, item.event.title)
            is FeedItem.SpecialItem -> Triple(item.special.geo, item.special.address, item.special.title)
            is FeedItem.BusinessItem -> Triple(item.business.geo, item.business.address, item.business.name)
        }
        ExternalIntents.launchDirections(context, geo, address, label)
        onAction(ExploreUiAction.OpenDirections(item.entityTypeAndId().first))
    },
    onReport = { item ->
        val (type, id) = item.entityTypeAndId()
        onOpenReport(type.toReportEntityType().value, id)
    },
    onCallBusiness = { item -> item.business.phone?.let { ExternalIntents.launchCall(context, it) } },
    onOpenWebsite = { item -> item.business.websiteUrl?.let { ExternalIntents.launchWebsite(context, it) } },
)

private fun FeedItem.entityTypeAndId(): Pair<SavedItemEntityType, String> = when (this) {
    is FeedItem.EventItem -> SavedItemEntityType.EVENT to event.id
    is FeedItem.SpecialItem -> SavedItemEntityType.SPECIAL to special.id
    is FeedItem.BusinessItem -> SavedItemEntityType.BUSINESS to business.id
}

fun FeedItem.isSaved(savedItemIds: Set<String>): Boolean {
    val (type, id) = entityTypeAndId()
    return FirestorePaths.savedItemId(type.value, id) in savedItemIds
}

private fun SavedItemEntityType.toReportEntityType(): ReportEntityType = when (this) {
    SavedItemEntityType.EVENT -> ReportEntityType.EVENT
    SavedItemEntityType.SPECIAL -> ReportEntityType.SPECIAL
    SavedItemEntityType.BUSINESS -> ReportEntityType.BUSINESS
    SavedItemEntityType.UNKNOWN -> ReportEntityType.UNKNOWN
}

/** Builds map markers from the same [FeedItem] list list mode renders --
 * never a separate query. Items with no coordinates (a label-only location)
 * are silently excluded from the map rather than plotted at (0, 0). */
fun List<FeedItem>.toMapMarkers(maxMarkers: Int = MAX_MAP_MARKERS): List<ExploreMapMarker> = mapNotNull { item ->
    val geo = when (item) {
        is FeedItem.EventItem -> item.event.geo
        is FeedItem.SpecialItem -> item.special.geo
        is FeedItem.BusinessItem -> item.business.geo
    } ?: return@mapNotNull null
    val (type, title, category) = when (item) {
        is FeedItem.EventItem -> Triple(ExploreResultType.EVENTS, item.event.title, item.event.category.value)
        is FeedItem.SpecialItem -> Triple(ExploreResultType.SPECIALS, item.special.title, null)
        is FeedItem.BusinessItem -> Triple(ExploreResultType.BUSINESSES, item.business.name, item.business.category)
    }
    ExploreMapMarker(id = item.feedItemId, position = geo, type = type, title = title, category = category)
}.take(maxMarkers)

const val MAX_MAP_MARKERS = 60
