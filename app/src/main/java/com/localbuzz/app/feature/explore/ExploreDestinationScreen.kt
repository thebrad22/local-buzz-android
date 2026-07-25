package com.localbuzz.app.feature.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.LocationSelection

@Composable
fun ExploreDestinationRoute(
    onNavigateBack: () -> Unit,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreDestinationScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun ExploreDestinationScreen(
    uiState: ExploreUiState,
    onAction: (ExploreUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val sheet = uiState.destinationSheet
    Scaffold(
        topBar = { LocalBuzzTopBar(title = stringResource(R.string.explore_destination_title), onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            LocalBuzzTextField(
                value = sheet.searchQuery,
                onValueChange = { onAction(ExploreUiAction.DestinationSearchQueryChanged(it)) },
                label = stringResource(R.string.explore_destination_search_label),
                leadingIcon = Icons.Filled.LocationOn,
            )

            SecondaryButton(
                text = if (sheet.isFetchingDeviceLocation) {
                    stringResource(R.string.explore_destination_locating)
                } else {
                    stringResource(R.string.explore_destination_use_current)
                },
                onClick = { onAction(ExploreUiAction.UseCurrentLocation) },
                enabled = !sheet.isFetchingDeviceLocation,
                icon = Icons.Filled.MyLocation,
            )

            if (sheet.errorMessage != null) {
                Text(text = sheet.errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            when {
                sheet.isSearching -> CircularProgressIndicator(modifier = Modifier.padding(LocalBuzzDimens.space16))
                sheet.searchResults.isNotEmpty() -> LazyColumn {
                    items(sheet.searchResults) { selection ->
                        DestinationRow(selection = selection, onClick = { onAction(ExploreUiAction.DestinationSelected(selection)) })
                    }
                }
                sheet.recentDestinations.isNotEmpty() -> {
                    Text(text = stringResource(R.string.explore_destination_recent), style = MaterialTheme.typography.titleMedium)
                    LazyColumn {
                        items(sheet.recentDestinations) { selection ->
                            DestinationRow(selection = selection, onClick = { onAction(ExploreUiAction.DestinationSelected(selection)) })
                        }
                    }
                }
            }

            if (!sheet.showManualEntry) {
                SecondaryButton(
                    text = stringResource(R.string.explore_destination_manual_entry),
                    onClick = { onAction(ExploreUiAction.ShowManualDestinationEntry) },
                )
            } else {
                ManualDestinationForm(sheet = sheet, onAction = onAction)
            }

            uiState.activeLocation?.let { active ->
                if (!active.isDefault) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                        SecondaryButton(
                            text = stringResource(R.string.explore_destination_back_to_default),
                            onClick = { onAction(ExploreUiAction.ClearDestinationToDefault) },
                            modifier = Modifier.weight(1f),
                            fullWidth = false,
                        )
                        PrimaryButton(
                            text = stringResource(R.string.explore_destination_set_as_default),
                            onClick = { onAction(ExploreUiAction.SetDestinationAsDefault) },
                            modifier = Modifier.weight(1f),
                            fullWidth = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationRow(selection: LocationSelection, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(selection.label) },
        leadingContent = { Icon(imageVector = Icons.Filled.LocationOn, contentDescription = null) },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

@Composable
private fun ManualDestinationForm(sheet: ExploreDestinationSheetUi, onAction: (ExploreUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        LocalBuzzTextField(
            value = sheet.manualCity,
            onValueChange = { onAction(ExploreUiAction.ManualDestinationCityChanged(it)) },
            label = stringResource(R.string.explore_destination_manual_city),
        )
        LocalBuzzTextField(
            value = sheet.manualState,
            onValueChange = { onAction(ExploreUiAction.ManualDestinationStateChanged(it)) },
            label = stringResource(R.string.explore_destination_manual_state),
        )
        LocalBuzzTextField(
            value = sheet.manualCountry,
            onValueChange = { onAction(ExploreUiAction.ManualDestinationCountryChanged(it)) },
            label = stringResource(R.string.explore_destination_manual_country),
        )
        LocalBuzzTextField(
            value = sheet.manualPostalCode,
            onValueChange = { onAction(ExploreUiAction.ManualDestinationPostalCodeChanged(it)) },
            label = stringResource(R.string.explore_destination_manual_postal_code),
        )
        PrimaryButton(text = stringResource(R.string.explore_destination_use_this_location), onClick = { onAction(ExploreUiAction.SubmitManualDestination) })
    }
}

@Preview
@Composable
private fun ExploreDestinationScreenPreview() {
    LocalBuzzTheme {
        ExploreDestinationScreen(uiState = ExploreUiState(), onAction = {}, onNavigateBack = {})
    }
}
