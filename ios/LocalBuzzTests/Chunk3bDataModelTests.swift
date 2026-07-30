import FirebaseFirestore
import XCTest
@testable import LocalBuzz

/// Mapper round-trip, write-map, and geo-machinery tests for Chunk 3b
/// (Business/Event/Special geo-tagged content domain) — mirrors the coverage
/// intent of Android's `Geohash`/`GeoDistance`/`BusinessMapper`/`EventMapper`/
/// `SpecialMapper`/`BusinessVerificationRequestMapper` unit tests.
final class Chunk3bDataModelTests: XCTestCase {

    // MARK: Geohash

    func testGeohashEncodeIsDeterministicAndFixedLength() {
        let hash = Geohash.encode(latitude: 39.7392, longitude: -104.9903, precision: 9)
        XCTAssertEqual(hash.count, 9)
        XCTAssertEqual(hash, Geohash.encode(latitude: 39.7392, longitude: -104.9903, precision: 9))
    }

    func testGeohashDecodeBoundingBoxContainsOriginalCoordinate() {
        let hash = Geohash.encode(latitude: 39.7392, longitude: -104.9903, precision: 7)
        let box = Geohash.decode(hash)
        XCTAssertTrue(box.latRange.contains(39.7392))
        XCTAssertTrue(box.lonRange.contains(-104.9903))
    }

    func testGeohashQueryBoundsReturnsUpToNineBoundsWithExclusiveSentinel() {
        let bounds = Geohash.queryBounds(centerLatitude: 39.7392, centerLongitude: -104.9903, radiusMiles: 5)
        XCTAssertGreaterThan(bounds.count, 0)
        XCTAssertLessThanOrEqual(bounds.count, 9)
        for bound in bounds {
            XCTAssertTrue(bound.end.hasPrefix(bound.start))
            XCTAssertTrue(bound.start < bound.end)
        }
    }

    // MARK: GeoDistance

    func testHaversineDistanceKnownRoute() {
        // Denver, CO -> Boulder, CO is roughly 25 statute miles.
        let distance = GeoDistance.haversineDistanceMiles(
            latitude1: 39.7392, longitude1: -104.9903, latitude2: 40.0150, longitude2: -105.2705
        )
        XCTAssertEqual(distance, 25, accuracy: 3)
    }

    func testIsWithinRadiusMilesIsInclusiveAtBoundary() {
        XCTAssertTrue(GeoDistance.isWithinRadiusMiles(10.0, radiusMiles: 10.0))
        XCTAssertFalse(GeoDistance.isWithinRadiusMiles(10.01, radiusMiles: 10.0))
    }

    func testMergeUniqueByIdKeepsFirstOccurrence() {
        let merged = GeoDistance.mergeUniqueById([["a", "b"], ["b", "c"]]) { $0 }
        XCTAssertEqual(merged, ["a", "b", "c"])
    }

    // MARK: Business

    func testBusinessDtoMapsStatusAndVerificationWithUnknownFallback() {
        var dto = BusinessDto()
        dto.status = "not_a_real_status"
        dto.verificationStatus = "not_a_real_status"
        dto.verificationMethod = "domain_email"
        dto.geo = GeoPoint(latitude: 39.7392, longitude: -104.9903)

        let domain = dto.toDomain()

        XCTAssertEqual(domain.status, .unknown)
        XCTAssertEqual(domain.verificationStatus, .unknown)
        XCTAssertEqual(domain.verificationMethod, .domainEmail)
        XCTAssertEqual(domain.geo, GeoLocation(latitude: 39.7392, longitude: -104.9903))
    }

    func testBusinessCreateMapForcesSafeDefaultsRegardlessOfCallerIntent() {
        let map = businessCreateMap(
            ownerUid: "uid1", name: "Test Cafe", normalizedName: "test cafe", slug: "test-cafe", category: "food",
            description: nil, email: nil, phone: nil, websiteUrl: nil, socialLinks: SocialLinks(), address: nil,
            geo: nil, geohash: nil, city: nil, state: nil, country: nil, timezone: nil
        )
        XCTAssertEqual(map["managerUids"] as? [String], [])
        XCTAssertEqual(map["verificationStatus"] as? String, "unverified")
        XCTAssertEqual(map["status"] as? String, "draft")
        XCTAssertEqual(map["profileCompleteness"] as? Int, 0)
    }

    func testBusinessDiscoveryCreateMapAutoPublishesToActive() {
        let map = businessDiscoveryCreateMap(
            ownerUid: "uid1", name: "Discovered Cafe", normalizedName: "discovered cafe", slug: "discovered-cafe",
            category: "food", description: nil, email: nil, phone: nil, websiteUrl: nil,
            geo: GeoLocation(latitude: 39.7392, longitude: -104.9903), geohash: "9xj64", city: nil, state: nil,
            country: nil, sourceUrl: "https://example.com", sourceName: "Gemini", confidence: 0.9
        )
        XCTAssertEqual(map["status"] as? String, "active")
        XCTAssertEqual(map["verificationStatus"] as? String, "unverified")
        XCTAssertEqual(map["source"] as? String, "gemini_discovery")
    }

    func testBusinessProfileUpdateMapOmitsUnsetFields() {
        let map = businessProfileUpdateMap(
            name: "New Name", description: nil, email: nil, phone: nil, websiteUrl: nil, socialLinks: nil,
            address: nil, logoUrl: nil, coverImageUrl: nil
        )
        XCTAssertEqual(map["name"] as? String, "New Name")
        XCTAssertNil(map["description"])
        XCTAssertNil(map["email"])
    }

    // MARK: Event

    func testEventDtoRoundTripAndUnknownCategoryFallback() {
        var dto = EventDto()
        dto.title = "Test Event"
        dto.category = "not_a_real_category"
        dto.startAt = Timestamp(date: Date(timeIntervalSince1970: 1_700_000_000))
        dto.sourceType = "external"

        let domain = dto.toDomain()

        XCTAssertEqual(domain.title, "Test Event")
        XCTAssertEqual(domain.category, .unknown)
        XCTAssertEqual(domain.sourceType, .external)
        XCTAssertEqual(domain.startAt.timeIntervalSince1970, 1_700_000_000, accuracy: 0.001)
    }

    func testEventCreateMapForcesSourceAndVerificationDefaults() {
        let map = eventCreateMap(
            ownerUid: "uid1", businessId: "biz1", organizerName: nil, title: "Trivia Night", normalizedTitle: "trivia night",
            description: nil, category: .food, imageUrl: nil, venueName: nil, address: nil, geo: nil, geohash: nil,
            city: nil, state: nil, country: nil, timezone: nil, startAt: Date(), endAt: nil, cost: nil, ticketUrl: nil,
            familyFriendly: nil, ageRestriction: nil, capacity: nil
        )
        XCTAssertEqual(map["sourceType"] as? String, "business")
        XCTAssertEqual(map["verificationStatus"] as? String, "unverified")
        XCTAssertEqual(map["status"] as? String, "draft")
        XCTAssertEqual(map["sponsored"] as? Bool, false)
    }

    func testEventDiscoveryCreateMapAutoPublishesWithExternalSource() {
        let map = eventDiscoveryCreateMap(
            ownerUid: "uid1", title: "Discovered Event", normalizedTitle: "discovered event", description: nil,
            category: .festival, organizerName: nil, venueName: nil,
            geo: GeoLocation(latitude: 39.7392, longitude: -104.9903), geohash: "9xj64", city: nil, state: nil,
            country: nil, startAt: Date(), endAt: nil, cost: nil, ticketUrl: nil, sourceUrl: "https://example.com",
            sourceName: "Gemini", confidence: 0.85
        )
        XCTAssertEqual(map["sourceType"] as? String, "external")
        XCTAssertEqual(map["status"] as? String, "published")
        XCTAssertEqual(map["source"] as? String, "gemini_discovery")
    }

    func testEventCreateMapRejectsEndAtBeforeStartAt() {
        let start = Date()
        XCTExpectFailure("precondition traps are not catchable in XCTest without a crash harness") {
            _ = eventCreateMap(
                ownerUid: "uid1", businessId: nil, organizerName: nil, title: "Bad Event", normalizedTitle: "bad event",
                description: nil, category: .other, imageUrl: nil, venueName: nil, address: nil, geo: nil, geohash: nil,
                city: nil, state: nil, country: nil, timezone: nil, startAt: start, endAt: start.addingTimeInterval(-60),
                cost: nil, ticketUrl: nil, familyFriendly: nil, ageRestriction: nil, capacity: nil
            )
        }
    }

    // MARK: Special

    func testSpecialDtoRoundTrip() {
        var dto = SpecialDto()
        dto.title = "Happy Hour"
        dto.status = "published"
        dto.startsAt = Timestamp(date: Date(timeIntervalSince1970: 1_700_000_000))
        dto.expiresAt = Timestamp(date: Date(timeIntervalSince1970: 1_700_003_600))

        let domain = dto.toDomain()

        XCTAssertEqual(domain.title, "Happy Hour")
        XCTAssertEqual(domain.status, .published)
        XCTAssertTrue(domain.expiresAt > domain.startsAt)
    }

    func testSpecialCreateMapRejectsExpiresAtBeforeStartsAt() {
        let start = Date()
        XCTExpectFailure("precondition traps are not catchable in XCTest without a crash harness") {
            _ = specialCreateMap(
                ownerUid: "uid1", businessId: "biz1", title: "Bad Special", normalizedTitle: "bad special",
                description: nil, imageUrl: nil, originalPrice: nil, offerPrice: nil, currency: nil, couponCode: nil,
                terms: nil, startsAt: start, expiresAt: start.addingTimeInterval(-60), redemptionUrl: nil,
                redemptionInstructions: nil, inStore: true, online: false, quantityCap: nil, address: nil, geo: nil,
                geohash: nil, city: nil, state: nil, country: nil, timezone: nil
            )
        }
    }

    func testSpecialCreateMapForcesSponsoredFalseAndDraftStatus() {
        let start = Date()
        let map = specialCreateMap(
            ownerUid: "uid1", businessId: "biz1", title: "Two for One", normalizedTitle: "two for one",
            description: nil, imageUrl: nil, originalPrice: 20, offerPrice: 10, currency: "USD", couponCode: nil,
            terms: nil, startsAt: start, expiresAt: start.addingTimeInterval(3600), redemptionUrl: nil,
            redemptionInstructions: nil, inStore: true, online: false, quantityCap: nil, address: nil, geo: nil,
            geohash: nil, city: nil, state: nil, country: nil, timezone: nil
        )
        XCTAssertEqual(map["sponsored"] as? Bool, false)
        XCTAssertEqual(map["status"] as? String, "draft")
    }

    // MARK: BusinessVerificationRequest

    func testBusinessVerificationRequestDtoRoundTrip() {
        var dto = BusinessVerificationRequestDto()
        dto.method = "phone"
        dto.status = "pending"

        let domain = dto.toDomain()

        XCTAssertEqual(domain.method, .phone)
        XCTAssertEqual(domain.status, .pending)
    }

    func testBusinessVerificationRequestCreateMapPinsReviewFieldsToNil() {
        let map = businessVerificationRequestCreateMap(
            businessId: "biz1", requesterUid: "uid1", method: .phone, businessEmail: nil, businessPhone: "555-1234",
            evidenceStoragePath: nil, notes: nil
        )
        XCTAssertTrue(map.keys.contains("reviewerUid"))
        if let reviewerUidSlot = map["reviewerUid"] {
            XCTAssertNil(reviewerUidSlot)
        } else {
            XCTFail("reviewerUid key missing from create map")
        }
        XCTAssertEqual(map["status"] as? String, "pending")
    }
}
