package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AppConfig

interface AppConfigRepository {
    suspend fun getAppConfig(documentId: String): DomainResult<AppConfig>
}
