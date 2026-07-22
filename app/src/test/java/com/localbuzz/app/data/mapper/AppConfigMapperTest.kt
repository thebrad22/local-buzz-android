package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.Timestamp
import org.junit.Test

class AppConfigMapperTest {

    @Test
    fun `extracts schemaVersion and updatedAt, leaving the rest as values`() {
        val now = Timestamp.now()
        val raw = mapOf(
            "schemaVersion" to 2L,
            "updatedAt" to now,
            "categories" to listOf("food", "music"),
        )

        val config = appConfigFromRawData("categories-v1", raw)

        assertThat(config.id).isEqualTo("categories-v1")
        assertThat(config.schemaVersion).isEqualTo(2)
        assertThat(config.updatedAt).isEqualTo(now.toInstant())
        assertThat(config.values).containsExactly("categories", listOf("food", "music"))
    }

    @Test
    fun `defaults schemaVersion to 1 when missing`() {
        val config = appConfigFromRawData("doc-1", emptyMap())
        assertThat(config.schemaVersion).isEqualTo(1)
        assertThat(config.updatedAt).isNull()
    }
}
