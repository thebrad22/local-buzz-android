import XCTest
@testable import LocalBuzz

/// Tests for Chunk 8a (Business management data layer): the pure
/// `EventFormValidation`/`SpecialFormValidation` validators and the
/// `BusinessManagementWriteMaps` builders. Mirrors this codebase's
/// established convention (Chunk3bDataModelTests, Chunk6ExploreTests) of
/// testing pure logic without a live/emulated Firestore — the Firestore-
/// calling data sources (`MyBusinessesDataSource`, `BusinessMediaDataSource`,
/// `BusinessAnalyticsDataSource`, `BusinessManagementRepositoryImpl`) compose
/// those pure pieces and are exercised by manual QA + the Mac verification
/// pass, not a unit test here.
final class Chunk8aBusinessManagementTests: XCTestCase {

    // MARK: EventFormValidation

    func testEventTitleValidation() {
        XCTAssertNotNil(EventFormValidation.validateTitle(""))
        XCTAssertNotNil(EventFormValidation.validateTitle(String(repeating: "a", count: Event.maxTitleLength + 1)))
        XCTAssertNil(EventFormValidation.validateTitle("Live Jazz Night"))
    }

    func testEventDateValidation() {
        let start = Date()
        XCTAssertNil(EventFormValidation.validateDates(startAt: start, endAt: nil))
        XCTAssertNil(EventFormValidation.validateDates(startAt: start, endAt: start.addingTimeInterval(3600)))
        XCTAssertNotNil(EventFormValidation.validateDates(startAt: start, endAt: start.addingTimeInterval(-3600)))
    }

    func testEventTicketUrlValidation() {
        XCTAssertNil(EventFormValidation.validateTicketUrl(nil))
        XCTAssertNil(EventFormValidation.validateTicketUrl("https://tickets.example.com"))
        XCTAssertNotNil(EventFormValidation.validateTicketUrl("ftp://tickets.example.com"))
        XCTAssertNotNil(EventFormValidation.validateTicketUrl("not-a-url"))
    }

    func testEventCapacityValidation() {
        XCTAssertNil(EventFormValidation.validateCapacity(nil))
        XCTAssertNil(EventFormValidation.validateCapacity(50))
        XCTAssertNotNil(EventFormValidation.validateCapacity(0))
        XCTAssertNotNil(EventFormValidation.validateCapacity(-1))
    }

    private func makeCost(type: CostType, minAmount: Double? = nil, maxAmount: Double? = nil) -> Cost {
        Cost(type: type, minAmount: minAmount, maxAmount: maxAmount, currency: "USD", displayLabel: nil)
    }

    func testEventCostValidation() {
        XCTAssertNil(EventFormValidation.validateCost(nil))
        XCTAssertNil(EventFormValidation.validateCost(makeCost(type: .free)))
        XCTAssertNotNil(EventFormValidation.validateCost(makeCost(type: .fixed, minAmount: nil)))
        XCTAssertNotNil(EventFormValidation.validateCost(makeCost(type: .fixed, minAmount: -5)))
        XCTAssertNil(EventFormValidation.validateCost(makeCost(type: .fixed, minAmount: 10)))
        XCTAssertNotNil(EventFormValidation.validateCost(makeCost(type: .range, minAmount: 20, maxAmount: 10)))
        XCTAssertNil(EventFormValidation.validateCost(makeCost(type: .range, minAmount: 10, maxAmount: 20)))
    }

    func testEventFullFormValidation() {
        let start = Date()
        let errors = EventFormValidation.validate(
            title: "", description: nil, startAt: start, endAt: start.addingTimeInterval(-1),
            cost: nil, ticketUrl: "bad-url", capacity: 0
        )
        XCTAssertEqual(errors.count, 4)

        let clean = EventFormValidation.validate(
            title: "Live Jazz Night", description: "Great music", startAt: start, endAt: start.addingTimeInterval(3600),
            cost: makeCost(type: .free), ticketUrl: nil, capacity: 100
        )
        XCTAssertTrue(clean.isEmpty)
    }

    // MARK: SpecialFormValidation

    func testSpecialTitleValidation() {
        XCTAssertNotNil(SpecialFormValidation.validateTitle(""))
        XCTAssertNotNil(SpecialFormValidation.validateTitle(String(repeating: "a", count: Special.maxTitleLength + 1)))
        XCTAssertNil(SpecialFormValidation.validateTitle("Happy Hour"))
    }

    func testSpecialDateValidation() {
        let start = Date()
        XCTAssertNil(SpecialFormValidation.validateDates(startsAt: start, expiresAt: start.addingTimeInterval(3600)))
        XCTAssertNotNil(SpecialFormValidation.validateDates(startsAt: start, expiresAt: start))
    }

    func testSpecialPriceValidation() {
        XCTAssertTrue(SpecialFormValidation.validatePrices(originalPrice: nil, offerPrice: nil).isEmpty)
        XCTAssertEqual(SpecialFormValidation.validatePrices(originalPrice: -1, offerPrice: 5).count, 1)
        XCTAssertEqual(SpecialFormValidation.validatePrices(originalPrice: 10, offerPrice: 10).count, 1)
        XCTAssertTrue(SpecialFormValidation.validatePrices(originalPrice: 10, offerPrice: 5).isEmpty)
    }

    func testSpecialCouponCodeValidation() {
        XCTAssertNil(SpecialFormValidation.validateCouponCode(nil))
        XCTAssertNotNil(SpecialFormValidation.validateCouponCode(String(repeating: "A", count: Special.maxCouponCodeLength + 1)))
        XCTAssertNil(SpecialFormValidation.validateCouponCode("SAVE10"))
    }

    func testSpecialRedemptionChannelValidation() {
        XCTAssertNotNil(SpecialFormValidation.validateRedemptionChannel(inStore: false, online: false))
        XCTAssertNil(SpecialFormValidation.validateRedemptionChannel(inStore: true, online: false))
        XCTAssertNil(SpecialFormValidation.validateRedemptionChannel(inStore: false, online: true))
    }

    func testSpecialFullFormValidation() {
        let start = Date()
        let errors = SpecialFormValidation.validate(
            title: "", description: nil, startsAt: start, expiresAt: start, originalPrice: -1, offerPrice: -1,
            couponCode: nil, redemptionUrl: "bad", quantityCap: 0, inStore: false, online: false
        )
        XCTAssertFalse(errors.isEmpty)

        let clean = SpecialFormValidation.validate(
            title: "Happy Hour", description: "Half off drinks", startsAt: start, expiresAt: start.addingTimeInterval(3600),
            originalPrice: 10, offerPrice: 5, couponCode: "SAVE5", redemptionUrl: nil, quantityCap: 50,
            inStore: true, online: false
        )
        XCTAssertTrue(clean.isEmpty)
    }

    // MARK: BusinessManagementWriteMaps

    func testBusinessLocationUpdateMapOnlySetsProvidedFields() {
        let map = businessLocationUpdateMap(
            category: "food", address: nil, geo: nil, geohash: nil, city: nil, state: nil, country: nil, timezone: nil
        )
        XCTAssertEqual(map["category"] as? String, "food")
        XCTAssertNil(map["address"])
        XCTAssertNil(map["city"])
        XCTAssertNotNil(map["updatedAt"])
    }

    func testBusinessStatusTransitionMapSetsPublishedAtOnlyForActive() {
        let activated = businessStatusTransitionMap(status: .active)
        XCTAssertEqual(activated["status"] as? String, "active")
        XCTAssertNotNil(activated["publishedAt"])

        let deactivated = businessStatusTransitionMap(status: .inactive)
        XCTAssertEqual(deactivated["status"] as? String, "inactive")
        XCTAssertNil(deactivated["publishedAt"])
    }

    func testEventUpdateMapOnlySetsProvidedFields() {
        let map = eventUpdateMap(title: "New Title")
        XCTAssertEqual(map["title"] as? String, "New Title")
        XCTAssertNil(map["description"])
        XCTAssertNil(map["category"])
        XCTAssertNotNil(map["updatedAt"])
    }

    func testEventLifecycleMaps() {
        XCTAssertEqual(eventUnpublishMap()["status"] as? String, "unpublished")
        XCTAssertEqual(eventSoftDeleteMap()["status"] as? String, "removed")
    }

    func testSpecialUpdateMapOnlySetsProvidedFields() {
        let map = specialUpdateMap(offerPrice: 4.99)
        XCTAssertEqual(map["offerPrice"] as? Double, 4.99)
        XCTAssertNil(map["title"])
        XCTAssertNotNil(map["updatedAt"])
    }

    func testSpecialLifecycleMaps() {
        XCTAssertEqual(specialUnpublishMap()["status"] as? String, "unpublished")
        XCTAssertEqual(specialSoftDeleteMap()["status"] as? String, "removed")
    }

    func testBusinessHoursUpdateMapReusesBusinessMapperWriteMap() {
        let hours = BusinessHours(
            timezone: "America/Denver",
            weekly: ["monday": DayHours(closed: false, intervals: [OpeningInterval(opensAt: "09:00", closesAt: "17:00")])]
        )
        let map = businessHoursUpdateMap(hours: hours)
        let encodedHours = map["hours"] as? [String: Any]
        XCTAssertEqual(encodedHours?["timezone"] as? String, "America/Denver")
        XCTAssertNotNil(map["updatedAt"])
    }
}
