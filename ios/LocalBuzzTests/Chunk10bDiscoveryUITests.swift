import XCTest
@testable import LocalBuzz

/// Pure-logic tests for Chunk 10b (Gemini event discovery UI) — same
/// "extract pure computation, unit-test that directly" precedent as
/// `Chunk9bTripsTests`. `TripEventDiscoveryViewModel` itself is thin glue
/// over `AppDependencies`' Firebase/Gemini-backed repositories (the same
/// accepted ViewModel test gap every UI chunk carries); `EventDiscoveryContracts`/
/// `EventDiscoveryCandidateValidator`/`GeminiExternalEventDiscoveryService`
/// are already fully covered by `Chunk10EventDiscoveryTests` (Chunk 10a).
final class Chunk10bDiscoveryUITests: XCTestCase {

    // MARK: CategoryDisplay

    func testDiscoveryDisplayNameCoversEveryCategory() {
        XCTAssertEqual(EventCategory.food.discoveryDisplayName, "Food & Drink")
        XCTAssertEqual(EventCategory.liveMusic.discoveryDisplayName, "Live Music")
        XCTAssertEqual(EventCategory.artsCulture.discoveryDisplayName, "Arts & Culture")
        XCTAssertEqual(EventCategory.other.discoveryDisplayName, "Other")
        XCTAssertEqual(EventCategory.unknown.discoveryDisplayName, "Other")
    }

    func testSelectableCategoriesExcludeUnknownOnly() {
        XCTAssertFalse(discoverySelectableCategories.contains(.unknown))
        XCTAssertEqual(discoverySelectableCategories.count, EventCategory.allCases.count - 1)
    }

    func testDiscoveryIconFallsBackToCalendarForNilCategory() {
        let none: EventCategory? = nil
        XCTAssertEqual(none.discoveryIcon, "calendar")
        XCTAssertEqual(none.discoveryAccent, .neutral)
    }

    func testRadiusOptionsAreInAscendingOrder() {
        XCTAssertEqual(discoveryRadiusOptionsMiles, discoveryRadiusOptionsMiles.sorted())
        XCTAssertEqual(discoveryRadiusOptionsMiles, [10.0, 25.0, 50.0, 100.0])
    }

    // MARK: VerificationStatusText

    func testOnlySourceConfirmedIsPositive() {
        XCTAssertTrue(EventDiscoveryVerificationStatus.sourceConfirmed.statusText.isPositive)
        XCTAssertFalse(EventDiscoveryVerificationStatus.partialInformation.statusText.isPositive)
        XCTAssertFalse(EventDiscoveryVerificationStatus.lowConfidence.statusText.isPositive)
        XCTAssertFalse(EventDiscoveryVerificationStatus.unknown.statusText.isPositive)
    }

    func testStatusTextNeverEmpty() {
        for status: EventDiscoveryVerificationStatus in [.sourceConfirmed, .partialInformation, .lowConfidence, .unknown] {
            XCTAssertFalse(status.statusText.text.isEmpty)
        }
    }

    // MARK: TripEventDiscoveryUiState

    private func makeGeo() -> GeoLocation { GeoLocation(latitude: 39.7392, longitude: -104.9903) }
    private func makeQuota(remaining: Int) -> EventDiscoveryQuotaState {
        EventDiscoveryQuotaState(used: 5 - remaining, limit: 5, remaining: remaining, resetDate: CalendarDate(isoString: "2026-06-02"))
    }

    func testCanSearchRequiresDestinationAndDates() {
        var state = TripEventDiscoveryUiState()
        XCTAssertFalse(state.canSearch)
        state.destinationGeo = makeGeo()
        state.startDate = CalendarDate(isoString: "2026-06-01")
        state.endDate = CalendarDate(isoString: "2026-06-05")
        XCTAssertTrue(state.canSearch)
    }

    func testCanSearchIsFalseWhenQuotaExhausted() {
        var state = TripEventDiscoveryUiState()
        state.destinationGeo = makeGeo()
        state.startDate = CalendarDate(isoString: "2026-06-01")
        state.endDate = CalendarDate(isoString: "2026-06-05")
        state.quota = makeQuota(remaining: 0)
        XCTAssertFalse(state.canSearch)
    }

    func testIsSearchingReflectsSearchPhase() {
        var state = TripEventDiscoveryUiState()
        XCTAssertFalse(state.isSearching)
        state.searchPhase = .checkingCache
        XCTAssertTrue(state.isSearching)
    }
}
