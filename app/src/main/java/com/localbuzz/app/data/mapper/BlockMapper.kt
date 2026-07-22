package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.BlockDto
import com.localbuzz.app.domain.model.Block

fun BlockDto.toDomain(uid: String): Block = Block(
    uid = uid,
    blockedUid = blockedUid,
    schemaVersion = schemaVersion,
    createdAt = createdAt?.toInstant(),
)

fun blockCreateMap(uid: String, blockedUid: String): Map<String, Any?> {
    require(uid != blockedUid) { "a user cannot block themselves" }
    return mapOf(
        "schemaVersion" to BlockDto.CURRENT_SCHEMA_VERSION,
        "createdAt" to FieldValue.serverTimestamp(),
    )
}
