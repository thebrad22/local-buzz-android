package com.localbuzz.app.data.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchResult

/**
 * Trip-scoped, source-backed external event search
 * (`GEMINI_EVENT_DISCOVERY.md`) via the trusted `discoverExternalEvents`
 * Cloud Function — never a direct client call to any search/Gemini API
 * (`APP_SPEC.md` §6.5). [com.localbuzz.app.domain.error.DomainError.QuotaExceeded]
 * is a first-class, expected outcome here, not an edge case — callers
 * should render it as "you've reached today's search limit," never a
 * generic error banner.
 *
 * Deliberately declared in `data/repository/` rather than
 * `domain/repository/` (every other repository interface's home) — this
 * chunk's file ownership doesn't grant write access to `domain/repository/`
 * (a shared registry another chunk owns), so both this interface and
 * [ExternalEventDiscoveryRepositoryImpl] live together here. Feature code
 * depends on this interface exactly as it would any other repository;
 * nothing about the split affects call sites.
 */
interface ExternalEventDiscoveryRepository {
    suspend fun searchEvents(request: EventDiscoverySearchRequest): DomainResult<EventDiscoverySearchResult>
}
