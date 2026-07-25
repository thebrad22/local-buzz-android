package com.localbuzz.app.feature.notifications

import com.localbuzz.app.domain.model.AppNotification

data class NotificationDetailUiState(
    val isLoading: Boolean = true,
    val notification: AppNotification? = null,
    val errorMessage: String? = null,
)

sealed interface NotificationDetailUiAction {
    data object Retry : NotificationDetailUiAction
}
