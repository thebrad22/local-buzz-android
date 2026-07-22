package com.localbuzz.app.core.firebase

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FirebaseHealthResponseTest {

    private val validMap: Map<String, Any?> = mapOf(
        "ok" to true,
        "service" to "localbuzz-backend",
        "environment" to "development",
        "version" to "0.1.0",
        "serverTime" to "2026-07-20T00:00:00.000Z",
    )

    @Test
    fun `parses a well-formed response`() {
        val response = parseHealthResponse(validMap)
        assertThat(response).isEqualTo(
            FirebaseHealthResponse(
                ok = true,
                service = "localbuzz-backend",
                environment = "development",
                version = "0.1.0",
                serverTime = "2026-07-20T00:00:00.000Z",
            ),
        )
    }

    @Test
    fun `returns null when a field is missing`() {
        val response = parseHealthResponse(validMap - "version")
        assertThat(response).isNull()
    }

    @Test
    fun `returns null when a field has the wrong type`() {
        val response = parseHealthResponse(validMap + ("ok" to "true"))
        assertThat(response).isNull()
    }

    @Test
    fun `returns null for non-map input`() {
        assertThat(parseHealthResponse(null)).isNull()
        assertThat(parseHealthResponse("not a map")).isNull()
        assertThat(parseHealthResponse(42)).isNull()
    }
}
