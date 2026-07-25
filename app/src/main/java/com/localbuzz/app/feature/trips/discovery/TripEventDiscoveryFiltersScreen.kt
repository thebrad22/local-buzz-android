package com.localbuzz.app.feature.trips.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * A focused, full-screen version of the Setup screen's inline category/
 * toggle/radius controls (the brief's own dedicated `.../find-events/filters`
 * route) — reachable from Setup's "More filters" and from the Results
 * screen's own filter action, sharing the same [TripEventDiscoveryViewModel]
 * so a change here is immediately reflected the next time Search runs.
 */
@Composable
fun TripEventDiscoveryFiltersScreen(
    uiState: TripEventDiscoveryUiState,
    onAction: (TripEventDiscoveryUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Filters", onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Free events only", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = uiState.freeOnly, onCheckedChange = { onAction(TripEventDiscoveryUiAction.SetFreeOnly(it)) })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Family-friendly only", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = uiState.familyFriendly, onCheckedChange = { onAction(TripEventDiscoveryUiAction.SetFamilyFriendly(it)) })
            }
            Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                Text(text = "Search radius", style = MaterialTheme.typography.titleSmall)
                FilterChipRow(
                    options = DISCOVERY_RADIUS_OPTIONS_MILES.map { FilterChipOption(id = it.toString(), label = "${it.toInt()} mi") },
                    selectedIds = setOf(uiState.radiusMiles.toString()),
                    onToggle = { option -> option.id.toDoubleOrNull()?.let { onAction(TripEventDiscoveryUiAction.SetRadiusMiles(it)) } },
                )
            }
            PrimaryButton(text = "Done", onClick = onNavigateBack)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TripEventDiscoveryFiltersScreenPreview() {
    LocalBuzzTheme {
        TripEventDiscoveryFiltersScreen(uiState = TripEventDiscoveryUiState(), onAction = {}, onNavigateBack = {})
    }
}
