package com.localbuzz.app.feature.notifications

import com.localbuzz.app.domain.model.AppNotification

/**
 * One rendered notification-center row. [isRead] folds together the real
 * `readAt` value from Firestore with the client-side-only "mark unread"
 * override (`locallyMarkedUnreadIds` in [NotificationCenterUiState]) — see
 * `NotificationCenterViewModel`'s doc comment for why "mark unread" can't be
 * a real write yet.
 */
data class NotificationCenterEntry(
    val notification: AppNotification,
    val isRead: Boolean,
)

data class NotificationCenterUiState(
    val isLoading: Boolean = true,
    val entries: List<NotificationCenterEntry> = emptyList(),
    val errorMessage: String? = null,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true,
    val transientMessage: String? = null,
) {
    val hasUnread: Boolean get() = entries.any { !it.isRead }
}

sealed interface NotificationCenterUiAction {
    /** Marks the tapped notification read (fire-and-forget); the actual
     * deep-link navigation is resolved and performed by the Composable,
     * which has the `onOpenX` navigation callbacks this ViewModel
     * deliberately never holds (matching `HomeViewModel`/`SavedViewModel`'s
     * existing "navigation is the Composable's job" convention). */
    data class Open(val notification: AppNotification) : NotificationCenterUiAction
    data class MarkRead(val notificationId: String) : NotificationCenterUiAction

    /** Client-side-only UI override — see `NotificationCenterViewModel`. */
    data class MarkUnread(val notificationId: String) : NotificationCenterUiAction

    /** Client-side-only session dismissal — see `NotificationCenterViewModel`. */
    data class Dismiss(val notificationId: String) : NotificationCenterUiAction
    data object MarkAllRead : NotificationCenterUiAction
    data object LoadMore : NotificationCenterUiAction
    data object Retry : NotificationCenterUiAction
    data object TransientMessageShown : NotificationCenterUiAction
}
