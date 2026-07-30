package com.localbuzz.app.data.datasource.businessdiscovery.gemini

import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessHours

/**
 * Kotlin mirror of `functions/src/contracts/businessDiscovery/businessDiscoveryContracts.ts`'s
 * provider architecture (`GroundedBusinessSearchProvider`/`BusinessExtractionProvider`/
 * `RawExtractedBusiness`) — the client-side pipeline
 * ([com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl])
 * calls Gemini directly instead of through the never-deployed
 * `discoverExternalBusinesses` Cloud Function, but keeps the exact same
 * two-step (grounded search -> structured extraction) shape so
 * `BusinessDiscoveryCandidateValidator` can stay a faithful, independently
 * testable port of `candidateValidation.ts`.
 */

data class GroundedSource(val url: String, val title: String)

/** [groundedText] is the *only* input the extraction step may read facts from — never the model's own untethered knowledge. */
data class GroundedBusinessSearchResult(
    val groundedText: String,
    val sources: List<GroundedSource>,
)

/**
 * The permissive shape Gemini's structured-extraction step emits. Nothing
 * here is trusted — [com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryCandidateValidator]
 * is the actual factuality backstop, mirroring `candidateValidation.ts`.
 */
data class RawExtractedBusiness(
    val name: String,
    val description: String?,
    val category: String?,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String?,
    val email: String?,
    val websiteUrl: String?,
    val sourceUrl: String,
    val sourceName: String,
    /** 0.0-1.0. */
    val confidence: Double,
    val permanentlyClosed: Boolean?,
    val hours: DiscoveredBusinessHours? = null,
)

/**
 * Performs a real-world grounded web search for the request's
 * destination/radius/categories. Must never fabricate a result: a failure,
 * timeout, or "nothing found" all resolve to `null` — the caller
 * ([com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl])
 * turns that into an honest empty/error response, never a fabricated one.
 */
interface GroundedBusinessSearchProvider {
    /** `false` when no Gemini key is configured -- lets the repository return `SERVICE_NOT_CONFIGURED` *before* spending a quota unit, mirroring `resolveProviders()`'s `serviceConfigured` flag server-side. */
    val isConfigured: Boolean
    suspend fun search(request: BusinessDiscoverySearchRequest): GroundedBusinessSearchResult?
}

/**
 * Extracts structured candidate businesses from an already-grounded search
 * result. Never throws — a parse/schema failure resolves to an empty list.
 */
interface BusinessExtractionProvider {
    suspend fun extract(grounded: GroundedBusinessSearchResult, request: BusinessDiscoverySearchRequest): List<RawExtractedBusiness>
}
