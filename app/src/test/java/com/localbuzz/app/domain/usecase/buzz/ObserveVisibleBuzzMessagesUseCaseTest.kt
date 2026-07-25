package com.localbuzz.app.domain.usecase.buzz

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Block
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzMessagePage
import com.localbuzz.app.domain.model.BuzzModerationCheckResult
import com.localbuzz.app.domain.model.BuzzReaction
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus
import com.localbuzz.app.domain.repository.BlockRepository
import com.localbuzz.app.domain.repository.BuzzRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ObserveVisibleBuzzMessagesUseCaseTest {

    private fun message(id: String, authorUid: String) = BuzzMessage(
        id = id, channelId = "chan-1", schemaVersion = 1, authorUid = authorUid, text = "hi",
        imageUrl = null, replyToMessageId = null, reactionCounts = emptyMap(),
        moderationStatus = ModerationStatus.APPROVED, moderationLabels = emptyList(),
        createdAt = Instant.EPOCH, editedAt = null, deletedAt = null,
    )

    private class FakeBuzzRepository(private val page: BuzzMessagePage) : BuzzRepository {
        override suspend fun getChannel(channelId: String): DomainResult<BuzzChannel> = error("not needed")
        override suspend fun findNearestChannels(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = error("not needed")
        override fun observeMessages(channelId: String, limit: Int): Flow<DomainResult<BuzzMessagePage>> = flowOf(DomainResult.Success(page))
        override suspend fun getOlderMessages(channelId: String, beforeCreatedAt: Instant, limit: Int): DomainResult<List<BuzzMessage>> = error("not needed")
        override suspend fun getReplies(channelId: String, rootMessageId: String): DomainResult<List<BuzzMessage>> = error("not needed")
        override suspend fun getMessage(channelId: String, messageId: String): DomainResult<BuzzMessage> = error("not needed")
        override suspend fun sendMessage(channelId: String, authorUid: String, text: String?, imageUrl: String?, replyToMessageId: String?) = error("not needed")
        override suspend fun sendMessageWithOptionalImage(channelId: String, authorUid: String, text: String?, localImageUri: android.net.Uri?, replyToMessageId: String?, onUploadProgress: (Float) -> Unit) = error("not needed")
        override suspend fun editMessage(channelId: String, messageId: String, text: String): DomainResult<Unit> = error("not needed")
        override suspend fun softDeleteMessage(channelId: String, messageId: String): DomainResult<Unit> = error("not needed")
        override fun observeReactions(channelId: String, messageId: String): Flow<DomainResult<List<BuzzReaction>>> = error("not needed")
        override suspend fun setReaction(channelId: String, messageId: String, uid: String, emoji: BuzzReactionEmoji): DomainResult<Unit> = error("not needed")
        override suspend fun removeReaction(channelId: String, messageId: String, uid: String): DomainResult<Unit> = error("not needed")
        override suspend fun requestModerationCheck(channelId: String, messageId: String): DomainResult<BuzzModerationCheckResult> = error("not needed")
        override suspend fun setModerationStatus(channelId: String, messageId: String, status: ModerationStatus): DomainResult<Unit> = error("not needed")
        override suspend fun addModerationLabel(channelId: String, messageId: String, label: String): DomainResult<Unit> = error("not needed")
    }

    private class FakeBlockRepository(private val blocked: List<Block>) : BlockRepository {
        override suspend fun blockUser(uid: String, blockedUid: String): DomainResult<Unit> = error("not needed")
        override suspend fun unblockUser(uid: String, blockedUid: String): DomainResult<Unit> = error("not needed")
        override fun observeBlockedUsers(uid: String): Flow<DomainResult<List<Block>>> = flowOf(DomainResult.Success(blocked))
    }

    @Test
    fun `filters out messages authored by a blocked user`() = runTest {
        val messages = listOf(message("msg-1", "user-1"), message("msg-2", "user-2"))
        val blocked = listOf(Block(uid = "me", blockedUid = "user-2", schemaVersion = 1, createdAt = null))
        val useCase = ObserveVisibleBuzzMessagesUseCase(
            FakeBuzzRepository(BuzzMessagePage(messages, isFromCache = false)),
            FakeBlockRepository(blocked),
        )

        val result = useCase("chan-1", uid = "me").first()

        assertThat(result).isInstanceOf(DomainResult.Success::class.java)
        val visible = (result as DomainResult.Success).value.messages
        assertThat(visible.map { it.id }).containsExactly("msg-1")
    }

    @Test
    fun `keeps every message when nothing is blocked`() = runTest {
        val messages = listOf(message("msg-1", "user-1"), message("msg-2", "user-2"))
        val useCase = ObserveVisibleBuzzMessagesUseCase(
            FakeBuzzRepository(BuzzMessagePage(messages, isFromCache = false)),
            FakeBlockRepository(emptyList()),
        )

        val result = (useCase("chan-1", uid = "me").first() as DomainResult.Success).value
        assertThat(result.messages).hasSize(2)
    }

    @Test
    fun `preserves isFromCache from the underlying page`() = runTest {
        val useCase = ObserveVisibleBuzzMessagesUseCase(
            FakeBuzzRepository(BuzzMessagePage(emptyList(), isFromCache = true)),
            FakeBlockRepository(emptyList()),
        )
        val result = (useCase("chan-1", uid = "me").first() as DomainResult.Success).value
        assertThat(result.isFromCache).isTrue()
    }

    @Test
    fun `a signed-out caller sees every message (no block list to check)`() = runTest {
        val messages = listOf(message("msg-1", "user-1"))
        val useCase = ObserveVisibleBuzzMessagesUseCase(
            FakeBuzzRepository(BuzzMessagePage(messages, isFromCache = false)),
            FakeBlockRepository(emptyList()),
        )
        val result = (useCase("chan-1", uid = null).first() as DomainResult.Success).value
        assertThat(result.messages).hasSize(1)
    }

    @Test
    fun `a repository failure passes through unchanged`() = runTest {
        val failing = object : BuzzRepository by FakeBuzzRepository(BuzzMessagePage(emptyList(), false)) {
            override fun observeMessages(channelId: String, limit: Int): Flow<DomainResult<BuzzMessagePage>> =
                flowOf(DomainResult.Failure(DomainError.Offline))
        }
        val useCase = ObserveVisibleBuzzMessagesUseCase(failing, FakeBlockRepository(emptyList()))
        val result = useCase("chan-1", uid = "me").first()
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.Offline))
    }
}
