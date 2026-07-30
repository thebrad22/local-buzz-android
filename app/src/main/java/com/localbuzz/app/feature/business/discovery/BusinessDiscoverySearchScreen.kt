package com.localbuzz.app.feature.business.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Setup screen for business discovery — folds category/radius filters
 * inline rather than a separate Filters screen (unlike
 * `feature/trips/discovery/`'s Setup+Filters split): businesses have only
 * two filter dimensions (category, radius), not enough to warrant a second
 * screen. Destination is read-only, seeded from wherever this flow was
 * entered (Explore's current location, or a device-location default) —
 * there's no canonical "trip destination" to keep in sync with here, so
 * this is a simplicity choice, not a constraint-avoidance one.
 */
@Composable
fun BusinessDiscoverySearchScreen(
    uiState: BusinessDiscoveryUiState,
    onAction: (BusinessDiscoveryUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onSearchStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(BusinessDiscoveryUiAction.TransientMessageShown)
        }
    }
    LaunchedEffect(uiState.isSearching) {
        if (uiState.isSearching) onSearchStarted()
    }

    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Discover Businesses", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            DestinationSummaryCard(uiState)
            CategorySection(uiState, onAction)
            RadiusSection(uiState, onAction)
            QuotaSection(uiState)
            if (uiState.backendAvailable == false) {
                Text(
                    text = uiState.resultMessage ?: "External business search isn't set up yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            PrimaryButton(
                text = if (uiState.quota?.remaining == 0) "Daily search limit reached" else "Search the web",
                onClick = { onAction(BusinessDiscoveryUiAction.Search) },
                enabled = uiState.canSearch && !uiState.isSearching,
                isLoading = uiState.isSearching,
            )
        }
    }
}

@Composable
private fun DestinationSummaryCard(uiState: BusinessDiscoveryUiState) {
    Card(modifier = Modifier) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
            Text(text = uiState.destinationLabel.ifBlank { "Current area" }, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Searches the web for local businesses not yet on LocalBuzz, near this area.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CategorySection(uiState: BusinessDiscoveryUiState, onAction: (BusinessDiscoveryUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        Text(text = "Categories", style = MaterialTheme.typography.titleSmall)
        FilterChipRow(
            options = DISCOVERY_BUSINESS_CATEGORIES.map { FilterChipOption(id = it, label = businessDiscoveryCategoryDisplayName(it)) },
            selectedIds = uiState.selectedCategories,
            onToggle = { option -> onAction(BusinessDiscoveryUiAction.ToggleCategory(option.id)) },
        )
    }
}

@Composable
private fun RadiusSection(uiState: BusinessDiscoveryUiState, onAction: (BusinessDiscoveryUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        Text(text = "Search radius", style = MaterialTheme.typography.titleSmall)
        FilterChipRow(
            options = DISCOVERY_RADIUS_OPTIONS_MILES.map { FilterChipOption(id = it.toString(), label = "${it.toInt()} mi") },
            selectedIds = setOf(uiState.radiusMiles.toString()),
            onToggle = { option -> option.id.toDoubleOrNull()?.let { onAction(BusinessDiscoveryUiAction.SetRadiusMiles(it)) } },
        )
    }
}

@Composable
private fun QuotaSection(uiState: BusinessDiscoveryUiState) {
    val quota = uiState.quota ?: return
    Text(
        text = "Searches today: ${quota.used}/${quota.limit} (${quota.remaining} remaining)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Preview(showBackground = true)
@Composable
private fun BusinessDiscoverySearchScreenPreview() {
    LocalBuzzTheme {
        BusinessDiscoverySearchScreen(
            uiState = BusinessDiscoveryUiState(destinationLabel = "Denver, CO"),
            onAction = {},
            onNavigateBack = {},
            onSearchStarted = {},
        )
    }
}
