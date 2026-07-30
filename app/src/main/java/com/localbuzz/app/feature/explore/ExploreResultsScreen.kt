package com.localbuzz.app.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.SkeletonCard
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.feature.home.component.FeedItemCard
import java.time.Instant
import java.time.ZoneId

@Composable
fun ExploreResultsRoute(
    onNavigateBack: () -> Unit,
    onNavigateToFilters: () -> Unit,
    onNavigateToMap: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenReport: (String, String) -> Unit,
    onDiscoverBusinesses: () -> Unit,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreResultsScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onNavigateToFilters = onNavigateToFilters,
        onNavigateToMap = onNavigateToMap,
        onOpenEvent = onOpenEvent,
        onOpenSpecial = onOpenSpecial,
        onOpenBusiness = onOpenBusiness,
        onOpenReport = onOpenReport,
        onDiscoverBusinesses = onDiscoverBusinesses,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreResultsScreen(
    uiState: ExploreUiState,
    onAction: (ExploreUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToFilters: () -> Unit,
    onNavigateToMap: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenReport: (String, String) -> Unit,
    onDiscoverBusinesses: () -> Unit,
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = if (uiState.searchQuery.isBlank()) {
                    stringResource(R.string.explore_results_title_default)
                } else {
                    stringResource(R.string.explore_results_title_query, uiState.searchQuery)
                },
                locationSubtitle = uiState.activeLocation?.label,
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onNavigateToMap) {
                        Icon(imageVector = Icons.Filled.Map, contentDescription = stringResource(R.string.explore_map_view_content_description))
                    }
                    Box {
                        IconButton(onClick = { onAction(ExploreUiAction.SortMenuOpened) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.explore_sort_content_description, uiState.sort.label),
                            )
                        }
                        DropdownMenu(
                            expanded = uiState.isSortMenuOpen,
                            onDismissRequest = { onAction(ExploreUiAction.SortMenuDismissed) },
                        ) {
                            uiState.availableSortOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = { onAction(ExploreUiAction.SortSelected(option)) },
                                )
                            }
                        }
                    }
                    BadgedBox(
                        badge = { if (uiState.filters.activeCount > 0) Badge { Text("${uiState.filters.activeCount}") } },
                    ) {
                        IconButton(onClick = onNavigateToFilters) {
                            Icon(imageVector = Icons.Filled.FilterList, contentDescription = stringResource(R.string.explore_filters_content_description))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (uiState.offlineState == ExploreOfflineState.OFFLINE_CACHED) {
                OfflineBanner(stringResource(R.string.explore_offline_cached))
            }
            val status = uiState.resultsStatus
            when (status) {
                ExploreResultsStatus.InitialLoading -> Column(
                    modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    repeat(4) { SkeletonCard() }
                }
                is ExploreResultsStatus.Error -> ErrorState(
                    message = status.message,
                    onRetry = { onAction(ExploreUiAction.Retry) },
                    modifier = Modifier.fillMaxSize(),
                )
                ExploreResultsStatus.Empty -> Column(
                    modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
                ) {
                    EmptyState(
                        title = stringResource(R.string.explore_no_results_title),
                        description = stringResource(R.string.explore_no_results_description),
                        primaryActionLabel = stringResource(R.string.explore_clear_filters_action),
                        onPrimaryAction = { onAction(ExploreUiAction.FiltersCleared) },
                    )
                    ExploreDiscoverBusinessesPrompt(onClick = onDiscoverBusinesses)
                }
                is ExploreResultsStatus.Content -> {
                    Text(
                        text = pluralStringResource(
                            R.plurals.explore_result_count,
                            status.items.size,
                            status.items.size,
                            uiState.activeLocation?.label ?: "you",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                    )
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
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                    ) {
                        items(status.items, key = { it.feedItemId }) { item ->
                            FeedItemCard(
                                item = item,
                                isSaved = item.isSaved(uiState.savedItemIds),
                                zone = ZoneId.of(uiState.activeTimezoneId),
                                now = Instant.now(),
                                callbacks = callbacks,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (status.hasMore) {
                            item(key = "pagination_footer") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16),
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    if (status.isLoadingMore) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    } else {
                                        TextButton(onClick = { onAction(ExploreUiAction.LoadMore) }) {
                                            Text(stringResource(R.string.explore_load_more))
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "discover_businesses_prompt") {
                            ExploreDiscoverBusinessesPrompt(
                                onClick = onDiscoverBusinesses,
                                modifier = Modifier.padding(top = LocalBuzzDimens.space8),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun ExploreResultsScreenPreview() {
    LocalBuzzTheme {
        ExploreResultsScreen(
            uiState = ExploreUiState(),
            onAction = {},
            onNavigateBack = {},
            onNavigateToFilters = {},
            onNavigateToMap = {},
            onOpenEvent = {},
            onOpenSpecial = {},
            onOpenBusiness = {},
            onOpenReport = { _, _ -> },
            onDiscoverBusinesses = {},
        )
    }
}
