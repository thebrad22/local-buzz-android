package com.localbuzz.app.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AppNotification
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * `NotificationRepository` (`domain/repository/`, off-limits to this chunk)
 * exposes exactly two methods — `observeNotifications(uid, limit)` and
 * `markNotificationRead(uid, id)` — so three product requirements are
 * implemented as documented workarounds rather than real backend
 * interactions, all flagged in `feature/notifications/INTEGRATION_REQUIREMENTS.md`:
 *
 * - **"Mark unread"**: `firestore.rules` only allows updating the `readAt`
 *   field, so setting it back to `null` is architecturally possible, but
 *   there is no repository method for it. Implemented here as a
 *   client-side-only UI override ([locallyMarkedUnreadIds]) layered over the
 *   real `readAt` value from the stream — a real fix needs
 *   `NotificationRepository.markNotificationUnread(uid, notificationId)`.
 * - **"Dismiss"**: `reports`-style `create/delete: if false` on this
 *   collection means real deletion isn't possible from the client at all —
 *   this is a legitimate permanent design given the rules (not a stopgap),
 *   implemented as a client-side-only session dismissal ([dismissedIds]).
 * - **Pagination**: no cursor exists on `observeNotifications`, only a
 *   `limit`. "Load more" bumps [limit] and resubscribes — bounded local
 *   re-slicing, the same pattern `HomeViewModel`/`GeoQueryExecutor` already
 *   use for Home's feed (`HOME_FEED.md` §8).
 */
@HiltViewModel
class NotificationCenterViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(NotificationCenterUiState())
    val uiState: StateFlow<NotificationCenterUiState> = _uiState.asStateFlow()

    private var subscriptionJob: Job? = null
    private var limit = INITIAL_LIMIT
    private var locallyMarkedUnreadIds: Set<String> = emptySet()
    private var dismissedIds: Set<String> = emptySet()
    private var lastFetchSize = 0

    init {
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Sign in to see your notifications.") }
        } else {
            subscribe(uid)
        }
    }

    fun onAction(action: NotificationCenterUiAction) {
        when (action) {
            is NotificationCenterUiAction.Open -> markRead(action.notification.id)
            is NotificationCenterUiAction.MarkRead -> markRead(action.notificationId)
            is NotificationCenterUiAction.MarkUnread -> markUnreadLocally(action.notificationId)
            is NotificationCenterUiAction.Dismiss -> dismiss(action.notificationId)
            NotificationCenterUiAction.MarkAllRead -> markAllRead()
            NotificationCenterUiAction.LoadMore -> loadMore()
            NotificationCenterUiAction.Retry -> uid?.let { subscribe(it) }
            NotificationCenterUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun subscribe(currentUid: String) {
        subscriptionJob?.cancel()
        _uiState.update { it.copy(isLoading = it.entries.isEmpty(), isLoadingMore = it.entries.isNotEmpty()) }
        subscriptionJob = viewModelScope.launch {
            notificationRepository.observeNotifications(currentUid, limit).collect { result ->
                when (result) {
                    is DomainResult.Success -> applyNotifications(result.value)
                    is DomainResult.Failure -> _uiState.update {
                        it.copy(isLoading = false, isLoadingMore = false, errorMessage = "Couldn't load your notifications.")
                    }
                }
            }
        }
    }

    private fun applyNotifications(notifications: List<AppNotification>) {
        lastFetchSize = notifications.size
        val visible = notifications.filterNot { it.id in dismissedIds }
        val entries = visible.map { notification ->
            val isRead = notification.readAt != null && notification.id !in locallyMarkedUnreadIds
            NotificationCenterEntry(notification, isRead)
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                isLoadingMore = false,
                entries = entries,
                canLoadMore = lastFetchSize >= limit,
                errorMessage = null,
            )
        }
    }

    private fun loadMore() {
        val currentUid = uid ?: return
        if (uiState.value.isLoadingMore || !uiState.value.canLoadMore) return
        limit += LOAD_MORE_STEP
        subscribe(currentUid)
    }

    private fun markRead(notificationId: String) {
        val currentUid = uid ?: return
        locallyMarkedUnreadIds = locallyMarkedUnreadIds - notificationId
        _uiState.update { state ->
            state.copy(entries = state.entries.map { if (it.notification.id == notificationId) it.copy(isRead = true) else it })
        }
        viewModelScope.launch {
            val result = notificationRepository.markNotificationRead(currentUid, notificationId)
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(transientMessage = "Couldn't update — try again.") }
            }
        }
    }

    /** Client-side-only — see class doc comment. Never calls the repository,
     * since there's no `markNotificationUnread` method to call. */
    private fun markUnreadLocally(notificationId: String) {
        locallyMarkedUnreadIds = locallyMarkedUnreadIds + notificationId
        _uiState.update { state ->
            state.copy(entries = state.entries.map { if (it.notification.id == notificationId) it.copy(isRead = false) else it })
        }
    }

    /** Client-side-only session dismissal — see class doc comment. */
    private fun dismiss(notificationId: String) {
        dismissedIds = dismissedIds + notificationId
        _uiState.update { state -> state.copy(entries = state.entries.filterNot { it.notification.id == notificationId }) }
    }

    private fun markAllRead() {
        val currentUid = uid ?: return
        val unreadIds = uiState.value.entries.filterNot { it.isRead }.map { it.notification.id }
        if (unreadIds.isEmpty()) return
        locallyMarkedUnreadIds = emptySet()
        _uiState.update { state -> state.copy(entries = state.entries.map { it.copy(isRead = true) }) }
        viewModelScope.launch {
            val anyFailed = coroutineScope {
                unreadIds.map { id -> async { notificationRepository.markNotificationRead(currentUid, id) } }
                    .map { it.await() }
                    .any { it is DomainResult.Failure }
            }
            if (anyFailed) {
                _uiState.update { it.copy(transientMessage = "Some notifications couldn't be updated.") }
            }
        }
    }

    private companion object {
        const val INITIAL_LIMIT = 20
        const val LOAD_MORE_STEP = 20
    }
}
