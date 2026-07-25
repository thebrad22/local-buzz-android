package com.localbuzz.app.feature.account.interests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class InterestsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InterestsUiState())
    val uiState: StateFlow<InterestsUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid
    private var loadedProfile: PrivateProfile? = null
    private var lastKnownGoodSelection: Set<String> = emptySet()

    init {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Not signed in.") }
        } else {
            viewModelScope.launch {
                when (val result = userRepository.getPrivateProfile(currentUid)) {
                    is DomainResult.Success -> {
                        loadedProfile = result.value
                        lastKnownGoodSelection = result.value.interests.toSet()
                        _uiState.update { it.copy(isLoading = false, selectedIds = lastKnownGoodSelection) }
                    }
                    is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load your interests.") }
                }
            }
        }
    }

    fun onAction(action: InterestsUiAction) {
        when (action) {
            is InterestsUiAction.Toggled -> _uiState.update {
                val updated = it.selectedIds.toMutableSet()
                if (!updated.add(action.category.id)) updated.remove(action.category.id)
                it.copy(selectedIds = updated)
            }
            InterestsUiAction.SelectAll -> _uiState.update { it.copy(selectedIds = InterestCategory.entries.map { c -> c.id }.toSet()) }
            InterestsUiAction.ClearAll -> _uiState.update { it.copy(selectedIds = emptySet()) }
            InterestsUiAction.Save -> save()
            InterestsUiAction.ErrorShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun save() {
        val currentUid = uid ?: return
        val current = loadedProfile ?: return
        val newSelection = _uiState.value.selectedIds.toList()
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = userRepository.updatePrivateProfile(
                uid = currentUid,
                homeLocationLabel = current.homeLocationLabel,
                homeGeo = current.homeGeo,
                homeGeohash = current.homeGeohash,
                homeCity = current.homeCity,
                homeState = current.homeState,
                homeCountry = current.homeCountry,
                timezone = current.timezone,
                searchRadiusMiles = current.searchRadiusMiles,
                interests = newSelection,
                notificationPreferences = current.notificationPreferences,
                dateOfBirth = current.dateOfBirth,
                gender = current.gender,
            )
            when (result) {
                is DomainResult.Success -> {
                    lastKnownGoodSelection = newSelection.toSet()
                    _uiState.update { it.copy(isSaving = false, saveSucceeded = true) }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSaving = false, selectedIds = lastKnownGoodSelection, errorMessage = "Couldn't save your interests — restored your previous selection.")
                }
            }
        }
    }
}
