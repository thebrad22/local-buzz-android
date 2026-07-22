package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.FcmTokenInfoDto
import com.localbuzz.app.domain.model.FcmPlatform
import com.localbuzz.app.domain.model.FcmTokenInfo

fun FcmTokenInfoDto.toDomain(uid: String): FcmTokenInfo = FcmTokenInfo(
    id = id,
    uid = uid,
    schemaVersion = schemaVersion,
    token = token,
    platform = FcmPlatform.fromValue(platform),
    appVersion = appVersion,
    deviceLabel = deviceLabel,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    lastSeenAt = lastSeenAt?.toInstant(),
)

fun fcmTokenCreateMap(token: String, platform: FcmPlatform, appVersion: String?, deviceLabel: String?): Map<String, Any?> {
    require(token.isNotBlank()) { "token must not be blank" }
    return mapOf(
        "schemaVersion" to FcmTokenInfoDto.CURRENT_SCHEMA_VERSION,
        "token" to token,
        "platform" to platform.value,
        "appVersion" to appVersion,
        "deviceLabel" to deviceLabel,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "lastSeenAt" to FieldValue.serverTimestamp(),
    )
}

fun fcmTokenTouchLastSeenMap(): Map<String, Any?> = mapOf(
    "lastSeenAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
)
