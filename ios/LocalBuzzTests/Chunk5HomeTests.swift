import XCTest
@testable import LocalBuzz

/// Unit tests for Chunk 5 (Home feed): ranking formula, sponsored placement,
/// category-chip visibility rules, and date-range math — mirrors the
/// coverage intent of Android's `HomeFeedRankerTest`/
/// `SponsoredPlacementPolicyTest`/`HomeCategoryChipTest`/`HomeDateRangesTest`.
/// Firestore-backed pieces (`HomeViewModel`'s repository calls) are not
/// exercised here, matching this codebase's established "pure-logic unit
/// tests don't spin up an emulator" convention (see `Chunk3bDataModelTests`).
final class Chunk5HomeTests: XCTestCase {

    // MARK: HomeFeedRanker

    func testScoreIsMaximalAtCenterWithMatchingSignals() {
        let now = Date()
        let input = RankingInput(
            distanceMiles: 0, radiusMiles: 10, startAt: now.addingTimeInterval(3600), now: now,
            matchesSelectedInterest: true, isVerified: true, popularityScore: 100, createdAt: now
        )
        XCTAssertEqual(HomeFeedRanker.score(input), 1.0, accuracy: 0.0001)
    }

    func testScoreDecaysWithDistance() {
        let now = Date()
        let near = RankingInput(distanceMiles: 1, radiusMiles: 10, startAt: nil, now: now, matchesSelectedInterest: false, isVerified: false, popularityScore: 0)
        let far = RankingInput(distanceMiles: 9, radiusMiles: 10, startAt: nil, now: now, matchesSelectedInterest: false, isVerified: false, popularityScore: 0)
        XCTAssertGreaterThan(HomeFeedRanker.score(near), HomeFeedRanker.score(far))
    }

    func testBusinessWithNoStartTimeGetsNeutralTimeScore() {
        let now = Date()
        let input = RankingInput(distanceMiles: 0, radiusMiles: 10, startAt: nil, now: now, matchesSelectedInterest: false, isVerified: false, popularityScore: 0)
        // 0.30 (distance=1.0) + 0.25*0.5 (neutral time) + 0 + 0 + 0 + 0.05*0.5 (neutral freshness, createdAt nil)
        XCTAssertEqual(HomeFeedRanker.score(input), 0.30 + 0.125 + 0.025, accuracy: 0.0001)
    }

    func testFreshnessScoreFloorsAtZeroBeyondWindow() {
        let now = Date()
        let old = RankingInput(
            distanceMiles: 0, radiusMiles: 10, startAt: nil, now: now, matchesSelectedInterest: false, isVerified: false,
            popularityScore: 0, createdAt: now.addingTimeInterval(-120 * 86400)
        )
        let fresh = RankingInput(
            distanceMiles: 0, radiusMiles: 10, startAt: nil, now: now, matchesSelectedInterest: false, isVerified: false,
            popularityScore: 0, createdAt: now
        )
        XCTAssertLessThan(HomeFeedRanker.score(old), HomeFeedRanker.score(fresh))
    }

    // MARK: SponsoredPlacementPolicy

    func testPlacementInsertsOneSponsoredAfterEverySixOrganic() {
        let organic = Array(1...13)
        let sponsored = [101, 102, 103]
        let result = SponsoredPlacementPolicy.place(organicRanked: organic, sponsoredRanked: sponsored, isSponsoredEligible: true)
        // positions (0-indexed): after 6th organic (index 5) -> sponsored[0]; after 12th organic -> sponsored[1]
        XCTAssertEqual(result, [1, 2, 3, 4, 5, 6, 101, 7, 8, 9, 10, 11, 12, 102, 13])
    }

    func testPlacementNeverDropsOrganicContent() {
        let organic = Array(1...20)
        let sponsored = [999]
        let result = SponsoredPlacementPolicy.place(organicRanked: organic, sponsoredRanked: sponsored, isSponsoredEligible: true)
        XCTAssertEqual(result.filter { organic.contains($0) }.count, organic.count)
    }

    func testPlacementShowsSponsoredAloneWhenNoOrganicContentExists() {
        let result = SponsoredPlacementPolicy.place(organicRanked: [Int](), sponsoredRanked: [1, 2], isSponsoredEligible: true)
        XCTAssertEqual(result, [1, 2])
    }

    func testPlacementSkipsSponsoredWhenIneligible() {
        let result = SponsoredPlacementPolicy.place(organicRanked: [1, 2, 3], sponsoredRanked: [9], isSponsoredEligible: false)
        XCTAssertEqual(result, [1, 2, 3])
    }

    // MARK: HomeCategoryChip

    func testSpecialsChipHidesTodayAndWeekendButNotNewBusinesses() {
        XCTAssertTrue(HomeCategoryChip.specials.hidesTodayWeekendSections)
        XCTAssertFalse(HomeCategoryChip.specials.hidesSpecialsSection)
        XCTAssertTrue(HomeCategoryChip.specials.hidesNewBusinessesSection)
    }

    func testEventsChipHidesSpecialsAndNewBusinessesButNotToday() {
        XCTAssertFalse(HomeCategoryChip.events.hidesTodayWeekendSections)
        XCTAssertTrue(HomeCategoryChip.events.hidesSpecialsSection)
        XCTAssertTrue(HomeCategoryChip.events.hidesNewBusinessesSection)
    }

    func testCategoryChipHidesNoSections() {
        XCTAssertFalse(HomeCategoryChip.food.hidesTodayWeekendSections)
        XCTAssertFalse(HomeCategoryChip.food.hidesSpecialsSection)
        XCTAssertFalse(HomeCategoryChip.food.hidesNewBusinessesSection)
        XCTAssertEqual(HomeCategoryChip.food.eventCategory, .food)
        XCTAssertEqual(HomeCategoryChip.food.businessCategoryFilter, "food")
    }

    func testFromIdFallsBackToAllForUnknownId() {
        XCTAssertEqual(HomeCategoryChip.fromId("not_a_real_chip"), .all)
        XCTAssertEqual(HomeCategoryChip.fromId(nil), .all)
        XCTAssertEqual(HomeCategoryChip.fromId("live_music"), .music)
    }

    // MARK: HomeDateRanges

    func testNext5DaysRangeCoversTodayThroughFourDaysOut() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Denver")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 3, day: 10, hour: 14))!
        let range = HomeDateRanges.next5DaysRange(now: now, zone: calendar.timeZone)
        let expectedStart = calendar.date(from: DateComponents(year: 2026, month: 3, day: 10))!
        let expectedEndDay = calendar.date(from: DateComponents(year: 2026, month: 3, day: 15))!
        XCTAssertEqual(range.lowerBound, expectedStart)
        XCTAssertLessThan(range.upperBound, expectedEndDay)
        XCTAssertGreaterThan(range.upperBound, calendar.date(from: DateComponents(year: 2026, month: 3, day: 14, hour: 23, minute: 59))!)
    }

    func testWeekendRangeOnAWeekdayIsUpcomingFriday() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Denver")!
        // 2026-03-10 is a Tuesday.
        let tuesday = calendar.date(from: DateComponents(year: 2026, month: 3, day: 10, hour: 9))!
        let range = HomeDateRanges.weekendRange(now: tuesday, zone: calendar.timeZone)
        let expectedFridayStart = calendar.date(from: DateComponents(year: 2026, month: 3, day: 13, hour: 17))!
        XCTAssertEqual(range.lowerBound, expectedFridayStart)
    }

    func testWeekendRangeOnASaturdayIsTheCurrentWeekend() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Denver")!
        // 2026-03-14 is a Saturday.
        let saturday = calendar.date(from: DateComponents(year: 2026, month: 3, day: 14, hour: 9))!
        let range = HomeDateRanges.weekendRange(now: saturday, zone: calendar.timeZone)
        let expectedFridayStart = calendar.date(from: DateComponents(year: 2026, month: 3, day: 13, hour: 17))!
        XCTAssertEqual(range.lowerBound, expectedFridayStart)
    }

    func testOverlapsTreatsMissingEndAsLastingThroughStartDay() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Denver")!
        let startAt = calendar.date(from: DateComponents(year: 2026, month: 3, day: 10, hour: 22))!
        let rangeStart = calendar.date(from: DateComponents(year: 2026, month: 3, day: 10, hour: 23, minute: 30))!
        let rangeEnd = calendar.date(from: DateComponents(year: 2026, month: 3, day: 11, hour: 1))!
        XCTAssertTrue(HomeDateRanges.overlaps(startAt: startAt, endAt: nil, zone: calendar.timeZone, rangeStart: rangeStart, rangeEnd: rangeEnd))
    }

    func testZoneForEventPrefersEventTimezoneOverFallback() {
        let fallback = TimeZone(identifier: "America/Denver")!
        XCTAssertEqual(HomeDateRanges.zoneForEvent(eventTimezone: "America/New_York", fallbackZone: fallback), TimeZone(identifier: "America/New_York"))
        XCTAssertEqual(HomeDateRanges.zoneForEvent(eventTimezone: "not_a_zone", fallbackZone: fallback), fallback)
        XCTAssertEqual(HomeDateRanges.zoneForEvent(eventTimezone: nil, fallbackZone: fallback), fallback)
    }

    // MARK: SectionUiState

    func testFromItemsReturnsEmptyForNoItems() {
        let state: SectionUiState<Int> = .fromItems([], hasMore: true)
        if case .empty = state {} else { XCTFail("expected .empty") }
    }

    func testFromItemsReturnsContentForNonEmptyItems() {
        let state: SectionUiState<Int> = .fromItems([1, 2], hasMore: true)
        if case .content(let items, let hasMore) = state {
            XCTAssertEqual(items, [1, 2])
            XCTAssertTrue(hasMore)
        } else {
            XCTFail("expected .content")
        }
    }
}
