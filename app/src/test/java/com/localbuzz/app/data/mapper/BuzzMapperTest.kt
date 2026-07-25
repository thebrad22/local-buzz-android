package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.BuzzChannelDto
import com.localbuzz.app.data.dto.BuzzMessageDto
import com.localbuzz.app.domain.model.BuzzChannelStatus
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus
import org.junit.Assert.assertThrows
import org.junit.Test

class BuzzMapperTest {

    @Test
    fun `maps a channel DTO to domain`() {
        val dto = BuzzChannelDto(id = "chan-1", name = "Denver, CO — The Buzz", status = "active")
        val domain = dto.toDomain()

        assertThat(domain.id).isEqualTo("chan-1")
        assertThat(domain.status).isEqualTo(BuzzChannelStatus.ACTIVE)
    }

    @Test
    fun `maps a message DTO to domain`() {
        val dto = BuzzMessageDto(id = "msg-1", authorUid = "uid-1", text = "hello", moderationStatus = "approved")
        val domain = dto.toDomain(channelId = "chan-1")

        assertThat(domain.channelId).isEqualTo("chan-1")
        assertThat(domain.moderationStatus).isEqualTo(ModerationStatus.APPROVED)
    }

    @Test
    fun `message create map forces approved moderation status and empty reactions`() {
        val map = buzzMessageCreateMap(authorUid = "uid-1", text = "hello", imageUrl = null, replyToMessageId = null)

        assertThat(map["moderationStatus"]).isEqualTo("approved")
        assertThat(map["reactionCounts"]).isEqualTo(emptyMap<String, Int>())
        assertThat(map["moderationLabels"]).isEqualTo(emptyList<String>())
    }

    @Test
    fun `message create map rejects an empty message with no text and no image`() {
        assertThrows(IllegalArgumentException::class.java) {
            buzzMessageCreateMap(authorUid = "uid-1", text = null, imageUrl = null, replyToMessageId = null)
        }
    }

    @Test
    fun `message create map rejects oversized text`() {
        assertThrows(IllegalArgumentException::class.java) {
            buzzMessageCreateMap(authorUid = "uid-1", text = "x".repeat(1001), imageUrl = null, replyToMessageId = null)
        }
    }

    @Test
    fun `edit map never touches moderation fields`() {
        val map = buzzMessageEditMap("updated text")
        assertThat(map).doesNotContainKey("moderationStatus")
        assertThat(map).containsKey("editedAt")
    }

    @Test
    fun `soft-delete map clears body but is distinguishable from a moderation removal`() {
        val map = buzzMessageSoftDeleteMap()
        assertThat(map["text"]).isNull()
        assertThat(map).doesNotContainKey("moderationStatus")
        assertThat(map).containsKey("deletedAt")
    }

    @Test
    fun `message create map preserves a valid same-channel reply reference`() {
        val map = buzzMessageCreateMap(authorUid = "uid-1", text = "reply text", imageUrl = null, replyToMessageId = "msg-root")
        assertThat(map["replyToMessageId"]).isEqualTo("msg-root")
    }

    @Test
    fun `reaction create map stores the emoji and a server timestamp, nothing else`() {
        val map = buzzReactionCreateMap(BuzzReactionEmoji.HEART)
        assertThat(map["emoji"]).isEqualTo("❤️")
        assertThat(map).containsKey("createdAt")
        assertThat(map.keys).containsExactly("emoji", "createdAt")
    }

    @Test
    fun `a reaction document's id (the reacting uid) is trusted over any stored uid field`() {
        val snapshot = fakeReactionSnapshot(id = "user-42", emoji = "👍")
        val reaction = snapshot.toBuzzReactionOrNull()
        assertThat(reaction?.uid).isEqualTo("user-42")
        assertThat(reaction?.emoji).isEqualTo(BuzzReactionEmoji.THUMBS_UP)
    }

    @Test
    fun `a reaction document with an unrecognized emoji maps to null rather than a fake entry`() {
        val snapshot = fakeReactionSnapshot(id = "user-42", emoji = "not-an-approved-emoji")
        assertThat(snapshot.toBuzzReactionOrNull()).isNull()
    }

    private fun fakeReactionSnapshot(id: String, emoji: String?): com.google.firebase.firestore.DocumentSnapshot {
        val snapshot = org.mockito.kotlin.mock<com.google.firebase.firestore.DocumentSnapshot>()
        org.mockito.kotlin.whenever(snapshot.id).thenReturn(id)
        org.mockito.kotlin.whenever(snapshot.getString("emoji")).thenReturn(emoji)
        org.mockito.kotlin.whenever(snapshot.getTimestamp("createdAt")).thenReturn(null)
        return snapshot
    }
}
