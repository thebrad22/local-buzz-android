package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType

interface ReportRepository {
    suspend fun createReport(
        reporterUid: String,
        entityType: ReportEntityType,
        entityId: String,
        reason: String,
        details: String?,
    ): DomainResult<String>

    /** Reporters may optionally read their own submissions (APP_SPEC.md); not a public listing. */
    suspend fun getMyReport(reportId: String): DomainResult<Report>
}
