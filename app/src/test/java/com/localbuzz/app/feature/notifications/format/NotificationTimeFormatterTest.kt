package com.localbuzz.app.feature.notifications.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class NotificationTimeFormatterTest {

    private val now = Instant.parse("2026-07-24T20:00:00Z")

    @Test
    fun `null createdAt formats as empty string`() {
        assertThat(NotificationTimeFormatter.format(null, now, ZoneOffset.UTC)).isEmpty()
    }

    @Test
    fun `just now for under a minute`() {
        val createdAt = now.minus(Duration.ofSeconds(30))
        assertThat(NotificationTimeFormatter.format(createdAt, now, ZoneOffset.UTC)).isEqualTo("Just now")
    }

    @Test
    fun `minutes ago for under an hour`() {
        val createdAt = now.minus(Duration.ofMinutes(12))
        assertThat(NotificationTimeFormatter.format(createdAt, now, ZoneOffset.UTC)).isEqualTo("12m ago")
    }

    @Test
    fun `hours ago for under a day`() {
        val createdAt = now.minus(Duration.ofHours(5))
        assertThat(NotificationTimeFormatter.format(createdAt, now, ZoneOffset.UTC)).isEqualTo("5h ago")
    }

    @Test
    fun `days ago for under a week`() {
        val createdAt = now.minus(Duration.ofDays(3))
        assertThat(NotificationTimeFormatter.format(createdAt, now, ZoneOffset.UTC)).isEqualTo("3d ago")
    }

    @Test
    fun `a future createdAt (clock skew) formats as Just now instead of a negative duration`() {
        val createdAt = now.plus(Duration.ofMinutes(5))
        assertThat(NotificationTimeFormatter.format(createdAt, now, ZoneOffset.UTC)).isEqualTo("Just now")
    }
}
