package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Block
import kotlinx.coroutines.flow.Flow

interface BlockRepository {
    suspend fun blockUser(uid: String, blockedUid: String): DomainResult<Unit>
    suspend fun unblockUser(uid: String, blockedUid: String): DomainResult<Unit>
    fun observeBlockedUsers(uid: String): Flow<DomainResult<List<Block>>>
}
