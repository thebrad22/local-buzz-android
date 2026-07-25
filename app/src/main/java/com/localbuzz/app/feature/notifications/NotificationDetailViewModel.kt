package com.localbuzz.app.feature.notifications

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs a single notification's expanded view. `NotificationRepository`
 * (off-limits, `domain/repository/`) has no `getNotification(id)` single-doc
 * method, only `observeNotifications(uid, limit)` — so this resolves the ID
 * by observing the recent list and finding the match client-side. A
 * reasonable workaround at this collection's realistic size (the Notification
 * Center itself never shows more than a few dozen at once, per
 * `NotificationCenterViewModel`'s bounded `limit`); a real fix needs
 * `NotificationRepository.getNotification(uid, notificationId)` — see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`.
 */
@HiltViewModel
class NotificationDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val notificationRepository: NotificationRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    private val notificationId: String = savedStateHandle.toRoute<NotificationDetailRoute>().notificationId
    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(NotificationDetailUiState())
    val uiState: StateFlow<NotificationDetailUiState> = _uiState.asStateFlow()

    init {
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Sign in to view this notification.") }
        } else {
            subscribe(uid)
        }
    }

    fun onAction(action: NotificationDetailUiAction) {
        when (action) {
            NotificationDetailUiAction.Retry -> uid?.let { subscribe(it) }
        }
    }

    private fun subscribe(currentUid: String) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            notificationRepository.observeNotifications(currentUid, DETAIL_LOOKUP_LIMIT).collect { result ->
                when (result) {
                    is DomainResult.Success -> {
                        val match = result.value.firstOrNull { it.id == notificationId }
                        if (match != null) {
                            _uiState.update { it.copy(isLoading = false, notification = match, errorMessage = null) }
                            if (match.readAt == null) markRead(currentUid)
                        } else {
                            _uiState.update {
                                it.copy(isLoading = false, notification = null, errorMessage = "This notification is no longer available.")
                            }
                        }
                    }
                    is DomainResult.Failure -> _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Couldn't load this notification.")
                    }
                }
            }
        }
    }

    private fun markRead(currentUid: String) {
        viewModelScope.launch { notificationRepository.markNotificationRead(currentUid, notificationId) }
    }

    private companion object {
        const val DETAIL_LOOKUP_LIMIT = 50
    }
}
