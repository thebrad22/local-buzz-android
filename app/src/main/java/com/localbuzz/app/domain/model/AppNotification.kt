package com.localbuzz.app.domain.model

import java.time.Instant

/**
 * `notifications/{uid}/items/{notificationId}` — server-created only; the
 * owner may read and update `readAt`, nothing else (SECURITY.md). There is
 * no client create map for this entity.
 */
data class AppNotification(
    val id: String,
    val uid: String,
    val schemaVersion: Int,
    val type: String,
    val title: String,
    val body: String?,
    val imageUrl: String?,
    val deepLink: String?,
    val data: Map<String, String>,
    val readAt: Instant?,
    val createdAt: Instant?,
    val expiresAt: Instant?,
)
