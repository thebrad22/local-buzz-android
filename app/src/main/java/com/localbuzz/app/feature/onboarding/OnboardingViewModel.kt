package com.localbuzz.app.feature.onboarding

import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.local.OnboardingDraftStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GenderOption
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.ProfileImageRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.feature.auth.toAuthErrorMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Scoped to the onboarding nav graph's own back stack entry — shared across
 * all 8 step screens (see [onboardingGraph]), so step data survives Back/
 * Continue navigation within the flow. Draft persistence is DataStore-only
 * (not additionally duplicated into `SavedStateHandle`): a Hilt ViewModel
 * already survives configuration changes on its own, and
 * [OnboardingDraftStore] already covers the harder case this needs to solve
 * — full process death / app restart — so a second, finer-grained
 * persistence layer would only duplicate what DataStore already provides.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val locationRepository: LocationRepository,
    private val profileImageRepository: ProfileImageRepository,
    private val onboardingDraftStore: OnboardingDraftStore,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(
        OnboardingUiState(
            notificationPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                NotificationPermissionState.NOT_REQUESTED
            } else {
                NotificationPermissionState.NOT_APPLICABLE
            },
        ),
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        // Idempotent safety net: if the registration/first-Google-sign-in
        // provisioning call failed transiently, this guarantees users/{uid}
        // and publicProfiles/{uid} exist before onboarding tries to update
        // them (see CreateAccountViewModel/SignInViewModel's own call).
        viewModelScope.launch { userRepository.provisionUserIfMissing(null) }

        val currentUid = uid
        if (currentUid != null) {
            viewModelScope.launch {
                val draft = onboardingDraftStore.load(currentUid)
                if (draft != null) {
                    _uiState.value = OnboardingUiState.fromProgress(draft).copy(
                        notificationPermissionState = _uiState.value.notificationPermissionState,
                    )
                } else {
                    val fallbackName = authRepository.currentUser()?.displayName
                    if (!fallbackName.isNullOrBlank()) {
                        _uiState.update { it.copy(displayName = fallbackName) }
                    }
                }
            }
        }
    }

    fun onAction(action: OnboardingUiAction) {
        when (action) {
            is OnboardingUiAction.DisplayNameChanged ->
                _uiState.update { it.copy(displayName = action.value, errorMessage = null) }
            is OnboardingUiAction.PhotoSelected -> _uiState.update { it.copy(photoLocalUri = action.localUri) }
            OnboardingUiAction.PhotoRemoved ->
                _uiState.update { it.copy(photoLocalUri = null, photoRemoteUrl = null) }

            is OnboardingUiAction.LocationQueryChanged -> onLocationQueryChanged(action.value)
            OnboardingUiAction.UseCurrentLocationTapped -> fetchDeviceLocation()
            is OnboardingUiAction.LocationPermissionResult ->
                _uiState.update { it.copy(locationPermissionState = action.state) }
            is OnboardingUiAction.LocationSearchResultSelected -> _uiState.update {
                it.copy(
                    locationSelection = action.selection,
                    locationSearchResults = emptyList(),
                    locationQuery = action.selection.label,
                )
            }
            OnboardingUiAction.ShowManualLocationEntry -> _uiState.update { it.copy(showManualLocationEntry = true) }
            is OnboardingUiAction.ManualCityChanged -> _uiState.update { it.copy(manualCity = action.value) }
            is OnboardingUiAction.ManualStateChanged -> _uiState.update { it.copy(manualState = action.value) }
            is OnboardingUiAction.ManualCountryChanged -> _uiState.update { it.copy(manualCountry = action.value) }
            is OnboardingUiAction.ManualPostalCodeChanged -> _uiState.update { it.copy(manualPostalCode = action.value) }
            OnboardingUiAction.SubmitManualLocation -> submitManualLocation()
            OnboardingUiAction.SetLocationLater -> setLocationDeferred()

            is OnboardingUiAction.SearchRadiusChanged -> _uiState.update { it.copy(searchRadiusMiles = action.miles) }

            is OnboardingUiAction.InterestToggled -> toggleInterest(action.interestId)
            OnboardingUiAction.SelectAllInterests -> _uiState.update {
                it.copy(selectedInterestIds = InterestCategory.entries.map { category -> category.id }.toSet())
            }
            OnboardingUiAction.ClearInterests -> _uiState.update { it.copy(selectedInterestIds = emptySet()) }

            is OnboardingUiAction.DateOfBirthChanged -> _uiState.update { it.copy(dateOfBirth = action.iso) }
            is OnboardingUiAction.GenderSelected -> _uiState.update { it.copy(gender = action.gender) }
            is OnboardingUiAction.CustomGenderTextChanged ->
                _uiState.update { it.copy(customGenderText = action.value) }

            is OnboardingUiAction.NotificationPreferenceToggled ->
                _uiState.update { it.copy(notificationPreferences = action.preferences) }
            is OnboardingUiAction.NotificationPermissionResult -> _uiState.update {
                it.copy(
                    notificationPermissionState = if (action.granted) {
                        NotificationPermissionState.GRANTED
                    } else {
                        NotificationPermissionState.DENIED
                    },
                )
            }
            OnboardingUiAction.NotificationPermissionSkipped -> _uiState.update {
                if (it.notificationPermissionState == NotificationPermissionState.NOT_REQUESTED) {
                    it.copy(notificationPermissionState = NotificationPermissionState.DENIED)
                } else {
                    it
                }
            }

            OnboardingUiAction.CompleteOnboarding, OnboardingUiAction.RetryCompleteOnboarding -> completeOnboarding()

            OnboardingUiAction.Continue -> moveStep(offset = 1)
            OnboardingUiAction.Back -> moveStep(offset = -1)
            is OnboardingUiAction.EditStep -> _uiState.update { it.copy(currentStep = action.step) }
            OnboardingUiAction.ErrorMessageShown ->
                _uiState.update { it.copy(errorMessage = null, locationErrorMessage = null) }
        }
    }

    private fun onLocationQueryChanged(query: String) {
        _uiState.update { it.copy(locationQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(locationSearchResults = emptyList(), isSearchingLocation = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _uiState.update { it.copy(isSearchingLocation = true) }
            when (val result = locationRepository.searchByQuery(query)) {
                is DomainResult.Success ->
                    _uiState.update { it.copy(isSearchingLocation = false, locationSearchResults = result.value) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSearchingLocation = false, locationErrorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }

    private fun fetchDeviceLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingDeviceLocation = true, locationErrorMessage = null) }
            when (val result = locationRepository.getCurrentDeviceLocation()) {
                is LocationFetchResult.Success -> _uiState.update {
                    it.copy(
                        isFetchingDeviceLocation = false,
                        locationSelection = result.selection,
                        locationQuery = result.selection.label,
                    )
                }
                LocationFetchResult.PermissionDenied -> _uiState.update {
                    it.copy(
                        isFetchingDeviceLocation = false,
                        locationErrorMessage = "Location permission is needed to use your current location.",
                    )
                }
                LocationFetchResult.PermissionDeniedPermanently -> _uiState.update {
                    it.copy(
                        isFetchingDeviceLocation = false,
                        locationErrorMessage = "Location access is turned off for LocalBuzz. " +
                            "Enable it in Settings, or search for your city instead.",
                    )
                }
                LocationFetchResult.ServicesDisabled -> _uiState.update {
                    it.copy(
                        isFetchingDeviceLocation = false,
                        locationErrorMessage = "Turn on location services, or search for your city instead.",
                    )
                }
                LocationFetchResult.Unavailable -> _uiState.update {
                    it.copy(
                        isFetchingDeviceLocation = false,
                        locationErrorMessage = "Couldn't determine your location. Try searching for your city instead.",
                    )
                }
                LocationFetchResult.Timeout -> _uiState.update {
                    it.copy(
                        isFetchingDeviceLocation = false,
                        locationErrorMessage = "That took too long. Try again or search for your city.",
                    )
                }
            }
        }
    }

    private fun submitManualLocation() {
        val state = _uiState.value
        if (state.manualCity.isBlank() || state.manualCountry.isBlank()) {
            _uiState.update { it.copy(locationErrorMessage = "Enter at least a city and country.") }
            return
        }
        viewModelScope.launch {
            val selection = locationRepository.resolveManual(
                state.manualCity.trim(),
                state.manualState.trim().ifBlank { null },
                state.manualCountry.trim(),
                state.manualPostalCode.trim().ifBlank { null },
            )
            _uiState.update {
                it.copy(locationSelection = selection, showManualLocationEntry = false, locationQuery = selection.label)
            }
        }
    }

    private fun setLocationDeferred() {
        _uiState.update {
            it.copy(
                locationSelection = LocationSelection(
                    label = "Set later",
                    geo = null,
                    geohash = null,
                    city = null,
                    state = null,
                    country = null,
                    postalCode = null,
                    timezone = null,
                    source = LocationSource.DEFERRED,
                    accuracyCategory = LocationAccuracyCategory.UNKNOWN,
                ),
                locationQuery = "",
            )
        }
    }

    private fun toggleInterest(id: String) {
        _uiState.update { state ->
            val updated = if (id in state.selectedInterestIds) {
                state.selectedInterestIds - id
            } else {
                state.selectedInterestIds + id
            }
            state.copy(selectedInterestIds = updated)
        }
    }

    private fun moveStep(offset: Int) {
        val current = _uiState.value
        if (offset > 0 && !current.canContinue) return
        val steps = OnboardingStep.entries
        val newIndex = (current.currentStep.index + offset).coerceIn(0, steps.lastIndex)
        _uiState.update { it.copy(currentStep = steps[newIndex]) }
        persistDraft()
    }

    private fun persistDraft() {
        val currentUid = uid ?: return
        viewModelScope.launch { onboardingDraftStore.save(currentUid, _uiState.value.toProgress()) }
    }

    private fun completeOnboarding() {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(completionError = "You're not signed in.") }
            return
        }
        if (_uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, completionError = null) }
            val state = _uiState.value

            var photoUrl = state.photoRemoteUrl
            val localPhoto = state.photoLocalUri
            if (localPhoto != null && photoUrl == null) {
                when (val uploadResult = profileImageRepository.uploadProfileImage(currentUid, Uri.parse(localPhoto))) {
                    is DomainResult.Success -> {
                        photoUrl = uploadResult.value
                        _uiState.update { it.copy(photoRemoteUrl = uploadResult.value) }
                    }
                    is DomainResult.Failure -> {
                        _uiState.update {
                            it.copy(isSaving = false, completionError = uploadResult.error.toAuthErrorMessage())
                        }
                        return@launch
                    }
                }
            }

            val location = state.locationSelection
            val genderValue = when (state.gender) {
                GenderOption.CUSTOM -> state.customGenderText.trim().ifBlank { null }
                null -> null
                else -> state.gender.id
            }

            val result = userRepository.completeOnboarding(
                uid = currentUid,
                displayName = state.displayName.trim(),
                photoUrl = photoUrl,
                homeLocationLabel = location?.label,
                homeGeo = location?.geo,
                homeGeohash = location?.geohash,
                homeCity = location?.city,
                homeState = location?.state,
                homeCountry = location?.country,
                timezone = location?.timezone,
                searchRadiusMiles = state.searchRadiusMiles,
                interests = state.selectedInterestIds.toList(),
                notificationPreferences = state.notificationPreferences,
                dateOfBirth = state.dateOfBirth.ifBlank { null },
                gender = genderValue,
            )
            when (result) {
                is DomainResult.Success -> {
                    onboardingDraftStore.clear(currentUid)
                    _uiState.update { it.copy(isSaving = false, didComplete = true) }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSaving = false, completionError = result.error.toAuthErrorMessage())
                }
            }
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 400L
    }
}
