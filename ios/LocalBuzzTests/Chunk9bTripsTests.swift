import XCTest
@testable import LocalBuzz

/// Pure-logic tests for Chunk 9b (Trips Core UI) — the same "extract pure
/// computation, unit-test that directly" precedent Chunk 6's
/// `ExploreResultsBuilder`/`ExploreCardSupport` tests established. Every
/// screen's `ViewModel` itself is thin glue over `AppDependencies`'
/// Firebase-backed `TripRepository`/`EventRepository`/etc — same "known
/// ViewModel/Compose test gap" every prior UI chunk (5, 6) already accepted,
/// not a new gap this chunk introduces. 9a's own test file already covers
/// every pure algorithm (`DayGrouper`/`ConflictDetector`/
/// `ItineraryDistanceCalculator`/`TripValidation`/`BasicItineraryOptimizer`/
/// mappers) this chunk's screens call into.
final class Chunk9bTripsTests: XCTestCase {

    // MARK: CreateTripStep.relevantValidationKeys

    func testRelevantValidationKeysGateOnlyTheCurrentStepsFields() {
        XCTAssertEqual(CreateTripStep.basics.relevantValidationKeys, ["name", "destination"])
        XCTAssertEqual(CreateTripStep.dates.relevantValidationKeys, ["startDate", "endDate"])
        XCTAssertEqual(CreateTripStep.interests.relevantValidationKeys, ["interests"])
        XCTAssertEqual(CreateTripStep.budget.relevantValidationKeys, [])
        XCTAssertEqual(CreateTripStep.pace.relevantValidationKeys, [])
        XCTAssertEqual(CreateTripStep.transport.relevantValidationKeys, [])
        XCTAssertEqual(CreateTripStep.review.relevantValidationKeys, [])
    }

    func testCreateTripStepTotalStepsMatchesCaseCount() {
        XCTAssertEqual(CreateTripStep.totalSteps, 7)
    }

    // MARK: Cost.toLabel()

    func testCostToLabelFreeIsAlwaysFree() {
        let cost = Cost(type: .free, minAmount: nil, maxAmount: nil, currency: nil, displayLabel: nil)
        XCTAssertEqual(cost.toLabel(), "Free")
    }

    func testCostToLabelFixedWholeDollarAmountHasNoDecimal() {
        let cost = Cost(type: .fixed, minAmount: 20, maxAmount: nil, currency: "USD", displayLabel: nil)
        XCTAssertEqual(cost.toLabel(), "$20")
    }

    func testCostToLabelFixedFractionalAmountKeepsDecimal() {
        let cost = Cost(type: .fixed, minAmount: 19.5, maxAmount: nil, currency: "USD", displayLabel: nil)
        XCTAssertEqual(cost.toLabel(), "$19.5")
    }

    func testCostToLabelFixedNonUSDCurrencyUsesCodePrefixNotSymbol() {
        let cost = Cost(type: .fixed, minAmount: 20, maxAmount: nil, currency: "CAD", displayLabel: nil)
        XCTAssertEqual(cost.toLabel(), "CAD 20")
    }

    func testCostToLabelFixedNilMinAmountReturnsNil() {
        let cost = Cost(type: .fixed, minAmount: nil, maxAmount: nil, currency: "USD", displayLabel: nil)
        XCTAssertNil(cost.toLabel())
    }

    func testCostToLabelRangeFormatsBothEnds() {
        let cost = Cost(type: .range, minAmount: 10, maxAmount: 25, currency: "USD", displayLabel: nil)
        XCTAssertEqual(cost.toLabel(), "$10–$25")
    }

    func testCostToLabelRangeFallsBackToDisplayLabelWhenBoundsMissing() {
        let cost = Cost(type: .range, minAmount: nil, maxAmount: nil, currency: "USD", displayLabel: "Varies")
        XCTAssertEqual(cost.toLabel(), "Varies")
    }

    func testCostToLabelUnknownReturnsDisplayLabel() {
        let cost = Cost(type: .unknown, minAmount: nil, maxAmount: nil, currency: nil, displayLabel: "Call for pricing")
        XCTAssertEqual(cost.toLabel(), "Call for pricing")
    }

    // MARK: Hashable additions (Picker/ForEach support)

    func testTripPaceAndTransportModeAreHashableForPickerUse() {
        XCTAssertEqual(Set([TripPace.balanced, .balanced, .relaxed]).count, 2)
        XCTAssertEqual(Set([TransportMode.mixed, .mixed, .walking]).count, 2)
    }

    func testTripItemTypeIsHashableForForEachUse() {
        XCTAssertEqual(Set(editableItemTypes).count, editableItemTypes.count)
    }
}
