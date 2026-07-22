package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.AppNotificationDto
import com.localbuzz.app.domain.model.AppNotification

fun AppNotificationDto.toDomain(uid: String): AppNotification = AppNotification(
    id = id,
    uid = uid,
    schemaVersion = schemaVersion,
    type = type,
    title = title,
    body = body,
    imageUrl = imageUrl,
    deepLink = deepLink,
    data = data,
    readAt = readAt?.toInstant(),
    createdAt = createdAt?.toInstant(),
    expiresAt = expiresAt?.toInstant(),
)

/** The only client-writable field on this entity — everything else is server-created (SECURITY.md). */
fun notificationMarkReadMap(): Map<String, Any?> = mapOf("readAt" to FieldValue.serverTimestamp())
