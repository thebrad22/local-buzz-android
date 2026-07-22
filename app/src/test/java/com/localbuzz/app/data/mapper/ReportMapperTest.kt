package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.ReportDto
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.ReportStatus
import org.junit.Assert.assertThrows
import org.junit.Test

class ReportMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = ReportDto(id = "rep-1", reporterUid = "uid-1", entityType = "buzz_message", reason = "Spam")
        val domain = dto.toDomain()

        assertThat(domain.entityType).isEqualTo(ReportEntityType.BUZZ_MESSAGE)
        assertThat(domain.status).isEqualTo(ReportStatus.PENDING)
    }

    @Test
    fun `create map forces pending status and never includes triage fields`() {
        val map = reportCreateMap(
            reporterUid = "uid-1", entityType = ReportEntityType.USER, entityId = "uid-2", reason = "Harassment", details = null,
        )
        assertThat(map["status"]).isEqualTo("pending")
        assertThat(map["assignedModeratorUid"]).isNull()
        assertThat(map["resolution"]).isNull()
    }

    @Test
    fun `create map rejects an unrecognized entity type`() {
        assertThrows(IllegalArgumentException::class.java) {
            reportCreateMap(reporterUid = "uid-1", entityType = ReportEntityType.UNKNOWN, entityId = "x", reason = "Spam", details = null)
        }
    }

    @Test
    fun `create map rejects an oversized reason`() {
        assertThrows(IllegalArgumentException::class.java) {
            reportCreateMap(reporterUid = "uid-1", entityType = ReportEntityType.EVENT, entityId = "x", reason = "x".repeat(201), details = null)
        }
    }
}
