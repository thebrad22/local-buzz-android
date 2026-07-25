package com.localbuzz.app.feature.notifications

import com.localbuzz.app.core.notifications.NotificationPermissionState
import com.localbuzz.app.domain.model.NotificationPreferences

data class NotificationSettingsUiState(
    val isLoading: Boolean = true,
    val preferences: NotificationPreferences = NotificationPreferences(),
    val permissionState: NotificationPermissionState = NotificationPermissionState.NOT_APPLICABLE,
    val errorMessage: String? = null,
    val transientMessage: String? = null,
)

sealed interface NotificationSettingsUiAction {
    /** [transform] receives the current preferences and returns the updated
     * copy — e.g. `{ copy(savedEventReminders = it) }`. Toggling a
     * preference never triggers an OS permission request — the two are
     * fully independent (spec requirement). */
    data class TogglePreference(val transform: (NotificationPreferences) -> NotificationPreferences) : NotificationSettingsUiAction

    /** Pushed by the Composable whenever it re-reads the real OS permission
     * state (initial composition, and again on every `ON_RESUME` — since the
     * user may have granted/revoked the permission from system Settings
     * while the app was backgrounded). */
    data class PermissionStateChanged(val state: NotificationPermissionState) : NotificationSettingsUiAction
    data object Retry : NotificationSettingsUiAction
    data object TransientMessageShown : NotificationSettingsUiAction
}
