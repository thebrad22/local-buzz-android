package com.localbuzz.app.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

private val quickFilters = listOf(
    FilterChipOption("today", "Today"),
    FilterChipOption("weekend", "This weekend"),
    FilterChipOption("free", "Free"),
    FilterChipOption("open_now", "Open now"),
)

@Composable
fun ExploreRoute(viewModel: ExploreViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreScreen(uiState = uiState, onAction = viewModel::onAction)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreScreen(
    uiState: ExploreUiState,
    onAction: (ExploreUiAction) -> Unit,
) {
    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = "Explore",
                onLocationClick = { /* Shared location sheet arrives with the location chunk. */ },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            LocalBuzzTextField(
                value = uiState.searchQuery,
                onValueChange = { onAction(ExploreUiAction.SearchQueryChanged(it)) },
                label = "Search",
                placeholder = "Events, businesses, categories…",
                leadingIcon = Icons.Filled.Search,
            )

            FilterChipRow(
                options = quickFilters,
                selectedIds = uiState.quickFilterIds,
                onToggle = { onAction(ExploreUiAction.QuickFilterToggled(it.id)) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SingleChoiceSegmentedButtonRow {
                    ResultsViewMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.viewMode == mode,
                            onClick = { onAction(ExploreUiAction.ViewModeChanged(mode)) },
                            shape = SegmentedButtonDefaults.itemShape(index, ResultsViewMode.entries.size),
                        ) {
                            Text(if (mode == ResultsViewMode.LIST) "List" else "Map")
                        }
                    }
                }
                Row {
                    IconButton(onClick = { onAction(ExploreUiAction.OpenSortMenu) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Sort: ${uiState.sortOption.label}",
                        )
                    }
                    DropdownMenu(
                        expanded = uiState.isSortMenuOpen,
                        onDismissRequest = { onAction(ExploreUiAction.DismissSortMenu) },
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = { onAction(ExploreUiAction.SortOptionSelected(option)) },
                            )
                        }
                    }
                    IconButton(onClick = { onAction(ExploreUiAction.OpenFiltersSheet) }) {
                        Icon(imageVector = Icons.Filled.FilterList, contentDescription = "Filters")
                    }
                }
            }

            Text(text = "0 results near your location", style = MaterialTheme.typography.bodyMedium)

            EmptyState(
                title = if (uiState.viewMode == ResultsViewMode.LIST) {
                    "Search data coming soon"
                } else {
                    "Map view coming soon"
                },
                description = "Explore's real search, category, and map results connect to " +
                    "Firestore + Gemini discovery in a later chunk. Nothing is fabricated here.",
                icon = Icons.Filled.LocationOn,
            )
        }

        if (uiState.isFiltersSheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { onAction(ExploreUiAction.DismissFiltersSheet) },
                sheetState = rememberModalBottomSheetState(),
            ) {
                FiltersSheetContent()
            }
        }
    }
}

@Composable
private fun FiltersSheetContent() {
    Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
        Text(text = "Filters", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Category, date range, price, distance, and accessibility filters arrive " +
                "alongside real search results in a later chunk.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ExploreScreenPreview() {
    LocalBuzzTheme {
        ExploreScreen(uiState = ExploreUiState(), onAction = {})
    }
}
