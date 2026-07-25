package com.localbuzz.app.feature.account.location

import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection

data class LocationSettingsUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val defaultLocationLabel: String? = null,
    val locationSource: String? = null,
    val searchRadiusMiles: Int = 25,
    val locationPermissionState: LocationPermissionState = LocationPermissionState.NOT_REQUESTED,
    val recentLocationLabels: List<String> = emptyList(),
    val isFetchingDeviceLocation: Boolean = false,
    val locationQuery: String = "",
    val isSearchingLocation: Boolean = false,
    val locationSearchResults: List<LocationSelection> = emptyList(),
    val showManualLocationEntry: Boolean = false,
    val manualCity: String = "",
    val manualState: String = "",
    val manualCountry: String = "",
    val manualPostalCode: String = "",
    val showClearDefaultConfirmation: Boolean = false,
    val showClearHistoryConfirmation: Boolean = false,
    val errorMessage: String? = null,
    val savedMessage: String? = null,
)

sealed interface LocationSettingsUiAction {
    data class LocationPermissionResult(val state: LocationPermissionState) : LocationSettingsUiAction
    data object UseCurrentLocationTapped : LocationSettingsUiAction
    data class LocationQueryChanged(val value: String) : LocationSettingsUiAction
    data class LocationSearchResultSelected(val selection: LocationSelection) : LocationSettingsUiAction
    data object ShowManualLocationEntry : LocationSettingsUiAction
    data class ManualCityChanged(val value: String) : LocationSettingsUiAction
    data class ManualStateChanged(val value: String) : LocationSettingsUiAction
    data class ManualCountryChanged(val value: String) : LocationSettingsUiAction
    data class ManualPostalCodeChanged(val value: String) : LocationSettingsUiAction
    data object SubmitManualLocation : LocationSettingsUiAction
    data class RadiusChanged(val miles: Int) : LocationSettingsUiAction
    data object ClearDefaultLocationRequested : LocationSettingsUiAction
    data object ClearDefaultLocationConfirmed : LocationSettingsUiAction
    data object ClearDefaultLocationDismissed : LocationSettingsUiAction
    data object ClearHistoryRequested : LocationSettingsUiAction
    data object ClearHistoryConfirmed : LocationSettingsUiAction
    data object ClearHistoryDismissed : LocationSettingsUiAction
    data object ErrorShown : LocationSettingsUiAction
}
