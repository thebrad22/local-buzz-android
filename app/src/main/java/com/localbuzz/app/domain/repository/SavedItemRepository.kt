package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import kotlinx.coroutines.flow.Flow

interface SavedItemRepository {
    /** Idempotent — saving the same entity twice is a safe no-op (deterministic document ID). */
    suspend fun saveItem(uid: String, entityType: SavedItemEntityType, entityId: String): DomainResult<Unit>
    suspend fun unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String): DomainResult<Unit>
    fun observeSavedItems(uid: String): Flow<DomainResult<List<SavedItem>>>
}
