import XCTest
@testable import LocalBuzz

final class BusinessDiscoveryTests: XCTestCase {
    private let denver = GeoLocation(latitude: 39.7392, longitude: -104.9903)

    private func request(categories: [String] = []) -> BusinessDiscoverySearchRequest {
        BusinessDiscoverySearchRequest(destinationLabel: "Denver, CO", destinationGeo: denver, categories: categories, radiusMiles: 25)
    }

    private func raw(
        name: String = "Blue Door Cafe", address: String? = "1 Main St", category: String? = "cafe",
        latitude: Double? = nil, longitude: Double? = nil, sourceUrl: String = "https://example.com/blue-door",
        sourceName: String = "Example", confidence: Double = 0.9, closed: Bool? = nil, websiteUrl: String? = nil
    ) -> RawExtractedBusiness {
        RawExtractedBusiness(
            name: name, description: nil, category: category, address: address, latitude: latitude, longitude: longitude,
            phone: nil, email: nil, websiteUrl: websiteUrl, sourceUrl: sourceUrl, sourceName: sourceName,
            confidence: confidence, permanentlyClosed: closed, hours: nil
        )
    }

    func testValidatorAcceptsWellFormedBusinessAndMarksSourceConfirmed() {
        let outcome = BusinessDiscoveryCandidateValidator().validate(rawBusinesses: [raw()], request: request())
        XCTAssertEqual(outcome.candidates.count, 1)
        XCTAssertEqual(outcome.rejectedCount, 0)
        XCTAssertEqual(outcome.candidates[0].verificationStatus, .sourceConfirmed)
        XCTAssertTrue(outcome.candidates[0].candidateId.hasPrefix("cand_0_"))
    }

    func testValidatorRejectsBadUrlsClosedAndImplausiblyFarBusinesses() {
        let outcome = BusinessDiscoveryCandidateValidator().validate(
            rawBusinesses: [
                raw(name: "A", sourceUrl: "ftp://example.com"),
                raw(name: "B", sourceUrl: ""),
                raw(name: "C", closed: true),
                raw(name: "D", latitude: 40.7128, longitude: -74.0060), // New York, far from Denver
                raw(name: "E", sourceName: " "),
            ],
            request: request()
        )
        XCTAssertTrue(outcome.candidates.isEmpty)
        XCTAssertEqual(outcome.rejectedCount, 5)
    }

    func testValidatorDedupesOnNormalizedNameAndAddress() {
        let outcome = BusinessDiscoveryCandidateValidator().validate(
            rawBusinesses: [raw(name: "Blue Door Cafe"), raw(name: "blue  door cafe!")], request: request()
        )
        XCTAssertEqual(outcome.candidates.count, 1)
        XCTAssertEqual(outcome.rejectedCount, 1)
    }

    func testValidatorDropsInvalidWebsiteButKeepsCandidate() {
        let outcome = BusinessDiscoveryCandidateValidator().validate(rawBusinesses: [raw(websiteUrl: "javascript:alert(1)")], request: request())
        XCTAssertEqual(outcome.candidates.count, 1)
        XCTAssertNil(outcome.candidates[0].websiteUrl)
    }

    func testValidatorConfidenceBands() {
        let low = BusinessDiscoveryCandidateValidator().validate(rawBusinesses: [raw(confidence: 0.2)], request: request())
        XCTAssertEqual(low.candidates[0].verificationStatus, .lowConfidence)
        let partial = BusinessDiscoveryCandidateValidator().validate(rawBusinesses: [raw(address: nil, confidence: 0.9)], request: request())
        XCTAssertEqual(partial.candidates[0].verificationStatus, .partialInformation)
    }

    func testValidatorReappliesCategoryFilterButKeepsUncategorised() {
        let outcome = BusinessDiscoveryCandidateValidator().validate(
            rawBusinesses: [raw(name: "One", category: "cafe"), raw(name: "Two", category: "retail"), raw(name: "Three", category: nil)],
            request: request(categories: ["cafe"])
        )
        XCTAssertEqual(outcome.candidates.map(\.name), ["One", "Three"])
        XCTAssertEqual(outcome.rejectedCount, 1)
    }

    func testValidatorCapsAtFiftyCandidates() {
        let many = (0..<60).map { raw(name: "Business \($0)", address: "\($0) Main St") }
        XCTAssertEqual(BusinessDiscoveryCandidateValidator().validate(rawBusinesses: many, request: request()).candidates.count, 50)
    }

    func testHoursDisplayTextOnlyListsStatedDaysInWeekdayOrder() {
        let hours = DiscoveredBusinessHours(weekly: [
            "tuesday": DiscoveredBusinessDayHours(closed: true),
            "monday": DiscoveredBusinessDayHours(closed: false, intervals: [DiscoveredBusinessOpeningInterval(opensAt: "09:00", closesAt: "17:00")]),
        ])
        XCTAssertEqual(BusinessDiscoveryDisplay.hoursDisplayText(hours), "Mon: 09:00–17:00\nTue: Closed")
    }

    func testOpenStateLabelIsNilWithoutHours() {
        XCTAssertNil(BusinessDiscoveryDisplay.openStateLabel(nil))
        XCTAssertNil(BusinessDiscoveryDisplay.openStateLabel(DiscoveredBusinessHours(weekly: [:])))
    }

    func testStatusWording() {
        XCTAssertEqual(BusinessDiscoveryVerificationStatus.sourceConfirmed.statusText.text, "Confirmed by source")
        XCTAssertTrue(BusinessDiscoveryVerificationStatus.sourceConfirmed.statusText.isPositive)
        XCTAssertFalse(BusinessDiscoveryVerificationStatus.lowConfidence.statusText.isPositive)
    }

    func testClaimPrefillMapsDiscoveryCategoriesToBusinessCategories() {
        XCTAssertEqual(RegisterBusinessPrefill.businessCategoryValue(forDiscoveryCategory: "cafe"), "food")
        XCTAssertEqual(RegisterBusinessPrefill.businessCategoryValue(forDiscoveryCategory: "restaurant"), "food")
        XCTAssertEqual(RegisterBusinessPrefill.businessCategoryValue(forDiscoveryCategory: "lodging"), "travel")
        XCTAssertEqual(RegisterBusinessPrefill.businessCategoryValue(forDiscoveryCategory: "fitness"), "wellness")
        XCTAssertNil(RegisterBusinessPrefill.businessCategoryValue(forDiscoveryCategory: nil))
    }

    func testClaimPrefillCarriesCandidateFields() throws {
        let outcome = BusinessDiscoveryCandidateValidator().validate(
            rawBusinesses: [raw(latitude: 39.74, longitude: -104.99)], request: request()
        )
        let prefill = try XCTUnwrap(RegisterBusinessPrefill(claiming: outcome.candidates[0]))
        XCTAssertEqual(prefill.name, "Blue Door Cafe")
        XCTAssertEqual(prefill.category, BusinessCategory.food)
        XCTAssertEqual(prefill.addressLine1, "1 Main St")
        XCTAssertEqual(prefill.geo?.latitude, 39.74)
    }
}
