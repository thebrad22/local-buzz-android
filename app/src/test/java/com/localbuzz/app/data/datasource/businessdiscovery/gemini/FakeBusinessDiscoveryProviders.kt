package com.localbuzz.app.data.datasource.businessdiscovery.gemini

import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest

/**
 * Deterministic test doubles, direct port of
 * `functions/src/services/businessDiscovery/fakeBusinessDiscoveryProviders.ts` —
 * never call any network, so tests never need a real Gemini key.
 *
 * A destination label containing the sentinel substring "nobusinessesfound"
 * (case-insensitive) simulates a real, honest empty search result.
 */
private const val EMPTY_RESULT_SENTINEL = "nobusinessesfound"

class FakeGroundedBusinessSearchProvider(override val isConfigured: Boolean = true) : GroundedBusinessSearchProvider {
    override suspend fun search(request: BusinessDiscoverySearchRequest): GroundedBusinessSearchResult? {
        if (request.destinationLabel.lowercase().contains(EMPTY_RESULT_SENTINEL)) return null
        return GroundedBusinessSearchResult(
            groundedText = "Two local businesses were found near ${request.destinationLabel}: a family-owned cafe on Main Street, and a retail shop a few blocks over.",
            sources = listOf(
                GroundedSource("https://example-directory.com/listings", "Example Local Directory"),
                GroundedSource("https://example-chamber.org/businesses", "Example Chamber of Commerce"),
            ),
        )
    }
}

class FakeBusinessExtractionProvider : BusinessExtractionProvider {
    override suspend fun extract(grounded: GroundedBusinessSearchResult, request: BusinessDiscoverySearchRequest): List<RawExtractedBusiness> {
        if (grounded.sources.isEmpty()) return emptyList()
        val category = request.categories.firstOrNull() ?: "other"
        val destGeo = request.destinationGeo

        return listOf(
            RawExtractedBusiness(
                name = "Main Street Cafe",
                description = "A family-owned cafe serving coffee and pastries.",
                category = "cafe",
                address = "123 Main St, ${request.destinationLabel}",
                latitude = destGeo.latitude,
                longitude = destGeo.longitude,
                phone = "555-0100",
                email = null,
                websiteUrl = "https://example-directory.com/main-street-cafe",
                sourceUrl = "https://example-directory.com/listings",
                sourceName = "Example Local Directory",
                confidence = 0.85,
                permanentlyClosed = false,
            ),
            RawExtractedBusiness(
                name = "Example Retail Shop",
                description = "A local retail shop.",
                category = category,
                address = "456 Commerce Ave, ${request.destinationLabel}",
                latitude = destGeo.latitude + 0.01,
                longitude = destGeo.longitude + 0.01,
                phone = null,
                email = "hello@example-retail.com",
                websiteUrl = null,
                sourceUrl = "https://example-chamber.org/businesses",
                sourceName = "Example Chamber of Commerce",
                confidence = 0.65,
                permanentlyClosed = false,
            ),
        )
    }
}
