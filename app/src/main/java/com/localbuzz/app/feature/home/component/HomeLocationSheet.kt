package com.localbuzz.app.feature.home.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.feature.home.HomeUiAction
import com.localbuzz.app.feature.home.HomeUiState
import com.localbuzz.app.feature.home.LocationSheetUiState
import com.localbuzz.app.feature.home.usecase.HomeLocationController

/**
 * The Home location-selector bottom sheet's content (`APP_SPEC.md`
 * §"Location selector bottom sheet") — rendered inside a `ModalBottomSheet`
 * by `HomeScreen`, following the same pattern Explore's filters sheet uses.
 */
@Composable
fun HomeLocationSheetContent(uiState: HomeUiState, onAction: (HomeUiAction) -> Unit) {
    val sheet = uiState.locationSheet
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
    ) {
        Text(text = "Your location", style = MaterialTheme.typography.titleLarge)

        // Current selection.
        if (uiState.activeLocation != null) {
            Text(text = uiState.activeLocation.label, style = MaterialTheme.typography.titleMedium)
            Text(text = "Within ${uiState.activeRadiusMiles} miles", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = uiState.activeLocation.sourceDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sheet.isCurrentLocationDefault) {
                Text(
                    text = "This is your default location",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            Text(text = "Location not configured", style = MaterialTheme.typography.titleMedium)
        }

        HorizontalDivider()

        PrimaryButton(
            text = "Use Current Location",
            onClick = { onAction(HomeUiAction.UseCurrentLocation) },
            isLoading = sheet.isFetchingDeviceLocation,
        )

        LocalBuzzTextField(
            value = sheet.searchQuery,
            onValueChange = { onAction(HomeUiAction.SearchLocationQueryChanged(it)) },
            label = "Search city or ZIP",
        )
        if (sheet.isSearching) {
            CircularProgressIndicator(modifier = Modifier.padding(LocalBuzzDimens.space8))
        }
        sheet.searchResults.forEach { result ->
            LocationResultRow(result, onClick = { onAction(HomeUiAction.SelectLocation(result)) })
        }

        if (sheet.errorMessage != null) {
            Text(text = sheet.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        if (sheet.showManualEntry) {
            ManualLocationEntry(sheet, onAction)
        } else {
            SecondaryButton(text = "Enter Location Manually", onClick = { onAction(HomeUiAction.ShowManualLocationEntry) })
        }

        HorizontalDivider()

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Search radius: ${sheet.radiusMiles} mi", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { onAction(HomeUiAction.OpenRadiusPicker) }) { Text("Change") }
        }
        if (sheet.showRadiusPicker) {
            RadiusPicker(currentRadiusMiles = sheet.radiusMiles, onSelect = { onAction(HomeUiAction.ChangeRadius(it)) })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            if (!sheet.isCurrentLocationDefault && uiState.activeLocation != null) {
                TextButton(onClick = { onAction(HomeUiAction.SetDefaultLocation) }) { Text("Set as Default Location") }
            }
            if (uiState.activeLocation != null && !sheet.isCurrentLocationDefault) {
                TextButton(onClick = { onAction(HomeUiAction.ClearTemporaryLocation) }) { Text("Clear Temporary Location") }
            }
        }

        if (sheet.recentLocations.isNotEmpty()) {
            HorizontalDivider()
            Text(text = "Recent locations", style = MaterialTheme.typography.titleSmall)
            sheet.recentLocations.forEach { recent ->
                LocationResultRow(recent, onClick = { onAction(HomeUiAction.SelectLocation(recent)) })
            }
        }
    }
}

@Composable
private fun LocationResultRow(selection: LocationSelection, onClick: () -> Unit) {
    Text(
        text = selection.label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = LocalBuzzDimens.space8),
    )
}

@Composable
private fun ManualLocationEntry(sheet: LocationSheetUiState, onAction: (HomeUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        LocalBuzzTextField(value = sheet.manualCity, onValueChange = { onAction(HomeUiAction.ManualCityChanged(it)) }, label = "City")
        LocalBuzzTextField(value = sheet.manualState, onValueChange = { onAction(HomeUiAction.ManualStateChanged(it)) }, label = "State / Region")
        LocalBuzzTextField(value = sheet.manualCountry, onValueChange = { onAction(HomeUiAction.ManualCountryChanged(it)) }, label = "Country")
        LocalBuzzTextField(
            value = sheet.manualPostalCode,
            onValueChange = { onAction(HomeUiAction.ManualPostalCodeChanged(it)) },
            label = "Postal code (optional)",
        )
        PrimaryButton(text = "Save Location", onClick = { onAction(HomeUiAction.SubmitManualLocation) })
    }
}

@Composable
private fun RadiusPicker(currentRadiusMiles: Int, onSelect: (Int) -> Unit) {
    val presetOptions = HomeLocationController.PRESET_RADII_MILES.map { FilterChipOption(it.toString(), "$it mi") }
    FilterChipRow(
        options = presetOptions,
        selectedIds = setOf(currentRadiusMiles.toString()),
        onToggle = { option -> option.id.toIntOrNull()?.let(onSelect) },
    )
}
