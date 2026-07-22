package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.AppNotificationDto
import org.junit.Test

class AppNotificationMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = AppNotificationDto(id = "notif-1", type = "saved_event_reminder", title = "Starting soon")
        val domain = dto.toDomain(uid = "uid-1")

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.title).isEqualTo("Starting soon")
    }

    @Test
    fun `mark-read map only ever contains readAt`() {
        val map = notificationMarkReadMap()
        assertThat(map.keys).containsExactly("readAt")
    }
}
