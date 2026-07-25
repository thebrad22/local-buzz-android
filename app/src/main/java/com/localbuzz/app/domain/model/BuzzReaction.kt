package com.localbuzz.app.domain.model

import java.time.Instant

/**
 * The small, approved reaction set (BUZZ.md §2) — deliberately closed, not
 * an arbitrary string, so both `firestore.rules` (once
 * `INTEGRATION_REQUIREMENTS.md`'s rule change lands) and this client can
 * validate membership instead of trusting free-form input.
 */
enum class BuzzReactionEmoji(val emoji: String) {
    THUMBS_UP("👍"),
    HEART("❤️"),
    LAUGH("😂"),
    WOW("😮"),
    SAD("😢"),
    CELEBRATE("🎉"),
    ;

    companion object {
        fun fromEmoji(value: String?): BuzzReactionEmoji? = entries.firstOrNull { it.emoji == value }
    }
}

/**
 * `buzzChannels/{channelId}/messages/{messageId}/reactions/{uid}` — one
 * document per user per message, document ID equal to [uid] (BUZZ.md §2).
 * Counts are never trusted from a stored aggregate field; they're always
 * derived by observing the real documents in this subcollection.
 */
data class BuzzReaction(
    val uid: String,
    val emoji: BuzzReactionEmoji,
    val createdAt: Instant?,
)

/** A single emoji's live tally, plus whether the current user is the one who cast it. */
data class BuzzReactionSummary(
    val emoji: BuzzReactionEmoji,
    val count: Int,
    val reactedByMe: Boolean,
)

fun List<BuzzReaction>.summarize(myUid: String?): List<BuzzReactionSummary> =
    groupBy { it.emoji }
        .map { (emoji, reactions) ->
            BuzzReactionSummary(
                emoji = emoji,
                count = reactions.size,
                reactedByMe = myUid != null && reactions.any { it.uid == myUid },
            )
        }
        .filter { it.count > 0 }
        .sortedByDescending { it.count }
