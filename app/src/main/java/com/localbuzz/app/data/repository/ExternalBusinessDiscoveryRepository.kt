package com.localbuzz.app.data.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchResult

/**
 * Source-backed external business search via the trusted
 * `discoverExternalBusinesses` Cloud Function — never a direct client call
 * to any search/Gemini API (`APP_SPEC.md` §6.5), mirroring
 * [ExternalEventDiscoveryRepository]'s own precedent.
 * [com.localbuzz.app.domain.error.DomainError.QuotaExceeded] is a
 * first-class, expected outcome here, not an edge case — callers should
 * render it as "you've reached today's search limit," never a generic error
 * banner.
 *
 * Declared in `data/repository/` rather than `domain/repository/`, same
 * reasoning as [ExternalEventDiscoveryRepository]'s own doc comment.
 */
interface ExternalBusinessDiscoveryRepository {
    suspend fun searchBusinesses(request: BusinessDiscoverySearchRequest): DomainResult<BusinessDiscoverySearchResult>
}
