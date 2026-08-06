package com.localbuzz.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.SectionHeader
import com.localbuzz.app.core.designsystem.component.SkeletonCard
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.feature.home.component.FeedItemCallbacks
import com.localbuzz.app.feature.home.component.FeedItemCard
import com.localbuzz.app.feature.home.component.HomeLocationSheetContent
import com.localbuzz.app.feature.home.component.ReportDialog
import com.localbuzz.app.feature.home.format.HomeShareTextBuilder
import com.localbuzz.app.feature.home.model.FeedItem
import com.localbuzz.app.feature.home.model.HomeCategoryChip
import com.localbuzz.app.feature.home.model.HomeOfflineState
import com.localbuzz.app.feature.home.model.SectionUiState
import java.time.Instant
import java.time.ZoneId

@Composable
fun HomeRoute(
    onOpenEvent: (String, String) -> Unit,
    onOpenSpecial: (String, String) -> Unit,
    onOpenBusiness: (String, String) -> Unit,
    onOpenNotifications: () -> Unit,
    onExplore: () -> Unit,
    onSeeAll: (HomeSection) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val zone = remember(uiState.activeTimezoneId) {
        runCatching { ZoneId.of(uiState.activeTimezoneId) }.getOrDefault(ZoneId.systemDefault())
    }

    val callbacks = remember(viewModel, context, zone) {
        FeedItemCallbacks(
            onOpen = { item ->
                when (item) {
                    is FeedItem.EventItem -> {
                        viewModel.onAction(HomeUiAction.OpenEvent(item.event.id))
                        onOpenEvent(item.event.id, item.event.title)
                    }
                    is FeedItem.SpecialItem -> {
                        viewModel.onAction(HomeUiAction.OpenSpecial(item.special.id))
                        onOpenSpecial(item.special.id, item.special.title)
                    }
                    is FeedItem.BusinessItem -> {
                        viewModel.onAction(HomeUiAction.OpenBusiness(item.business.id))
                        onOpenBusiness(item.business.id, item.business.name)
                    }
                }
            },
            onToggleSave = { item ->
                val (type, id) = item.savedEntity()
                val isSaved = item.feedItemId in viewModel.uiState.value.savedItemIds
                viewModel.onAction(if (isSaved) HomeUiAction.UnsaveItem(type, id) else HomeUiAction.SaveItem(type, id))
            },
            onShare = { item ->
                val (type, id) = item.savedEntity()
                viewModel.onAction(HomeUiAction.ShareItem(type, id))
                ExternalIntents.launchShare(context, item.shareText(zone))
            },
            onDirections = { item ->
                val (type, id) = item.savedEntity()
                viewModel.onAction(HomeUiAction.OpenDirections(type, id))
                val (geo, address) = item.geoAndAddress()
                ExternalIntents.launchDirections(context, geo, address, item.displayLabel())
            },
            onReport = { item ->
                val (type, id) = item.reportEntity()
                viewModel.onAction(HomeUiAction.OpenReportSheet(type, id))
            },
            onCallBusiness = { item -> item.business.phone?.let { ExternalIntents.launchCall(context, it) } },
            onOpenWebsite = { item -> item.business.websiteUrl?.let { ExternalIntents.launchWebsite(context, it) } },
            // TODO(BUSINESS_DISCOVERY.md §6): navigate to
            // `RegisterBusinessScreen(prefillBusinessId = item.business.id)`
            // once `BusinessManagementGraph` is wired into `MainScreen.kt`'s
            // root `NavHost` -- a pre-existing gap independent of this
            // feature (`BusinessManagementGraph.kt`'s own doc comment). The
            // "Claim this business" CTA renders and is wired down to this
            // callback already; only the final navigation target is
            // outstanding.
            onClaimBusiness = {},
        )
    }

    HomeScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        callbacks = callbacks,
        zone = zone,
        onOpenNotifications = onOpenNotifications,
        onExplore = onExplore,
        onSeeAll = onSeeAll,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeUiAction) -> Unit,
    callbacks: FeedItemCallbacks,
    zone: ZoneId,
    onOpenNotifications: () -> Unit,
    onExplore: () -> Unit,
    onSeeAll: (HomeSection) -> Unit,
) {
    val now = Instant.now()

    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = "LocalBuzz",
                locationSubtitle = uiState.activeLocation?.label ?: "Location not set",
                onLocationClick = { onAction(HomeUiAction.OpenLocationSelector) },
                actions = {
                    IconButton(
                        onClick = {
                            onAction(HomeUiAction.OpenNotifications)
                            onOpenNotifications()
                        },
                    ) {
                        Icon(imageVector = Icons.Filled.Notifications, contentDescription = "Notifications")
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onAction(HomeUiAction.Refresh) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (uiState.activeLocation == null && !uiState.isInitialLoading) {
                EmptyState(
                    title = "Choose a location",
                    description = "Set a location to see events, specials, and businesses near you.",
                    primaryActionLabel = "Use Current Location",
                    onPrimaryAction = { onAction(HomeUiAction.OpenLocationSelector) },
                    secondaryActionLabel = "Search City or ZIP",
                    onSecondaryAction = { onAction(HomeUiAction.OpenLocationSelector) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(LocalBuzzDimens.space16),
                )
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
                    contentPadding = PaddingValues(vertical = LocalBuzzDimens.space16),
                ) {
                    item {
                        LocationRadiusRow(uiState = uiState, onAction = onAction)
                    }
                    if (uiState.offlineState != HomeOfflineState.ONLINE_FRESH) {
                        item {
                            OfflineBanner(message = offlineBannerText(uiState.offlineState, uiState.lastSuccessfulRefresh))
                        }
                    }
                    item {
                        FilterChipRow(
                            options = HomeCategoryChip.entries.map { FilterChipOption(it.id, it.displayName) },
                            selectedIds = setOf(uiState.selectedCategory.id),
                            onToggle = { option ->
                                onAction(HomeUiAction.SelectCategory(HomeCategoryChip.fromId(option.id)))
                            },
                        )
                    }

                    feedSection(
                        title = "Recommended near you",
                        sectionState = uiState.recommended,
                        emptyTitle = "Nothing to recommend yet",
                        emptyDescription = "Try increasing your radius or exploring another city.",
                        onRadiusAction = { onAction(HomeUiAction.OpenLocationSelector) },
                        onExploreAction = onExplore,
                        onSeeAll = { onSeeAll(HomeSection.RECOMMENDED) },
                        onRetry = { onAction(HomeUiAction.RetrySection(HomeSection.RECOMMENDED)) },
                        savedItemIds = uiState.savedItemIds,
                        zone = zone,
                        now = now,
                        callbacks = callbacks,
                    )

                    if (!uiState.hidesTodaySection) {
                        feedSection(
                            title = "Happening today",
                            sectionState = uiState.today,
                            emptyTitle = "Nothing scheduled nearby yet",
                            emptyDescription = "Check back soon, increase your radius, or explore another city.",
                            onRadiusAction = { onAction(HomeUiAction.OpenLocationSelector) },
                            onExploreAction = onExplore,
                            onSeeAll = { onSeeAll(HomeSection.TODAY) },
                            onRetry = { onAction(HomeUiAction.RetrySection(HomeSection.TODAY)) },
                            savedItemIds = uiState.savedItemIds,
                            zone = zone,
                            now = now,
                            callbacks = callbacks,
                        )
                    }

                    if (!uiState.hidesWeekendSection) {
                        feedSection(
                            title = "This weekend",
                            sectionState = uiState.weekend,
                            emptyTitle = "Nothing planned this weekend yet",
                            emptyDescription = "Check back soon, increase your radius, or explore another city.",
                            onRadiusAction = { onAction(HomeUiAction.OpenLocationSelector) },
                            onExploreAction = onExplore,
                            onSeeAll = { onSeeAll(HomeSection.WEEKEND) },
                            onRetry = { onAction(HomeUiAction.RetrySection(HomeSection.WEEKEND)) },
                            savedItemIds = uiState.savedItemIds,
                            zone = zone,
                            now = now,
                            callbacks = callbacks,
                        )
                    }

                    if (!uiState.hidesSpecialsSection) {
                        feedSection(
                            title = "Nearby specials",
                            sectionState = uiState.specials,
                            emptyTitle = "No active specials found",
                            emptyDescription = "Browse local businesses to see what's available.",
                            onRadiusAction = null,
                            onExploreAction = onExplore,
                            exploreLabel = "Browse local businesses",
                            onSeeAll = { onSeeAll(HomeSection.SPECIALS) },
                            onRetry = { onAction(HomeUiAction.RetrySection(HomeSection.SPECIALS)) },
                            savedItemIds = uiState.savedItemIds,
                            zone = zone,
                            now = now,
                            callbacks = callbacks,
                        )
                    }

                    if (!uiState.hidesNewBusinessesSection) {
                        feedSection(
                            title = "New local businesses",
                            sectionState = uiState.newBusinesses,
                            emptyTitle = "No businesses found in this area",
                            emptyDescription = "Try increasing your radius.",
                            onRadiusAction = { onAction(HomeUiAction.OpenLocationSelector) },
                            onExploreAction = null,
                            onSeeAll = { onSeeAll(HomeSection.NEW_BUSINESSES) },
                            onRetry = { onAction(HomeUiAction.RetrySection(HomeSection.NEW_BUSINESSES)) },
                            savedItemIds = uiState.savedItemIds,
                            zone = zone,
                            now = now,
                            callbacks = callbacks,
                        )
                    }

                    if (uiState.lastSuccessfulRefresh != null) {
                        item {
                            Text(
                                text = "Last updated ${formatLastRefresh(uiState.lastSuccessfulRefresh, zone)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isLocationSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { onAction(HomeUiAction.DismissLocationSelector) },
            sheetState = rememberModalBottomSheetState(),
        ) {
            HomeLocationSheetContent(uiState = uiState, onAction = onAction)
        }
    }

    uiState.reportSheet?.let { reportSheet ->
        ReportDialog(state = reportSheet, onAction = onAction, onDismiss = { onAction(HomeUiAction.DismissReportSheet) })
    }
}

@Composable
private fun LocationRadiusRow(uiState: HomeUiState, onAction: (HomeUiAction) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalBuzzDimens.space16),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = uiState.activeLocation?.sourceDescription ?: "Location not configured",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (uiState.activeLocation != null) {
                Text(text = "Within ${uiState.activeRadiusMiles} miles", style = MaterialTheme.typography.bodySmall)
            }
        }
        TextButton(onClick = { onAction(HomeUiAction.OpenLocationSelector) }) { Text("Change") }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.feedSection(
    title: String,
    sectionState: SectionUiState<FeedItem>,
    emptyTitle: String,
    emptyDescription: String,
    onRadiusAction: (() -> Unit)?,
    onExploreAction: (() -> Unit)?,
    exploreLabel: String = "Explore another city",
    onSeeAll: () -> Unit,
    onRetry: () -> Unit,
    savedItemIds: Set<String>,
    zone: ZoneId,
    now: Instant,
    callbacks: FeedItemCallbacks,
) {
    item {
        SectionHeader(title = title, seeAllLabel = "See all", onSeeAllClick = onSeeAll)
    }
    when (sectionState) {
        SectionUiState.Loading -> item { SkeletonCardRow() }
        is SectionUiState.Error -> item {
            ErrorState(
                message = sectionState.error.toHomeErrorMessage(),
                onRetry = onRetry,
                debugDetails = sectionState.error.debugDetailsOrNull(),
                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
            )
        }
        SectionUiState.Empty -> item {
            EmptyState(
                title = emptyTitle,
                description = emptyDescription,
                primaryActionLabel = onRadiusAction?.let { "Increase radius" } ?: onExploreAction?.let { exploreLabel },
                onPrimaryAction = onRadiusAction ?: onExploreAction,
                secondaryActionLabel = if (onRadiusAction != null) onExploreAction?.let { exploreLabel } else null,
                onSecondaryAction = if (onRadiusAction != null) onExploreAction else null,
                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
            )
        }
        is SectionUiState.Content -> item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                contentPadding = PaddingValues(horizontal = LocalBuzzDimens.space16),
            ) {
                items(sectionState.items, key = { it.feedItemId }) { feedItem ->
                    FeedItemCard(
                        item = feedItem,
                        isSaved = feedItem.feedItemId in savedItemIds,
                        zone = zone,
                        now = now,
                        callbacks = callbacks,
                        modifier = Modifier.width(240.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SkeletonCardRow() {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        contentPadding = PaddingValues(horizontal = LocalBuzzDimens.space16),
    ) {
        items(2) { SkeletonCard() }
    }
}

private fun offlineBannerText(state: HomeOfflineState, lastRefresh: Instant?): String = when (state) {
    HomeOfflineState.OFFLINE_NO_CACHE -> "You're offline and we don't have saved results yet."
    HomeOfflineState.OFFLINE_CACHED -> if (lastRefresh != null) {
        "You're offline — showing saved results from ${formatLastRefresh(lastRefresh, ZoneId.systemDefault())}"
    } else {
        "You're offline — showing saved results."
    }
    HomeOfflineState.STALE -> "Showing results from ${lastRefresh?.let { formatLastRefresh(it, ZoneId.systemDefault()) } ?: "earlier"} — pull to refresh."
    HomeOfflineState.ONLINE_REFRESHING, HomeOfflineState.ONLINE_FRESH -> ""
}

private fun formatLastRefresh(instant: Instant, zone: ZoneId): String {
    val formatter = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)
    return instant.atZone(zone).format(formatter)
}

internal fun FeedItem.savedEntity(): Pair<SavedItemEntityType, String> = when (this) {
    is FeedItem.EventItem -> SavedItemEntityType.EVENT to event.id
    is FeedItem.SpecialItem -> SavedItemEntityType.SPECIAL to special.id
    is FeedItem.BusinessItem -> SavedItemEntityType.BUSINESS to business.id
}

internal fun FeedItem.reportEntity(): Pair<ReportEntityType, String> = when (this) {
    is FeedItem.EventItem -> ReportEntityType.EVENT to event.id
    is FeedItem.SpecialItem -> ReportEntityType.SPECIAL to special.id
    is FeedItem.BusinessItem -> ReportEntityType.BUSINESS to business.id
}

internal fun FeedItem.geoAndAddress(): Pair<GeoLocation?, Address?> = when (this) {
    is FeedItem.EventItem -> event.geo to event.address
    is FeedItem.SpecialItem -> special.geo to special.address
    is FeedItem.BusinessItem -> business.geo to business.address
}

internal fun FeedItem.displayLabel(): String = when (this) {
    is FeedItem.EventItem -> event.title
    is FeedItem.SpecialItem -> special.title
    is FeedItem.BusinessItem -> business.name
}

internal fun FeedItem.shareText(zone: ZoneId): String = when (this) {
    is FeedItem.EventItem -> HomeShareTextBuilder.forEvent(event, zone)
    is FeedItem.SpecialItem -> HomeShareTextBuilder.forSpecial(special, businessName, zone)
    is FeedItem.BusinessItem -> HomeShareTextBuilder.forBusiness(business)
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    LocalBuzzTheme {
        HomeScreen(
            uiState = HomeUiState(isInitialLoading = false),
            onAction = {},
            callbacks = FeedItemCallbacks({}, {}, {}, {}, {}, {}, {}),
            zone = ZoneId.systemDefault(),
            onOpenNotifications = {},
            onExplore = {},
            onSeeAll = {},
        )
    }
}
