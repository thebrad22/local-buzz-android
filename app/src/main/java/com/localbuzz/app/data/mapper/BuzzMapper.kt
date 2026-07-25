package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.BuzzChannelDto
import com.localbuzz.app.data.dto.BuzzMessageDto
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzChannelStatus
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzReaction
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus

fun BuzzChannelDto.toDomain(): BuzzChannel = BuzzChannel(
    id = id,
    schemaVersion = schemaVersion,
    name = name,
    locationLabel = locationLabel,
    city = city,
    state = state,
    country = country,
    center = center?.toGeoLocation(),
    geohash = geohash,
    radiusMiles = radiusMiles?.toInt(),
    status = BuzzChannelStatus.fromValue(status),
    slowModeSeconds = slowModeSeconds.toInt(),
    minimumAccountAgeHours = minimumAccountAgeHours.toInt(),
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
)

fun BuzzMessageDto.toDomain(channelId: String): BuzzMessage = BuzzMessage(
    id = id,
    channelId = channelId,
    schemaVersion = schemaVersion,
    authorUid = authorUid,
    text = text,
    imageUrl = imageUrl,
    replyToMessageId = replyToMessageId,
    reactionCounts = reactionCounts.mapValues { it.value.toInt() },
    moderationStatus = ModerationStatus.fromValue(moderationStatus),
    moderationLabels = moderationLabels,
    createdAt = createdAt?.toInstant(),
    editedAt = editedAt?.toInstant(),
    deletedAt = deletedAt?.toInstant(),
)

/**
 * Author-as-self message create. `moderationStatus`/`moderationLabels`/
 * `reactionCounts` are always forced to their safe defaults — never taken
 * from caller input (SECURITY.md). [replyToMessageId] must belong to the
 * same channel; validating that requires a lookup, so it's enforced in the
 * repository, not this pure mapper.
 */
fun buzzMessageCreateMap(authorUid: String, text: String?, imageUrl: String?, replyToMessageId: String?): Map<String, Any?> {
    require(!text.isNullOrBlank() || imageUrl != null) { "a message needs text or an image" }
    require((text?.length ?: 0) <= BuzzMessage.MAX_TEXT_LENGTH) {
        "text must be at most ${BuzzMessage.MAX_TEXT_LENGTH} characters"
    }

    return mapOf(
        "schemaVersion" to BuzzMessageDto.CURRENT_SCHEMA_VERSION,
        "authorUid" to authorUid,
        "text" to text,
        "imageUrl" to imageUrl,
        "replyToMessageId" to replyToMessageId,
        "reactionCounts" to emptyMap<String, Int>(),
        "moderationStatus" to ModerationStatus.APPROVED.value,
        "moderationLabels" to emptyList<String>(),
        "createdAt" to FieldValue.serverTimestamp(),
        "editedAt" to null,
        "deletedAt" to null,
    )
}

/** Author-only text edit, within [BuzzMessage.EDIT_WINDOW_MINUTES] of [BuzzMessage.createdAt] — enforced by rules, not here. */
fun buzzMessageEditMap(text: String): Map<String, Any?> {
    require(text.isNotBlank() && text.length <= BuzzMessage.MAX_TEXT_LENGTH) {
        "text must be 1..${BuzzMessage.MAX_TEXT_LENGTH} characters"
    }
    return mapOf("text" to text, "editedAt" to FieldValue.serverTimestamp())
}

/** Soft-delete — retains author/timestamps for thread continuity, clears the body. */
fun buzzMessageSoftDeleteMap(): Map<String, Any?> = mapOf(
    "text" to null,
    "imageUrl" to null,
    "deletedAt" to FieldValue.serverTimestamp(),
)

/**
 * `buzzChannels/{channelId}/messages/{messageId}/reactions/{uid}`
 * (BUZZ.md §2) — [DocumentSnapshot.getId] is the reacting user's uid by
 * construction (`setReaction`/`removeReaction` always target
 * `.document(uid)`), so it's read directly rather than trusting a stored
 * `uid` field that could in theory drift from the document's real owner.
 */
fun DocumentSnapshot.toBuzzReactionOrNull(): BuzzReaction? {
    val emoji = BuzzReactionEmoji.fromEmoji(getString("emoji")) ?: return null
    return BuzzReaction(
        uid = id,
        emoji = emoji,
        createdAt = getTimestamp("createdAt")?.toInstant(),
    )
}

fun buzzReactionCreateMap(emoji: BuzzReactionEmoji): Map<String, Any?> = mapOf(
    "emoji" to emoji.emoji,
    "createdAt" to FieldValue.serverTimestamp(),
)
