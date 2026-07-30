package com.localbuzz.app.data.datasource.businessdiscovery

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.RawExtractedBusiness
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryVerificationStatus
import org.junit.Test

/**
 * Direct port of `functions/test/businessDiscovery/candidateValidation.test.ts`
 * against [BusinessDiscoveryCandidateValidator] — each test maps to the same
 * factuality rule enforced there.
 */
class BusinessDiscoveryCandidateValidatorTest {

    private val validator = BusinessDiscoveryCandidateValidator()

    private val baseRequest = BusinessDiscoverySearchRequest(
        destinationLabel = "Denver, CO",
        destinationGeo = GeoLocation(latitude = 39.7392, longitude = -104.9903),
        categories = emptyList(),
        radiusMiles = 25.0,
    )

    private fun baseBusiness(
        name: String = "Denver Corner Cafe",
        description: String? = "A neighborhood cafe.",
        category: String? = "cafe",
        address: String? = "101 W 14th Ave, Denver, CO",
        latitude: Double? = 39.7391,
        longitude: Double? = -104.9901,
        phone: String? = "555-0100",
        email: String? = null,
        websiteUrl: String? = "https://denvercornercafe.example.com",
        sourceUrl: String = "https://example-directory.com/denver-corner-cafe",
        sourceName: String = "Example Local Directory",
        confidence: Double = 0.9,
        permanentlyClosed: Boolean? = false,
    ) = RawExtractedBusiness(
        name = name,
        description = description,
        category = category,
        address = address,
        latitude = latitude,
        longitude = longitude,
        phone = phone,
        email = email,
        websiteUrl = websiteUrl,
        sourceUrl = sourceUrl,
        sourceName = sourceName,
        confidence = confidence,
        permanentlyClosed = permanentlyClosed,
    )

    @Test
    fun `accepts a fully well-formed candidate`() {
        val result = validator.validate(listOf(baseBusiness()), baseRequest)
        assertThat(result.candidates).hasSize(1)
        assertThat(result.rejectedCount).isEqualTo(0)
        assertThat(result.candidates[0].verificationStatus).isEqualTo(BusinessDiscoveryVerificationStatus.SOURCE_CONFIRMED)
    }

    @Test
    fun `rejects a candidate with no source URL`() {
        val result = validator.validate(listOf(baseBusiness(sourceUrl = "")), baseRequest)
        assertThat(result.candidates).isEmpty()
        assertThat(result.rejectedCount).isEqualTo(1)
    }

    @Test
    fun `rejects a candidate with a non-http source URL`() {
        val result = validator.validate(listOf(baseBusiness(sourceUrl = "ftp://example.com/listing")), baseRequest)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `rejects a candidate with a javascript scheme source URL`() {
        val result = validator.validate(listOf(baseBusiness(sourceUrl = "javascript:alert(1)")), baseRequest)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `rejects a candidate with an empty source name`() {
        val result = validator.validate(listOf(baseBusiness(sourceName = "   ")), baseRequest)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `rejects a candidate with an empty name`() {
        val result = validator.validate(listOf(baseBusiness(name = "")), baseRequest)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `rejects a permanently closed business`() {
        val result = validator.validate(listOf(baseBusiness(permanentlyClosed = true)), baseRequest)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `rejects a candidate with geographically implausible coordinates`() {
        // Roughly Los Angeles coordinates for a Denver-destination search.
        val result = validator.validate(listOf(baseBusiness(latitude = 34.05, longitude = -118.24)), baseRequest)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `accepts a candidate with no coordinates at all`() {
        val result = validator.validate(listOf(baseBusiness(latitude = null, longitude = null)), baseRequest)
        assertThat(result.candidates).hasSize(1)
        assertThat(result.candidates[0].latitude).isNull()
        assertThat(result.candidates[0].longitude).isNull()
    }

    @Test
    fun `deduplicates businesses with the same normalized name and address`() {
        val result = validator.validate(
            listOf(baseBusiness(), baseBusiness(description = "A slightly different description of the same place.")),
            baseRequest,
        )
        assertThat(result.candidates).hasSize(1)
        assertThat(result.rejectedCount).isEqualTo(1)
    }

    @Test
    fun `does not deduplicate two distinct businesses at different addresses`() {
        val result = validator.validate(
            listOf(baseBusiness(), baseBusiness(name = "A Different Shop", address = "999 Elsewhere Ave, Denver, CO")),
            baseRequest,
        )
        assertThat(result.candidates).hasSize(2)
    }

    @Test
    fun `labels a low-confidence result rather than rejecting it outright`() {
        val result = validator.validate(listOf(baseBusiness(confidence = 0.2)), baseRequest)
        assertThat(result.candidates).hasSize(1)
        assertThat(result.candidates[0].verificationStatus).isEqualTo(BusinessDiscoveryVerificationStatus.LOW_CONFIDENCE)
    }

    @Test
    fun `labels a candidate missing core facts as partial_information even with high confidence`() {
        val result = validator.validate(listOf(baseBusiness(address = null, latitude = null, longitude = null)), baseRequest)
        assertThat(result.candidates[0].verificationStatus).isEqualTo(BusinessDiscoveryVerificationStatus.PARTIAL_INFORMATION)
    }

    @Test
    fun `filters out non-matching category when categories are requested`() {
        val result = validator.validate(
            listOf(baseBusiness(category = "retail")),
            baseRequest.copy(categories = listOf("cafe")),
        )
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `never invents a website URL and drops an unsafe one rather than passing it through`() {
        val result = validator.validate(listOf(baseBusiness(websiteUrl = "javascript:alert(1)")), baseRequest)
        assertThat(result.candidates[0].websiteUrl).isNull()
    }

    @Test
    fun `returns an empty, honest result for an empty input list`() {
        val result = validator.validate(emptyList(), baseRequest)
        assertThat(result.candidates).isEmpty()
        assertThat(result.rejectedCount).isEqualTo(0)
    }

    @Test
    fun `never claims a real LocalBuzz verification status`() {
        val result = validator.validate(listOf(baseBusiness()), baseRequest)
        assertThat(result.candidates[0].verificationStatus).isIn(
            listOf(
                BusinessDiscoveryVerificationStatus.SOURCE_CONFIRMED,
                BusinessDiscoveryVerificationStatus.PARTIAL_INFORMATION,
                BusinessDiscoveryVerificationStatus.LOW_CONFIDENCE,
            ),
        )
    }

    @Test
    fun `caps results at 50 candidates`() {
        val many = (1..60).map { baseBusiness(name = "Business $it", address = "$it Some St, Denver, CO") }
        val result = validator.validate(many, baseRequest)
        assertThat(result.candidates).hasSize(50)
    }
}
