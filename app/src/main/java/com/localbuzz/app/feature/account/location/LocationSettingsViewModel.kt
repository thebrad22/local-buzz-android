package com.localbuzz.app.feature.account.location

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.repository.AccountRepository
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SEARCH_DEBOUNCE_MS = 350L
private const val MAX_RECENT_LOCATIONS = PrivateProfile.MAX_RECENT_LOCATIONS

@HiltViewModel
class LocationSettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val locationRepository: LocationRepository,
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LocationSettingsUiState())
    val uiState: StateFlow<LocationSettingsUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid
    private var loadedProfile: PrivateProfile? = null
    private var searchJob: Job? = null

    init {
        load()
    }

    private fun load() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            when (val result = userRepository.getPrivateProfile(currentUid)) {
                is DomainResult.Success -> {
                    loadedProfile = result.value
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            defaultLocationLabel = result.value.homeLocationLabel,
                            searchRadiusMiles = result.value.searchRadiusMiles,
                            recentLocationLabels = result.value.recentLocationLabels,
                            locationPermissionState = locationRepository.currentPermissionState(),
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load your location settings.") }
            }
        }
    }

    fun onAction(action: LocationSettingsUiAction) {
        when (action) {
            is LocationSettingsUiAction.LocationPermissionResult -> {
                _uiState.update { it.copy(locationPermissionState = action.state) }
            }
            LocationSettingsUiAction.UseCurrentLocationTapped -> useCurrentLocation()
            is LocationSettingsUiAction.LocationQueryChanged -> onQueryChanged(action.value)
            is LocationSettingsUiAction.LocationSearchResultSelected -> applyNewDefaultLocation(action.selection)
            LocationSettingsUiAction.ShowManualLocationEntry -> _uiState.update { it.copy(showManualLocationEntry = true) }
            is LocationSettingsUiAction.ManualCityChanged -> _uiState.update { it.copy(manualCity = action.value) }
            is LocationSettingsUiAction.ManualStateChanged -> _uiState.update { it.copy(manualState = action.value) }
            is LocationSettingsUiAction.ManualCountryChanged -> _uiState.update { it.copy(manualCountry = action.value) }
            is LocationSettingsUiAction.ManualPostalCodeChanged -> _uiState.update { it.copy(manualPostalCode = action.value) }
            LocationSettingsUiAction.SubmitManualLocation -> submitManualLocation()
            is LocationSettingsUiAction.RadiusChanged -> updateRadius(action.miles)
            LocationSettingsUiAction.ClearDefaultLocationRequested -> _uiState.update { it.copy(showClearDefaultConfirmation = true) }
            LocationSettingsUiAction.ClearDefaultLocationDismissed -> _uiState.update { it.copy(showClearDefaultConfirmation = false) }
            LocationSettingsUiAction.ClearDefaultLocationConfirmed -> clearDefaultLocation()
            LocationSettingsUiAction.ClearHistoryRequested -> _uiState.update { it.copy(showClearHistoryConfirmation = true) }
            LocationSettingsUiAction.ClearHistoryDismissed -> _uiState.update { it.copy(showClearHistoryConfirmation = false) }
            LocationSettingsUiAction.ClearHistoryConfirmed -> clearHistory()
            LocationSettingsUiAction.ErrorShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun useCurrentLocation() {
        _uiState.update { it.copy(isFetchingDeviceLocation = true) }
        viewModelScope.launch {
            when (val result = locationRepository.getCurrentDeviceLocation()) {
                is LocationFetchResult.Success -> applyNewDefaultLocation(result.selection)
                LocationFetchResult.PermissionDenied -> _uiState.update {
                    it.copy(isFetchingDeviceLocation = false, locationPermissionState = LocationPermissionState.DENIED)
                }
                LocationFetchResult.PermissionDeniedPermanently -> _uiState.update {
                    it.copy(isFetchingDeviceLocation = false, locationPermissionState = LocationPermissionState.DENIED_PERMANENTLY)
                }
                LocationFetchResult.ServicesDisabled -> _uiState.update {
                    it.copy(isFetchingDeviceLocation = false, errorMessage = "Turn on location services to use your current location.")
                }
                LocationFetchResult.Unavailable, LocationFetchResult.Timeout -> _uiState.update {
                    it.copy(isFetchingDeviceLocation = false, errorMessage = "Couldn't determine your current location.")
                }
            }
        }
    }

    private fun onQueryChanged(query: String) {
        _uiState.update { it.copy(locationQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(locationSearchResults = emptyList(), isSearchingLocation = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _uiState.update { it.copy(isSearchingLocation = true) }
            val result = locationRepository.searchByQuery(query)
            val results = (result as? DomainResult.Success)?.value.orEmpty()
            _uiState.update { it.copy(isSearchingLocation = false, locationSearchResults = results) }
        }
    }

    private fun submitManualLocation() {
        val state = _uiState.value
        if (state.manualCity.isBlank() || state.manualCountry.isBlank()) return
        viewModelScope.launch {
            val selection = locationRepository.resolveManual(
                city = state.manualCity.trim(),
                state = state.manualState.trim().ifBlank { null },
                country = state.manualCountry.trim(),
                postalCode = state.manualPostalCode.trim().ifBlank { null },
            )
            applyNewDefaultLocation(selection)
        }
    }

    private fun applyNewDefaultLocation(selection: LocationSelection) {
        val currentUid = uid ?: return
        val current = loadedProfile
        _uiState.update {
            it.copy(
                isSaving = true,
                isFetchingDeviceLocation = false,
                defaultLocationLabel = selection.label,
                locationSource = selection.source.name,
                locationQuery = "",
                locationSearchResults = emptyList(),
                showManualLocationEntry = false,
            )
        }
        viewModelScope.launch {
            val result = userRepository.updatePrivateProfile(
                uid = currentUid,
                homeLocationLabel = selection.label,
                homeGeo = selection.geo,
                homeGeohash = selection.geohash,
                homeCity = selection.city,
                homeState = selection.state,
                homeCountry = selection.country,
                timezone = selection.timezone ?: current?.timezone,
                searchRadiusMiles = current?.searchRadiusMiles ?: _uiState.value.searchRadiusMiles,
                interests = current?.interests.orEmpty(),
                notificationPreferences = current?.notificationPreferences ?: com.localbuzz.app.domain.model.NotificationPreferences(),
                dateOfBirth = current?.dateOfBirth,
                gender = current?.gender,
            )
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(isSaving = false, errorMessage = "Couldn't save your default location.") }
                return@launch
            }
            appendRecentLocation(selection.label)
            _uiState.update { it.copy(isSaving = false, savedMessage = "Default location updated.") }
            load()
        }
    }

    private fun appendRecentLocation(label: String) {
        val currentUid = uid ?: return
        val updated = (listOf(label) + _uiState.value.recentLocationLabels)
            .distinct()
            .take(MAX_RECENT_LOCATIONS)
        _uiState.update { it.copy(recentLocationLabels = updated) }
        viewModelScope.launch { accountRepository.updateRecentLocationLabels(currentUid, updated) }
    }

    private fun updateRadius(miles: Int) {
        val currentUid = uid ?: return
        val clamped = miles.coerceIn(PrivateProfile.MIN_SEARCH_RADIUS_MILES, PrivateProfile.MAX_SEARCH_RADIUS_MILES)
        _uiState.update { it.copy(searchRadiusMiles = clamped) }
        val current = loadedProfile ?: return
        viewModelScope.launch {
            userRepository.updatePrivateProfile(
                uid = currentUid,
                homeLocationLabel = current.homeLocationLabel,
                homeGeo = current.homeGeo,
                homeGeohash = current.homeGeohash,
                homeCity = current.homeCity,
                homeState = current.homeState,
                homeCountry = current.homeCountry,
                timezone = current.timezone,
                searchRadiusMiles = clamped,
                interests = current.interests,
                notificationPreferences = current.notificationPreferences,
                dateOfBirth = current.dateOfBirth,
                gender = current.gender,
            )
        }
    }

    private fun clearDefaultLocation() {
        val currentUid = uid ?: return
        val current = loadedProfile
        _uiState.update { it.copy(showClearDefaultConfirmation = false, defaultLocationLabel = null, isSaving = true) }
        viewModelScope.launch {
            userRepository.updatePrivateProfile(
                uid = currentUid,
                homeLocationLabel = null,
                homeGeo = null,
                homeGeohash = null,
                homeCity = null,
                homeState = null,
                homeCountry = null,
                timezone = current?.timezone,
                searchRadiusMiles = current?.searchRadiusMiles ?: _uiState.value.searchRadiusMiles,
                interests = current?.interests.orEmpty(),
                notificationPreferences = current?.notificationPreferences ?: com.localbuzz.app.domain.model.NotificationPreferences(),
                dateOfBirth = current?.dateOfBirth,
                gender = current?.gender,
            )
            _uiState.update { it.copy(isSaving = false) }
            load()
        }
    }

    private fun clearHistory() {
        val currentUid = uid ?: return
        _uiState.update { it.copy(showClearHistoryConfirmation = false, recentLocationLabels = emptyList()) }
        viewModelScope.launch { accountRepository.updateRecentLocationLabels(currentUid, emptyList()) }
    }
}
