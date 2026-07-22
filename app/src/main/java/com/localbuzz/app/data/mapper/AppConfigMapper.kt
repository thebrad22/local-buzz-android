package com.localbuzz.app.data.mapper

import com.google.firebase.Timestamp
import com.localbuzz.app.domain.model.AppConfig

/**
 * [AppConfig] deliberately has no DTO/POJO class — its shape is a generic
 * bag of server-defined values (see the domain model's doc comment), which
 * doesn't fit Firestore's reflection-based `toObject()` mapping. This reads
 * directly from a `DocumentSnapshot`'s raw `data` map instead.
 */
fun appConfigFromRawData(id: String, data: Map<String, Any?>): AppConfig {
    val schemaVersion = (data["schemaVersion"] as? Long)?.toInt() ?: 1
    val updatedAt = (data["updatedAt"] as? Timestamp)?.toInstant()
    val values = data - setOf("schemaVersion", "updatedAt")
    return AppConfig(id = id, schemaVersion = schemaVersion, values = values, updatedAt = updatedAt)
}
