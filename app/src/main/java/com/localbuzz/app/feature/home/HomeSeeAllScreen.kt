package com.localbuzz.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.feature.home.component.FeedItemCallbacks
import com.localbuzz.app.feature.home.component.FeedItemCard
import com.localbuzz.app.feature.home.model.FeedItem
import com.localbuzz.app.feature.home.model.SectionUiState
import java.time.Instant
import java.time.ZoneId

private fun HomeSection.title(): String = when (this) {
    HomeSection.RECOMMENDED -> "Recommended near you"
    HomeSection.TODAY -> "Happening today"
    HomeSection.WEEKEND -> "This weekend"
    HomeSection.SPECIALS -> "Nearby specials"
    HomeSection.NEW_BUSINESSES -> "New local businesses"
}

/**
 * A full-width "See all" list for one Home section — reuses the *same*
 * [HomeViewModel] instance the Home screen already loaded (scoped to the
 * `MainRoutes.Home` back-stack entry by the caller), so this never re-runs
 * the geo query; it just reveals more of the already-fetched, already-
 * ranked batch via [HomeUiAction.LoadMore] (`HOME_FEED.md`'s pagination
 * strategy).
 */
@Composable
fun HomeSeeAllRoute(
    section: HomeSection,
    viewModel: HomeViewModel,
    onOpenEvent: (String, String) -> Unit,
    onOpenSpecial: (String, String) -> Unit,
    onOpenBusiness: (String, String) -> Unit,
    onNavigateBack: () -> Unit,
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
        )
    }

    val sectionState: SectionUiState<FeedItem> = when (section) {
        HomeSection.RECOMMENDED -> uiState.recommended
        HomeSection.TODAY -> uiState.today
        HomeSection.WEEKEND -> uiState.weekend
        HomeSection.SPECIALS -> uiState.specials
        HomeSection.NEW_BUSINESSES -> uiState.newBusinesses
    }
    val now = Instant.now()

    Scaffold(topBar = { LocalBuzzTopBar(title = section.title(), onNavigateBack = onNavigateBack) }) { padding ->
        when (sectionState) {
            SectionUiState.Loading -> LoadingScreen(modifier = Modifier.padding(padding))
            is SectionUiState.Error -> ErrorState(
                message = sectionState.error.toHomeErrorMessage(),
                onRetry = { viewModel.onAction(HomeUiAction.RetrySection(section)) },
                debugDetails = sectionState.error.debugDetailsOrNull(),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(LocalBuzzDimens.space16),
            )
            SectionUiState.Empty -> EmptyState(
                title = "Nothing here yet",
                description = "Try increasing your radius or changing your location.",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(LocalBuzzDimens.space16),
            )
            is SectionUiState.Content -> LazyColumn(
                modifier = Modifier.padding(padding),
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                contentPadding = PaddingValues(LocalBuzzDimens.space16),
            ) {
                items(sectionState.items, key = { it.feedItemId }) { feedItem ->
                    FeedItemCard(
                        item = feedItem,
                        isSaved = feedItem.feedItemId in uiState.savedItemIds,
                        zone = zone,
                        now = now,
                        callbacks = callbacks,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (sectionState.hasMore) {
                    item(key = "load_more_footer") {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(onClick = { viewModel.onAction(HomeUiAction.LoadMore(section)) }) {
                                Text("Load more")
                            }
                        }
                    }
                } else {
                    item(key = "end_of_results") {
                        Text(
                            text = "That's everything nearby — try increasing your radius to see more.",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(LocalBuzzDimens.space16),
                        )
                    }
                }
            }
        }
    }
}

