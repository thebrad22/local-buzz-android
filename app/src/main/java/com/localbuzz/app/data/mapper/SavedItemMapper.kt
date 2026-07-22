package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.dto.SavedItemDto
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType

fun SavedItemDto.toDomain(uid: String): SavedItem = SavedItem(
    id = id,
    uid = uid,
    schemaVersion = schemaVersion,
    entityType = SavedItemEntityType.fromValue(entityType),
    entityId = entityId,
    createdAt = createdAt?.toInstant(),
)

/** [FirestorePaths.savedItemId] must be used as the document ID for this map — see `DATA_MODEL.md`. */
fun savedItemCreateMap(entityType: SavedItemEntityType, entityId: String): Map<String, Any?> {
    require(entityType != SavedItemEntityType.UNKNOWN) { "entityType must be one of ${SavedItemEntityType.ALLOWED_VALUES}" }
    return mapOf(
        "schemaVersion" to SavedItemDto.CURRENT_SCHEMA_VERSION,
        "entityType" to entityType.value,
        "entityId" to entityId,
        "createdAt" to FieldValue.serverTimestamp(),
    )
}
