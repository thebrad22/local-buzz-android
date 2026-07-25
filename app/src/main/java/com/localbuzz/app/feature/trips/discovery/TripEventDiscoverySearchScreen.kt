package com.localbuzz.app.feature.trips.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import java.time.format.DateTimeFormatter

@Composable
fun TripEventDiscoverySearchScreen(
    uiState: TripEventDiscoveryUiState,
    onAction: (TripEventDiscoveryUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenFilters: () -> Unit,
    onSearchStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(TripEventDiscoveryUiAction.TransientMessageShown)
        }
    }
    LaunchedEffect(uiState.isSearching) {
        if (uiState.isSearching) onSearchStarted()
    }

    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Find Events", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            uiState.isLoadingTrip -> LoadingScreen(modifier = Modifier.padding(padding), message = "Loading trip details…")
            uiState.tripNotFound -> ErrorState(
                message = "We couldn't load this trip.",
                onRetry = { onAction(TripEventDiscoveryUiAction.RetryLoadTrip) },
                modifier = Modifier.padding(padding),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(LocalBuzzDimens.space16),
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
            ) {
                TripSummaryCard(uiState)
                CategorySection(uiState, onAction)
                TogglesSection(uiState, onAction)
                RadiusSection(uiState, onAction)
                QuotaSection(uiState)
                if (uiState.backendAvailable == false) {
                    Text(
                        text = uiState.resultMessage ?: "External event search isn't set up yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                PrimaryButton(
                    text = if (uiState.quota?.remaining == 0) "Daily search limit reached" else "Search",
                    onClick = { onAction(TripEventDiscoveryUiAction.Search) },
                    enabled = uiState.canSearch && !uiState.isSearching,
                    isLoading = uiState.isSearching,
                )
                androidx.compose.material3.TextButton(onClick = onOpenFilters, modifier = Modifier.fillMaxWidth()) {
                    Text("More filters")
                }
            }
        }
    }
}

@Composable
private fun TripSummaryCard(uiState: TripEventDiscoveryUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
            Text(text = uiState.destinationLabel.ifBlank { "Destination not set" }, style = MaterialTheme.typography.titleMedium)
            val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
            val dateRange = if (uiState.startDate != null && uiState.endDate != null) {
                "${uiState.startDate.format(dateFormatter)} – ${uiState.endDate.format(dateFormatter)}"
            } else {
                "Trip dates not set"
            }
            Text(text = dateRange, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            uiState.destinationTimezone?.let {
                Text(text = "Timezone: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (uiState.destinationGeo == null || uiState.startDate == null || uiState.endDate == null) {
                Text(
                    text = "Set a destination and dates on this trip before searching for events.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(
                    text = "Searches within this trip's own destination and dates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CategorySection(uiState: TripEventDiscoveryUiState, onAction: (TripEventDiscoveryUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        Text(text = "Categories", style = MaterialTheme.typography.titleSmall)
        FilterChipRow(
            options = DISCOVERY_SELECTABLE_CATEGORIES.map { FilterChipOption(id = it.value, label = it.discoveryDisplayName()) },
            selectedIds = uiState.selectedCategories.map { it.value }.toSet(),
            onToggle = { option ->
                DISCOVERY_SELECTABLE_CATEGORIES.firstOrNull { it.value == option.id }?.let {
                    onAction(TripEventDiscoveryUiAction.ToggleCategory(it))
                }
            },
        )
    }
}

@Composable
private fun TogglesSection(uiState: TripEventDiscoveryUiState, onAction: (TripEventDiscoveryUiAction) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Free events only", style = MaterialTheme.typography.bodyLarge)
            Switch(checked = uiState.freeOnly, onCheckedChange = { onAction(TripEventDiscoveryUiAction.SetFreeOnly(it)) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Family-friendly only", style = MaterialTheme.typography.bodyLarge)
            Switch(checked = uiState.familyFriendly, onCheckedChange = { onAction(TripEventDiscoveryUiAction.SetFamilyFriendly(it)) })
        }
    }
}

@Composable
private fun RadiusSection(uiState: TripEventDiscoveryUiState, onAction: (TripEventDiscoveryUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        Text(text = "Search radius", style = MaterialTheme.typography.titleSmall)
        FilterChipRow(
            options = DISCOVERY_RADIUS_OPTIONS_MILES.map { FilterChipOption(id = it.toString(), label = "${it.toInt()} mi") },
            selectedIds = setOf(uiState.radiusMiles.toString()),
            onToggle = { option -> option.id.toDoubleOrNull()?.let { onAction(TripEventDiscoveryUiAction.SetRadiusMiles(it)) } },
        )
    }
}

@Composable
private fun QuotaSection(uiState: TripEventDiscoveryUiState) {
    val quota = uiState.quota ?: return
    Text(
        text = "Searches today: ${quota.used}/${quota.limit} (${quota.remaining} remaining)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Preview(showBackground = true)
@Composable
private fun TripEventDiscoverySearchScreenPreview() {
    LocalBuzzTheme {
        TripEventDiscoverySearchScreen(
            uiState = TripEventDiscoveryUiState(isLoadingTrip = false, destinationLabel = "Denver, CO"),
            onAction = {},
            onNavigateBack = {},
            onOpenFilters = {},
            onSearchStarted = {},
        )
    }
}
