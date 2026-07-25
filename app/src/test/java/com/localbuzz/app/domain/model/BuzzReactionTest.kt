package com.localbuzz.app.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BuzzReactionTest {

    @Test
    fun `summarize groups reactions by emoji and counts them`() {
        val reactions = listOf(
            BuzzReaction("uid-1", BuzzReactionEmoji.THUMBS_UP, null),
            BuzzReaction("uid-2", BuzzReactionEmoji.THUMBS_UP, null),
            BuzzReaction("uid-3", BuzzReactionEmoji.HEART, null),
        )

        val summary = reactions.summarize(myUid = null)

        assertThat(summary).hasSize(2)
        assertThat(summary.first { it.emoji == BuzzReactionEmoji.THUMBS_UP }.count).isEqualTo(2)
        assertThat(summary.first { it.emoji == BuzzReactionEmoji.HEART }.count).isEqualTo(1)
    }

    @Test
    fun `summarize marks reactedByMe true only for the current user's own reaction`() {
        val reactions = listOf(
            BuzzReaction("uid-1", BuzzReactionEmoji.THUMBS_UP, null),
            BuzzReaction("uid-2", BuzzReactionEmoji.THUMBS_UP, null),
        )

        val summary = reactions.summarize(myUid = "uid-2")

        assertThat(summary.single().reactedByMe).isTrue()
    }

    @Test
    fun `summarize marks reactedByMe false when the caller has no uid`() {
        val reactions = listOf(BuzzReaction("uid-1", BuzzReactionEmoji.THUMBS_UP, null))
        assertThat(reactions.summarize(myUid = null).single().reactedByMe).isFalse()
    }

    @Test
    fun `summarize orders by descending count`() {
        val reactions = listOf(
            BuzzReaction("uid-1", BuzzReactionEmoji.SAD, null),
            BuzzReaction("uid-2", BuzzReactionEmoji.CELEBRATE, null),
            BuzzReaction("uid-3", BuzzReactionEmoji.CELEBRATE, null),
            BuzzReaction("uid-4", BuzzReactionEmoji.CELEBRATE, null),
        )

        val summary = reactions.summarize(myUid = null)

        assertThat(summary.first().emoji).isEqualTo(BuzzReactionEmoji.CELEBRATE)
    }

    @Test
    fun `summarize of an empty list is empty`() {
        assertThat(emptyList<BuzzReaction>().summarize(myUid = "uid-1")).isEmpty()
    }

    @Test
    fun `fromEmoji resolves a known emoji and rejects an unknown one`() {
        assertThat(BuzzReactionEmoji.fromEmoji("👍")).isEqualTo(BuzzReactionEmoji.THUMBS_UP)
        assertThat(BuzzReactionEmoji.fromEmoji("🚀")).isNull()
        assertThat(BuzzReactionEmoji.fromEmoji(null)).isNull()
    }
}
