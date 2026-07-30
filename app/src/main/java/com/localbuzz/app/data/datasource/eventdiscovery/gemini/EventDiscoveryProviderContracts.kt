package com.localbuzz.app.data.datasource.eventdiscovery.gemini

import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GroundedSource
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import java.time.Instant

/**
 * Kotlin mirror of the business-discovery provider architecture
 * ([com.localbuzz.app.data.datasource.businessdiscovery.gemini.GroundedBusinessSearchProvider]/
 * [com.localbuzz.app.data.datasource.businessdiscovery.gemini.BusinessExtractionProvider]),
 * adapted for events. Calls Gemini directly from the client instead of the
 * never-deployed `discoverExternalEvents` Cloud Function (same reasoning as
 * [com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl]'s
 * doc comment), reusing [GroundedSource] and the shared Gemini wire DTOs
 * (`GeminiApiModels.kt`) from the business-discovery package.
 */

data class GroundedEventSearchResult(
    val groundedText: String,
    val sources: List<GroundedSource>,
)

/** The permissive shape Gemini's structured-extraction step emits for events. Nothing here is trusted -- [com.localbuzz.app.data.datasource.eventdiscovery.EventDiscoveryCandidateValidator] is the actual factuality backstop. */
data class RawExtractedEvent(
    val title: String,
    val description: String?,
    val category: String?,
    val organizerName: String?,
    val venueName: String?,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val startAt: Instant,
    val endAt: Instant?,
    val costType: String?,
    val minimumCost: Double?,
    val maximumCost: Double?,
    val currency: String?,
    val ticketUrl: String?,
    val sourceUrl: String,
    val sourceName: String,
    /** 0.0-1.0. */
    val confidence: Double,
)

interface GroundedEventSearchProvider {
    /** `false` when no Gemini key is configured -- lets the repository return `SERVICE_NOT_CONFIGURED` before spending a quota unit. */
    val isConfigured: Boolean
    suspend fun search(request: EventDiscoverySearchRequest): GroundedEventSearchResult?
}

interface EventExtractionProvider {
    suspend fun extract(grounded: GroundedEventSearchResult, request: EventDiscoverySearchRequest): List<RawExtractedEvent>
}
