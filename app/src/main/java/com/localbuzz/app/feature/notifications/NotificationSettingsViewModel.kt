package com.localbuzz.app.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.notifications.NotificationPermissionState
import com.localbuzz.app.data.datasource.notifications.NotificationPreferencesDataSource
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * Backs the Notification Settings screen: the 9
 * [NotificationPreferences] category toggles (persisted via
 * [NotificationPreferencesDataSource], built entirely within this chunk's
 * ownership — see that file's doc comment) plus the current OS
 * `POST_NOTIFICATIONS` permission state (read by the Composable via
 * `core.notifications.NotificationPermissionChecker`, pushed in here as
 * plain state so this ViewModel stays unit-testable without a real
 * `Context`).
 *
 * **`buzzReactions` note**: the spec's 10 preference categories include
 * `buzzReactions` as separate from `buzzReplies`, but the existing
 * [NotificationPreferences] domain model (off-limits, `domain/model/`) only
 * has `buzzReplies` — there's no dedicated field yet. This screen shows one
 * combined "Buzz replies & reactions" toggle backed by `buzzReplies`,
 * clearly labelled in its description as a temporary merge, not a silently
 * dropped category. See `feature/notifications/INTEGRATION_REQUIREMENTS.md`
 * for the exact field/mapper addition needed to split them apart.
 */
@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val notificationPreferencesDataSource: NotificationPreferencesDataSource,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(NotificationSettingsUiState())
    val uiState: StateFlow<NotificationSettingsUiState> = _uiState.asStateFlow()

    init {
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Sign in to manage notification settings.") }
        } else {
            subscribe(uid)
        }
    }

    private fun subscribe(currentUid: String) {
        viewModelScope.launch {
            notificationPreferencesDataSource.observePreferences(currentUid).collect { result ->
                when (result) {
                    is DomainResult.Success -> _uiState.update {
                        it.copy(isLoading = false, preferences = result.value, errorMessage = null)
                    }
                    is DomainResult.Failure -> _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Couldn't load your notification settings.")
                    }
                }
            }
        }
    }

    fun onAction(action: NotificationSettingsUiAction) {
        when (action) {
            is NotificationSettingsUiAction.TogglePreference -> togglePreference(action.transform)
            is NotificationSettingsUiAction.PermissionStateChanged -> _uiState.update { it.copy(permissionState = action.state) }
            NotificationSettingsUiAction.Retry -> uid?.let { subscribe(it) }
            NotificationSettingsUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun togglePreference(transform: (NotificationPreferences) -> NotificationPreferences) {
        val currentUid = uid ?: return
        val previous = uiState.value.preferences
        val updated = transform(previous)
        _uiState.update { it.copy(preferences = updated) }
        viewModelScope.launch {
            val result = notificationPreferencesDataSource.updatePreferences(currentUid, updated)
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(preferences = previous, transientMessage = "Couldn't save — try again.") }
            }
        }
    }
}
