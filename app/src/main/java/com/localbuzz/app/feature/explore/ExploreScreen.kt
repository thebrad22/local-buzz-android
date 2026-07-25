package com.localbuzz.app.feature.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.SectionHeader
import com.localbuzz.app.core.designsystem.component.SkeletonCard
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.usecase.explore.RecentSearchEntry
import com.localbuzz.app.feature.home.component.FeedItemCard
import java.time.Instant
import java.time.ZoneId

@Composable
fun ExploreRoute(
    onNavigateToResults: () -> Unit,
    onNavigateToDestination: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenReport: (String, String) -> Unit,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateToResults = onNavigateToResults,
        onNavigateToDestination = onNavigateToDestination,
        onOpenEvent = onOpenEvent,
        onOpenSpecial = onOpenSpecial,
        onOpenBusiness = onOpenBusiness,
        onOpenReport = onOpenReport,
    )
}

@Composable
private fun ExploreScreen(
    uiState: ExploreUiState,
    onAction: (ExploreUiAction) -> Unit,
    onNavigateToResults: () -> Unit,
    onNavigateToDestination: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenReport: (String, String) -> Unit,
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = stringResource(R.string.explore_title),
                locationSubtitle = uiState.activeLocation?.label ?: stringResource(R.string.explore_choose_location),
                onLocationClick = onNavigateToDestination,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space12),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space20),
        ) {
            LocalBuzzTextField(
                value = uiState.searchQuery,
                onValueChange = { onAction(ExploreUiAction.SearchQueryChanged(it)) },
                label = stringResource(R.string.explore_search_label),
                placeholder = stringResource(R.string.explore_search_placeholder),
                leadingIcon = Icons.Filled.Search,
                trailingIcon = if (uiState.searchQuery.isNotBlank()) Icons.Filled.Close else null,
                onTrailingIconClick = { onAction(ExploreUiAction.SearchQueryChanged("")) },
            )
            OutlinedButton(
                onClick = {
                    onAction(ExploreUiAction.SearchSubmitted(uiState.searchQuery))
                    onNavigateToResults()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.explore_search_action))
            }

            ShortcutRow(onAction = onAction, onNavigateToResults = onNavigateToResults)

            if (uiState.recentSearches.isNotEmpty()) {
                RecentSearchesSection(
                    recentSearches = uiState.recentSearches,
                    onSelect = {
                        onAction(ExploreUiAction.RecentSearchSelected(it))
                        onNavigateToResults()
                    },
                    onRemove = { onAction(ExploreUiAction.RecentSearchRemoved(it)) },
                    onClearAll = { onAction(ExploreUiAction.RecentSearchHistoryCleared) },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                SectionHeader(title = stringResource(R.string.explore_suggested_categories))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                ) {
                    EXPLORE_SUGGESTED_CATEGORIES.forEach { suggestion ->
                        AssistChip(
                            onClick = {
                                onAction(ExploreUiAction.CategorySuggestionSelected(suggestion.id))
                                onNavigateToResults()
                            },
                            label = { Text(suggestion.label) },
                        )
                    }
                }
            }

            when (uiState.offlineState) {
                ExploreOfflineState.OFFLINE_CACHED -> OfflineBanner(stringResource(R.string.explore_offline_cached))
                ExploreOfflineState.OFFLINE_NO_CACHE -> OfflineBanner(stringResource(R.string.explore_offline_no_cache))
                else -> Unit
            }

            Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                SectionHeader(title = stringResource(R.string.explore_trending_nearby))
                when {
                    uiState.isTrendingLoading -> LazyRow(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12)) {
                        items(3) { SkeletonCard() }
                    }
                    uiState.trendingNearby.isEmpty() -> Text(
                        text = stringResource(R.string.explore_trending_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    else -> {
                        val callbacks = buildExploreFeedItemCallbacks(
                            context = context,
                            savedItemIds = uiState.savedItemIds,
                            zone = ZoneId.of(uiState.activeTimezoneId),
                            onAction = onAction,
                            onOpenEvent = onOpenEvent,
                            onOpenSpecial = onOpenSpecial,
                            onOpenBusiness = onOpenBusiness,
                            onOpenReport = onOpenReport,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12)) {
                            items(uiState.trendingNearby, key = { it.feedItemId }) { item ->
                                FeedItemCard(
                                    item = item,
                                    isSaved = item.isSaved(uiState.savedItemIds),
                                    zone = ZoneId.of(uiState.activeTimezoneId),
                                    now = Instant.now(),
                                    callbacks = callbacks,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow(onAction: (ExploreUiAction) -> Unit, onNavigateToResults: () -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
    ) {
        ExploreShortcut.entries.forEach { shortcut ->
            AssistChip(
                onClick = {
                    onAction(ExploreUiAction.ShortcutSelected(shortcut))
                    onNavigateToResults()
                },
                label = { Text(stringResource(shortcut.labelRes)) },
            )
        }
    }
}

@Composable
private fun RecentSearchesSection(
    recentSearches: List<RecentSearchEntry>,
    onSelect: (RecentSearchEntry) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionHeader(title = stringResource(R.string.explore_recent_searches))
            TextButton(onClick = onClearAll) { Text(stringResource(R.string.explore_clear_recent_searches)) }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        ) {
            recentSearches.forEach { entry ->
                AssistChip(
                    onClick = { onSelect(entry) },
                    label = { Text(entry.searchText) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.explore_remove_recent_search, entry.searchText),
                            modifier = Modifier.clickable { onRemove(entry.id) },
                        )
                    },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ExploreScreenPreview() {
    LocalBuzzTheme {
        ExploreScreen(
            uiState = ExploreUiState(),
            onAction = {},
            onNavigateToResults = {},
            onNavigateToDestination = {},
            onOpenEvent = {},
            onOpenSpecial = {},
            onOpenBusiness = {},
            onOpenReport = { _, _ -> },
        )
    }
}
