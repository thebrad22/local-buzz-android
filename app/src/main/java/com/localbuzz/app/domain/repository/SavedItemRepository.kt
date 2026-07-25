package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.error.map
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SavedItemRepository {
    /** Idempotent — saving the same entity twice is a safe no-op (deterministic document ID). */
    suspend fun saveItem(uid: String, entityType: SavedItemEntityType, entityId: String): DomainResult<Unit>
    suspend fun unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String): DomainResult<Unit>
    fun observeSavedItems(uid: String): Flow<DomainResult<List<SavedItem>>>
}

/**
 * Derives a single entity's saved state from [SavedItemRepository.observeSavedItems]
 * instead of opening a second Firestore listener per detail screen — a
 * detail screen already needs the full list to render "See all saved" style
 * affordances nowhere yet, but reusing the one listener keeps this cheap
 * even as more screens call it.
 */
fun SavedItemRepository.observeIsSaved(uid: String, entityType: SavedItemEntityType, entityId: String): Flow<DomainResult<Boolean>> =
    observeSavedItems(uid).map { result ->
        result.map { items -> items.any { it.entityType == entityType && it.entityId == entityId } }
    }
