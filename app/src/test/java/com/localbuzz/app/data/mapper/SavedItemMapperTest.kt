package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.dto.SavedItemDto
import com.localbuzz.app.domain.model.SavedItemEntityType
import org.junit.Assert.assertThrows
import org.junit.Test

class SavedItemMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = SavedItemDto(id = "event_evt-1", entityType = "event", entityId = "evt-1")
        val domain = dto.toDomain(uid = "uid-1")

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.entityType).isEqualTo(SavedItemEntityType.EVENT)
        assertThat(domain.entityId).isEqualTo("evt-1")
    }

    @Test
    fun `deterministic ID prevents duplicate saves for the same entity`() {
        assertThat(FirestorePaths.savedItemId("event", "evt-1")).isEqualTo(FirestorePaths.savedItemId("event", "evt-1"))
        assertThat(FirestorePaths.savedItemId("event", "evt-1")).isEqualTo("event_evt-1")
    }

    @Test
    fun `create map rejects an entity type outside the allowlist`() {
        assertThrows(IllegalArgumentException::class.java) {
            savedItemCreateMap(SavedItemEntityType.UNKNOWN, "some-id")
        }
    }

    @Test
    fun `create map accepts an allowed entity type`() {
        val map = savedItemCreateMap(SavedItemEntityType.BUSINESS, "biz-1")
        assertThat(map["entityType"]).isEqualTo("business")
        assertThat(map["entityId"]).isEqualTo("biz-1")
    }
}
