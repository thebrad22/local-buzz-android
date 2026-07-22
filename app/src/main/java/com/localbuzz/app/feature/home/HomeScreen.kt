package com.localbuzz.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.SectionHeader
import com.localbuzz.app.core.designsystem.component.SkeletonCard
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.core.model.Category

@Composable
fun HomeRoute(
    onSeeAllCategory: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(uiState = uiState, onAction = viewModel::onAction, onSeeAll = onSeeAllCategory)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeUiAction) -> Unit,
    onSeeAll: () -> Unit,
) {
    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = "LocalBuzz",
                locationSubtitle = uiState.locationLabel,
                onLocationClick = { /* Location selector sheet arrives with the location chunk. */ },
                actions = {
                    IconButton(onClick = { /* Notifications feed arrives in a later chunk. */ }) {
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
            androidx.compose.foundation.lazy.LazyColumn(
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = LocalBuzzDimens.space16),
            ) {
                item {
                    FilterChipRow(
                        options = Category.entries.map { FilterChipOption(it.name, it.displayName) },
                        selectedIds = uiState.selectedCategories.map { it.name }.toSet(),
                        onToggle = { option ->
                            Category.entries.firstOrNull { it.name == option.id }?.let {
                                onAction(HomeUiAction.CategoryToggled(it))
                            }
                        },
                    )
                }
                item {
                    SectionHeader(
                        title = "Recommended near you",
                        seeAllLabel = "See all",
                        onSeeAllClick = onSeeAll,
                    )
                }
                item { SkeletonCardRow() }
                item {
                    SectionHeader(title = "Happening today")
                }
                item {
                    EmptyState(
                        title = "Nothing scheduled for today yet",
                        description = "Real event data arrives in a later chunk. Check back soon or " +
                            "explore another city.",
                        modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
                        primaryActionLabel = "Explore another city",
                        onPrimaryAction = onSeeAll,
                    )
                }
                item {
                    SectionHeader(title = "Nearby specials", seeAllLabel = "See all", onSeeAllClick = onSeeAll)
                }
                item { SkeletonCardRow() }
            }
        }
    }
}

@Composable
private fun SkeletonCardRow() {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = LocalBuzzDimens.space16),
    ) {
        items(2) { SkeletonCard() }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    LocalBuzzTheme {
        HomeScreen(uiState = HomeUiState(), onAction = {}, onSeeAll = {})
    }
}
