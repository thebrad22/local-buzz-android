package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class BuzzMessageDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var authorUid: String = "",
    var text: String? = null,
    var imageUrl: String? = null,
    var replyToMessageId: String? = null,
    var reactionCounts: Map<String, Long> = emptyMap(),
    var moderationStatus: String = "approved",
    var moderationLabels: List<String> = emptyList(),
    var createdAt: Timestamp? = null,
    var editedAt: Timestamp? = null,
    var deletedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
