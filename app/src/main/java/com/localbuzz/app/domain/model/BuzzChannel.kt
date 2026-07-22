package com.localbuzz.app.domain.model

import java.time.Instant

enum class BuzzChannelStatus(val value: String) {
    ACTIVE("active"), READ_ONLY("read_only"), ARCHIVED("archived"), SUSPENDED("suspended"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * `buzzChannels/{channelId}` — read-only from the client. Channel creation
 * and every configuration field ([slowModeSeconds], [minimumAccountAgeHours],
 * [status]) are admin/server-only (SECURITY.md); there is no client create
 * map for this entity.
 */
data class BuzzChannel(
    val id: String,
    val schemaVersion: Int,
    val name: String,
    val locationLabel: String?,
    val city: String?,
    val state: String?,
    val country: String?,
    val center: GeoLocation?,
    val geohash: String?,
    val radiusMiles: Int?,
    val status: BuzzChannelStatus,
    val slowModeSeconds: Int,
    val minimumAccountAgeHours: Int,
    val createdAt: Instant?,
    val updatedAt: Instant?,
)
