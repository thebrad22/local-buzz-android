package com.localbuzz.app.domain.model

import java.time.Instant

enum class FcmPlatform(val value: String) {
    ANDROID("android"), IOS("ios"), WEB("web"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/** `fcmTokens/{uid}/tokens/{tokenId}` — owner-only create/read/update/delete (SECURITY.md). */
data class FcmTokenInfo(
    val id: String,
    val uid: String,
    val schemaVersion: Int,
    val token: String,
    val platform: FcmPlatform,
    val appVersion: String?,
    val deviceLabel: String?,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val lastSeenAt: Instant?,
)
