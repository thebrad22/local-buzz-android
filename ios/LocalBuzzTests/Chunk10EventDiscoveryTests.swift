import XCTest
@testable import LocalBuzz

/// Pure-logic tests for Chunk 10 (Gemini event discovery data layer) —
/// mirrors the coverage intent this codebase applies to every other pure
/// validator/mapper (`EventDiscoveryCandidateValidator`,
/// `GeminiExternalEventDiscoveryService`'s Trips Core adapter mapping, and
/// the Gemini wire-model JSON shape). The Firestore-touching pieces
/// (`EventDiscoveryQuotaClient`, `EventDiscoveryRegisteredExclusion`,
/// `ExternalEventDiscoveryRepositoryImpl`) are exercised by manual QA + the
/// Mac verification pass, not a live/emulated test here — same convention
/// Chunk 8a's log entry established for this codebase's Firestore/Storage
/// data sources.
final class Chunk10EventDiscoveryTests: XCTestCase {

    // MARK: - EventDiscoveryCandidateValidator

    private func makeRequest(
        categories: [EventCategory] = [], radiusMiles: Double = 25.0
    ) -> EventDiscoverySearchRequest {
        EventDiscoverySearchRequest(
            tripId: "trip1", destinationLabel: "Denver, CO", destinationGeo: GeoLocation(latitude: 39.7392, longitude: -104.9903),
            destinationTimezone: "America/Denver", startDate: CalendarDate(isoString: "2026-06-01"),
            endDate: CalendarDate(isoString: "2026-06-10"), categories: categories, radiusMiles: radiusMiles
        )
    }

    private func makeRaw(
        title: String = "Summer Concert", venueName: String? = "Red Rocks", latitude: Double? = 39.6654,
        longitude: Double? = -105.2057, startAt: Date = Date(timeIntervalSince1970: 1_780_000_000),
        endAt: Date? = nil, category: String? = "live_music", sourceUrl: String = "https://example.com/event",
        sourceName: String = "Example Venue", confidence: Double = 0.8, ticketUrl: String? = nil
    ) -> RawExtractedEvent {
        RawExtractedEvent(
            title: title, description: "A great show", category: category, organizerName: "Promoter Co",
            venueName: venueName, address: "123 Main St", latitude: latitude, longitude: longitude,
            startAt: startAt, endAt: endAt, costType: "fixed", minimumCost: 20, maximumCost: 20,
            currency: "USD", ticketUrl: ticketUrl, sourceUrl: sourceUrl, sourceName: sourceName, confidence: confidence
        )
    }

    func testValidatorAcceptsWellFormedCandidate() {
        let outcome = EventDiscoveryCandidateValidator().validate(rawEvents: [makeRaw()], request: makeRequest())
        XCTAssertEqual(outcome.candidates.count, 1)
        XCTAssertEqual(outcome.rejectedCount, 0)
        XCTAssertEqual(outcome.candidates.first?.category, .liveMusic)
        XCTAssertEqual(outcome.candidates.first?.verificationStatus, .sourceConfirmed)
    }

    func testValidatorRejectsMissingOrNonHttpSourceUrl() {
        let validator = EventDiscoveryCandidateValidator()
        let blank = validator.validate(rawEvents: [makeRaw(sourceUrl: "")], request: makeRequest())
        XCTAssertEqual(blank.candidates.count, 0)
        XCTAssertEqual(blank.rejectedCount, 1)

        let javascriptScheme = validator.validate(rawEvents: [makeRaw(sourceUrl: "javascript:alert(1)")], request: makeRequest())
        XCTAssertEqual(javascriptScheme.candidates.count, 0)
        XCTAssertEqual(javascriptScheme.rejectedCount, 1)
    }

    func testValidatorDropsTicketUrlButKeepsCandidateWhenTicketUrlIsInvalid() {
        let outcome = EventDiscoveryCandidateValidator().validate(
            rawEvents: [makeRaw(ticketUrl: "not-a-url")], request: makeRequest()
        )
        XCTAssertEqual(outcome.candidates.count, 1)
        XCTAssertNil(outcome.candidates.first?.ticketUrl)
    }

    func testValidatorRejectsEndAtNotAfterStartAt() {
        let start = Date(timeIntervalSince1970: 1_780_000_000)
        let outcome = EventDiscoveryCandidateValidator().validate(
            rawEvents: [makeRaw(startAt: start, endAt: start)], request: makeRequest()
        )
        XCTAssertEqual(outcome.candidates.count, 0)
        XCTAssertEqual(outcome.rejectedCount, 1)
    }

    func testValidatorRejectsCandidateTooFarFromDestination() {
        // ~2500 miles from Denver -- comfortably past the 150-mile plausibility bound.
        let outcome = EventDiscoveryCandidateValidator().validate(
            rawEvents: [makeRaw(latitude: 40.7128, longitude: -74.0060)], request: makeRequest()
        )
        XCTAssertEqual(outcome.candidates.count, 0)
        XCTAssertEqual(outcome.rejectedCount, 1)
    }

    func testValidatorAcceptsCandidateWithNoCoordinatesWithoutDistanceCheck() {
        let outcome = EventDiscoveryCandidateValidator().validate(
            rawEvents: [makeRaw(latitude: nil, longitude: nil)], request: makeRequest()
        )
        XCTAssertEqual(outcome.candidates.count, 1)
    }

    func testValidatorDedupesByTitleVenueAndStartTime() {
        let raw = makeRaw()
        let outcome = EventDiscoveryCandidateValidator().validate(rawEvents: [raw, raw], request: makeRequest())
        XCTAssertEqual(outcome.candidates.count, 1)
        XCTAssertEqual(outcome.rejectedCount, 1)
    }

    func testValidatorFiltersByRequestedCategoriesButKeepsUncategorizedCandidates() {
        let validator = EventDiscoveryCandidateValidator()
        let request = makeRequest(categories: [.sports])

        let mismatched = validator.validate(rawEvents: [makeRaw(category: "live_music")], request: request)
        XCTAssertEqual(mismatched.candidates.count, 0)

        let matched = validator.validate(rawEvents: [makeRaw(category: "sports")], request: request)
        XCTAssertEqual(matched.candidates.count, 1)

        let uncategorized = validator.validate(rawEvents: [makeRaw(category: nil)], request: request)
        XCTAssertEqual(uncategorized.candidates.count, 1)
    }

    func testValidatorDerivesVerificationStatusFromConfidenceAndCoreFacts() {
        let validator = EventDiscoveryCandidateValidator()

        let low = validator.validate(rawEvents: [makeRaw(confidence: 0.1)], request: makeRequest())
        XCTAssertEqual(low.candidates.first?.verificationStatus, .lowConfidence)

        let partial = validator.validate(
            rawEvents: [makeRaw(venueName: nil, confidence: 0.9)], request: makeRequest()
        )
        XCTAssertEqual(partial.candidates.first?.verificationStatus, .partialInformation)

        let confirmed = validator.validate(rawEvents: [makeRaw(confidence: 0.75)], request: makeRequest())
        XCTAssertEqual(confirmed.candidates.first?.verificationStatus, .sourceConfirmed)
    }

    func testValidatorCandidateIdIsDeterministicForSameInput() {
        let outcomeA = EventDiscoveryCandidateValidator().validate(rawEvents: [makeRaw()], request: makeRequest())
        let outcomeB = EventDiscoveryCandidateValidator().validate(rawEvents: [makeRaw()], request: makeRequest())
        XCTAssertEqual(outcomeA.candidates.first?.candidateId, outcomeB.candidates.first?.candidateId)
    }

    // MARK: - GeminiExternalEventDiscoveryService

    private final class FakeExternalEventDiscoveryRepository: ExternalEventDiscoveryRepository {
        var result: DomainResult<EventDiscoverySearchResult> = .failure(.unknown(message: "not stubbed"))
        var lastRequest: EventDiscoverySearchRequest?
        var quotaResult: DomainResult<EventDiscoveryQuotaState> = .failure(.unknown(message: "not stubbed"))

        func searchEvents(request: EventDiscoverySearchRequest) async -> DomainResult<EventDiscoverySearchResult> {
            lastRequest = request
            return result
        }

        func peekQuota() async -> DomainResult<EventDiscoveryQuotaState> {
            quotaResult
        }
    }

    private func makeQuota() -> EventDiscoveryQuotaState {
        EventDiscoveryQuotaState(used: 1, limit: 5, remaining: 4, resetDate: CalendarDate(isoString: "2026-06-02"))
    }

    func testServiceReturnsNotConfiguredWhenTripHasNoDestination() async {
        let fake = FakeExternalEventDiscoveryRepository()
        let service = GeminiExternalEventDiscoveryService(repository: fake)
        let request = ExternalEventDiscoveryRequest(
            tripId: "trip1", destinationLabel: nil, destinationGeo: nil,
            startDate: CalendarDate(isoString: "2026-06-01"), endDate: CalendarDate(isoString: "2026-06-05"), interests: []
        )
        let result = await service.discover(request: request)
        XCTAssertEqual(result.status, .notConfigured)
        XCTAssertNil(fake.lastRequest)
    }

    func testServiceMapsInterestsToDistinctEventCategories() async {
        let fake = FakeExternalEventDiscoveryRepository()
        fake.result = .success(EventDiscoverySearchResult(status: .ok, candidates: [], message: nil, quota: makeQuota(), fromCache: false, nextCacheCursor: nil))
        let service = GeminiExternalEventDiscoveryService(repository: fake)
        let request = ExternalEventDiscoveryRequest(
            tripId: "trip1", destinationLabel: "Denver, CO", destinationGeo: GeoLocation(latitude: 39.7392, longitude: -104.9903),
            startDate: CalendarDate(isoString: "2026-06-01"), endDate: CalendarDate(isoString: "2026-06-05"),
            interests: ["live_music", "sports", "live_music", "not_a_real_interest"]
        )
        _ = await service.discover(request: request)
        XCTAssertEqual(fake.lastRequest?.categories, [.liveMusic, .sports])
    }

    func testServiceMapsSuccessfulResultToTripGeminiCandidates() async {
        let fake = FakeExternalEventDiscoveryRepository()
        let candidate = DiscoveredEventCandidate(
            candidateId: "cand_0_1", title: "Summer Concert", description: "desc", category: .liveMusic,
            organizerName: "Promoter", venueName: "Red Rocks", address: "123 Main St", latitude: 39.6654,
            longitude: -105.2057, startAt: Date(timeIntervalSince1970: 1_780_000_000), endAt: nil, timezone: "UTC",
            costType: .fixed, minimumCost: 20, maximumCost: 20, currency: "USD", displayCost: "$20", ticketUrl: nil,
            sourceUrl: "https://example.com/event", sourceName: "Example Venue", sourceRetrievedAt: Date(), confidence: 0.8,
            verificationStatus: .sourceConfirmed, familyFriendly: nil, ageRestriction: nil
        )
        fake.result = .success(EventDiscoverySearchResult(status: .ok, candidates: [candidate], message: nil, quota: makeQuota(), fromCache: false, nextCacheCursor: nil))
        let service = GeminiExternalEventDiscoveryService(repository: fake)
        let request = ExternalEventDiscoveryRequest(
            tripId: "trip1", destinationLabel: "Denver, CO", destinationGeo: GeoLocation(latitude: 39.7392, longitude: -104.9903),
            startDate: CalendarDate(isoString: "2026-06-01"), endDate: CalendarDate(isoString: "2026-06-05"), interests: []
        )
        let result = await service.discover(request: request)
        XCTAssertEqual(result.status, .ok)
        XCTAssertEqual(result.candidates.count, 1)
        let mapped = result.candidates[0]
        XCTAssertEqual(mapped.title, "Summer Concert")
        XCTAssertNil(mapped.imageUrl)
        XCTAssertNil(mapped.address)
        XCTAssertEqual(mapped.sourceUrl, "https://example.com/event")
        XCTAssertEqual(mapped.sourceConfidence, 0.8)
        XCTAssertEqual(mapped.geo, GeoLocation(latitude: 39.6654, longitude: -105.2057))
    }

    func testServiceMapsRepositoryFailureToFailedStatus() async {
        let fake = FakeExternalEventDiscoveryRepository()
        fake.result = .failure(.network)
        let service = GeminiExternalEventDiscoveryService(repository: fake)
        let request = ExternalEventDiscoveryRequest(
            tripId: "trip1", destinationLabel: "Denver, CO", destinationGeo: GeoLocation(latitude: 39.7392, longitude: -104.9903),
            startDate: CalendarDate(isoString: "2026-06-01"), endDate: CalendarDate(isoString: "2026-06-05"), interests: []
        )
        let result = await service.discover(request: request)
        XCTAssertEqual(result.status, .failed)
        XCTAssertNotNil(result.message)
    }

    // MARK: - Gemini wire-model JSON shape

    func testGeminiGenerateContentRequestEncodesGoogleSearchToolAsSnakeCase() throws {
        let request = GeminiGenerateContentRequest(
            contents: [GeminiContent(parts: [GeminiPart(text: "hello")])],
            tools: [GeminiTool()],
            generationConfig: GeminiGenerationConfig(temperature: 0.0)
        )
        let data = try JSONEncoder().encode(request)
        let json = try XCTUnwrap(try JSONSerialization.jsonObject(with: data) as? [String: Any])
        let tools = try XCTUnwrap(json["tools"] as? [[String: Any]])
        XCTAssertNotNil(tools.first?["google_search"])
    }

    func testGeminiGenerateContentResponseDecodesGroundingChunks() throws {
        let json = """
        {
          "candidates": [
            {
              "content": { "parts": [{ "text": "grounded text" }] },
              "groundingMetadata": {
                "groundingChunks": [{ "web": { "uri": "https://example.com", "title": "Example" } }]
              }
            }
          ]
        }
        """.data(using: .utf8)!
        let response = try JSONDecoder().decode(GeminiGenerateContentResponse.self, from: json)
        XCTAssertEqual(response.candidates?.first?.content?.parts?.first?.text, "grounded text")
        XCTAssertEqual(response.candidates?.first?.groundingMetadata?.groundingChunks?.first?.web?.uri, "https://example.com")
    }
}
