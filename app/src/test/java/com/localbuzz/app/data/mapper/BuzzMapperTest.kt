package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.BuzzChannelDto
import com.localbuzz.app.data.dto.BuzzMessageDto
import com.localbuzz.app.domain.model.BuzzChannelStatus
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
}
