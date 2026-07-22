package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.BusinessVerificationRequestDto
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationRequestStatus
import org.junit.Assert.assertThrows
import org.junit.Test

class BusinessVerificationRequestMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = BusinessVerificationRequestDto(id = "req-1", businessId = "biz-1", method = "domain_email", status = "pending")
        val domain = dto.toDomain()

        assertThat(domain.id).isEqualTo("req-1")
        assertThat(domain.method).isEqualTo(BusinessVerificationRequestMethod.DOMAIN_EMAIL)
        assertThat(domain.status).isEqualTo(BusinessVerificationRequestStatus.PENDING)
    }

    @Test
    fun `create map forces pending status and never includes reviewer fields`() {
        val map = businessVerificationRequestCreateMap(
            businessId = "biz-1",
            requesterUid = "uid-1",
            method = BusinessVerificationRequestMethod.MANUAL,
            businessEmail = null,
            businessPhone = null,
            evidenceStoragePath = null,
            notes = "Please review",
        )

        assertThat(map["status"]).isEqualTo("pending")
        assertThat(map["reviewerUid"]).isNull()
        assertThat(map["reviewReason"]).isNull()
        assertThat(map["reviewedAt"]).isNull()
    }

    @Test
    fun `create map rejects oversized notes`() {
        assertThrows(IllegalArgumentException::class.java) {
            businessVerificationRequestCreateMap(
                businessId = "biz-1",
                requesterUid = "uid-1",
                method = BusinessVerificationRequestMethod.MANUAL,
                businessEmail = null,
                businessPhone = null,
                evidenceStoragePath = null,
                notes = "x".repeat(1001),
            )
        }
    }
}
