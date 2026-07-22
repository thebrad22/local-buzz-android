package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import kotlinx.coroutines.flow.Flow

interface BuzzRepository {
    suspend fun getChannel(channelId: String): DomainResult<BuzzChannel>

    /** Newest-last, real-time — see APP_SPEC.md §4.3. */
    fun observeMessages(channelId: String, limit: Int = 50): Flow<DomainResult<List<BuzzMessage>>>

    suspend fun sendMessage(
        channelId: String,
        authorUid: String,
        text: String?,
        imageUrl: String?,
        replyToMessageId: String?,
    ): DomainResult<String>

    suspend fun editMessage(channelId: String, messageId: String, text: String): DomainResult<Unit>
    suspend fun softDeleteMessage(channelId: String, messageId: String): DomainResult<Unit>
}
