package com.localbuzz.app.domain.usecase.buzz

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzChannelStatus
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzMessagePage
import com.localbuzz.app.domain.model.BuzzModerationCheckResult
import com.localbuzz.app.domain.model.BuzzReaction
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.ModerationStatus
import com.localbuzz.app.domain.repository.BuzzRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ResolveNearestBuzzChannelUseCaseTest {

    private fun channel(id: String) = BuzzChannel(
        id = id, schemaVersion = 1, name = "Denver, CO — The Buzz", locationLabel = "Denver, CO",
        city = "Denver", state = "CO", country = "US", center = null, geohash = null, radiusMiles = 50,
        status = BuzzChannelStatus.ACTIVE, slowModeSeconds = 0, minimumAccountAgeHours = 0,
        createdAt = null, updatedAt = null,
    )

    private class FakeBuzzRepository(private val result: DomainResult<List<BuzzChannel>>) : BuzzRepository {
        override suspend fun getChannel(channelId: String): DomainResult<BuzzChannel> = error("not needed")
        override suspend fun findNearestChannels(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = result
        override fun observeMessages(channelId: String, limit: Int): Flow<DomainResult<BuzzMessagePage>> = error("not needed")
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

    private val center = GeoLocation(39.7392, -104.9903)

    @Test
    fun `resolves to the nearest channel when one is found`() = runTest {
        val useCase = ResolveNearestBuzzChannelUseCase(FakeBuzzRepository(DomainResult.Success(listOf(channel("chan-1")))))
        val result = useCase(center)
        assertThat(result).isEqualTo(DomainResult.Success(channel("chan-1")))
    }

    @Test
    fun `maps an empty result to NotFound rather than a fabricated channel`() = runTest {
        val useCase = ResolveNearestBuzzChannelUseCase(FakeBuzzRepository(DomainResult.Success(emptyList())))
        val result = useCase(center)
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotFound))
    }

    @Test
    fun `propagates a repository failure unchanged`() = runTest {
        val useCase = ResolveNearestBuzzChannelUseCase(FakeBuzzRepository(DomainResult.Failure(DomainError.Offline)))
        val result = useCase(center)
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.Offline))
    }
}
