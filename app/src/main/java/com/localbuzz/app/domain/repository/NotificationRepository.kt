package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AppNotification
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    /** Newest-first, real-time — feeds a notification-center badge/list. */
    fun observeNotifications(uid: String, limit: Int = 50): Flow<DomainResult<List<AppNotification>>>
    suspend fun markNotificationRead(uid: String, notificationId: String): DomainResult<Unit>
}
