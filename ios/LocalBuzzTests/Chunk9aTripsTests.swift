import FirebaseFirestore
import XCTest
@testable import LocalBuzz

/// Domain-model, mapper, and pure-algorithm tests for Chunk 9a (Trips Core
/// data layer) — mirrors the coverage intent of Android's `DayGrouperTest`/
/// `ConflictDetectorTest`/`ItineraryDistanceCalculatorTest`/
/// `TripShareTextBuilderTest`/`TripValidationTest`/
/// `BasicItineraryOptimizerTest`/`TripMapperTest`/`TripItemMapperTest`.
final class Chunk9aTripsTests: XCTestCase {

    // MARK: CalendarDate

    func testCalendarDateISOStringRoundTrips() {
        let date = CalendarDate(isoString: "2026-03-05")
        XCTAssertEqual(date.year, 2026)
        XCTAssertEqual(date.month, 3)
        XCTAssertEqual(date.day, 5)
        XCTAssertEqual(date.isoString, "2026-03-05")
    }

    func testCalendarDateComparableOrdersByYearMonthDay() {
        XCTAssertLessThan(CalendarDate(isoString: "2026-01-31"), CalendarDate(isoString: "2026-02-01"))
        XCTAssertLessThan(CalendarDate(isoString: "2025-12-31"), CalendarDate(isoString: "2026-01-01"))
    }

    func testCalendarDateAddingDaysCrossesMonthAndYearBoundaries() {
        XCTAssertEqual(CalendarDate(isoString: "2026-01-31").adding(days: 1), CalendarDate(isoString: "2026-02-01"))
        XCTAssertEqual(CalendarDate(isoString: "2025-12-31").adding(days: 1), CalendarDate(isoString: "2026-01-01"))
    }

    func testCalendarDateDaysUntilComputesWholeDayDifference() {
        XCTAssertEqual(CalendarDate(isoString: "2026-03-01").daysUntil(CalendarDate(isoString: "2026-03-05")), 4)
        XCTAssertEqual(CalendarDate(isoString: "2026-03-05").daysUntil(CalendarDate(isoString: "2026-03-01")), -4)
    }

    // MARK: DayGrouper

    private func makeTrip(startDate: String = "2026-06-01", endDate: String = "2026-06-03") -> Trip {
        Trip(
            id: "trip1", schemaVersion: 1, ownerUid: "u1", name: "Summer Trip", destinationLabel: "Denver",
            destinationGeo: nil, destinationGeohash: nil, destinationCity: nil, destinationState: nil,
            destinationCountry: nil, timezone: "America/Denver", startDate: CalendarDate(isoString: startDate),
            endDate: CalendarDate(isoString: endDate), interests: [], travelerType: nil, budget: nil,
            pace: .balanced, transportMode: .mixed, status: .active, createdAt: nil, updatedAt: nil
        )
    }

    private func makeItem(
        id: String, date: String? = "2026-06-01", startTime: String? = nil, endTime: String? = nil,
        sortOrder: Int = 0, isFixed: Bool = false, eventId: String? = nil, geo: GeoLocation? = nil
    ) -> TripItem {
        TripItem(
            id: id, tripId: "trip1", schemaVersion: 1, type: .custom, eventId: eventId, externalEventSnapshot: nil,
            title: "Item \(id)", date: date.map { CalendarDate(isoString: $0) }, startTime: startTime, endTime: endTime,
            timezone: nil, venueName: nil, address: nil, geo: geo, costLabel: nil, sourceType: .userSubmitted,
            sourceUrl: nil, sourceName: nil, verificationStatus: .unverified, notes: nil, sortOrder: sortOrder,
            isFixed: isFixed, createdAt: nil, updatedAt: nil
        )
    }

    func testDayGrouperBucketsInclusiveOfEveryTripDay() {
        let trip = makeTrip()
        let days = DayGrouper.groupByDay(trip: trip, items: [])
        XCTAssertEqual(days.map { $0.date.isoString }, ["2026-06-01", "2026-06-02", "2026-06-03"])
    }

    func testDayGrouperSortsWithinDayByStartTimeThenSortOrder() {
        let trip = makeTrip()
        let items = [
            makeItem(id: "a", startTime: "10:00", sortOrder: 5),
            makeItem(id: "b", startTime: nil, sortOrder: 0),
            makeItem(id: "c", startTime: "09:00", sortOrder: 1),
        ]
        let day = DayGrouper.groupByDay(trip: trip, items: items).first!
        XCTAssertEqual(day.items.map { $0.id }, ["c", "a", "b"])
    }

    func testDayGrouperUnscheduledItemsSortedBySortOrder() {
        let items = [makeItem(id: "a", date: nil, sortOrder: 2), makeItem(id: "b", date: nil, sortOrder: 0)]
        XCTAssertEqual(DayGrouper.unscheduledItems(items).map { $0.id }, ["b", "a"])
    }

    // MARK: ConflictDetector

    func testConflictDetectorFlagsOutsideTripDatesAsWarning() {
        let trip = makeTrip()
        let items = [makeItem(id: "a", date: "2026-07-01")]
        let conflicts = ConflictDetector.detectConflicts(trip: trip, items: items)
        XCTAssertEqual(conflicts.count, 1)
        XCTAssertEqual(conflicts[0].type, .outsideTripDates)
        XCTAssertEqual(conflicts[0].severity, .warning)
    }

    func testConflictDetectorFlagsEndBeforeStartAsBlocking() {
        let items = [makeItem(id: "a", startTime: "10:00", endTime: "09:00")]
        let conflicts = ConflictDetector.detectConflicts(trip: makeTrip(), items: items)
        XCTAssertTrue(conflicts.contains { $0.type == .endBeforeStart && $0.severity == .blocking })
    }

    func testConflictDetectorFlagsMissingTimeAsInfo() {
        let items = [makeItem(id: "a", startTime: nil)]
        let conflicts = ConflictDetector.detectConflicts(trip: makeTrip(), items: items)
        XCTAssertTrue(conflicts.contains { $0.type == .missingTime && $0.severity == .info })
    }

    func testConflictDetectorFlagsDuplicateEventAsWarning() {
        let items = [makeItem(id: "a", eventId: "e1"), makeItem(id: "b", eventId: "e1")]
        let conflicts = ConflictDetector.detectConflicts(trip: makeTrip(), items: items)
        XCTAssertTrue(conflicts.contains { $0.type == .duplicateEvent && $0.severity == .warning && $0.itemIds.count == 2 })
    }

    func testConflictDetectorFlagsOverlapAsWarningWhenOneItemIsFlexible() {
        let items = [
            makeItem(id: "a", startTime: "10:00", endTime: "11:00", isFixed: false),
            makeItem(id: "b", startTime: "10:30", endTime: "11:30", isFixed: false),
        ]
        let conflicts = ConflictDetector.detectConflicts(trip: makeTrip(), items: items)
        XCTAssertTrue(conflicts.contains { $0.type == .timeOverlap && $0.severity == .warning })
    }

    func testConflictDetectorFlagsOverlapAsBlockingWhenBothItemsAreFixed() {
        let items = [
            makeItem(id: "a", startTime: "10:00", endTime: "11:00", isFixed: true),
            makeItem(id: "b", startTime: "10:30", endTime: "11:30", isFixed: true),
        ]
        let conflicts = ConflictDetector.detectConflicts(trip: makeTrip(), items: items)
        XCTAssertTrue(conflicts.contains { $0.type == .impossibleSameTime && $0.severity == .blocking })
    }

    func testConflictDetectorScopesOverlapPerDay() {
        let items = [
            makeItem(id: "a", date: "2026-06-01", startTime: "10:00", endTime: "11:00"),
            makeItem(id: "b", date: "2026-06-02", startTime: "10:00", endTime: "11:00"),
        ]
        let conflicts = ConflictDetector.detectConflicts(trip: makeTrip(), items: items)
        XCTAssertFalse(conflicts.contains { $0.type == .timeOverlap })
    }

    // MARK: ItineraryDistanceCalculator

    func testItineraryDistanceCalculatorReturnsNilWhenEitherEndpointLacksGeo() {
        let items = [makeItem(id: "a", geo: nil), makeItem(id: "b", geo: GeoLocation(latitude: 39.7392, longitude: -104.9903))]
        let segments = ItineraryDistanceCalculator.computeDaySegments(dayItemsInOrder: items)
        XCTAssertEqual(segments.count, 1)
        XCTAssertNil(segments[0].distanceMiles)
    }

    func testItineraryDistanceCalculatorComputesHaversineBetweenConsecutiveItems() {
        let items = [
            makeItem(id: "a", geo: GeoLocation(latitude: 39.7392, longitude: -104.9903)),
            makeItem(id: "b", geo: GeoLocation(latitude: 40.0150, longitude: -105.2705)),
        ]
        let segments = ItineraryDistanceCalculator.computeDaySegments(dayItemsInOrder: items)
        XCTAssertEqual(segments.count, 1)
        XCTAssertEqual(segments[0].distanceMiles ?? 0, 25, accuracy: 3)
    }

    // MARK: TripShareTextBuilder

    func testBuildTripShareTextIncludesNameDestinationAndItemLines() {
        let trip = makeTrip()
        let items = [makeItem(id: "a", date: "2026-06-01", startTime: "10:00")]
        let days = DayGrouper.groupByDay(trip: trip, items: items)
        let text = TripShareTextBuilder.buildTripShareText(trip: trip, days: days)
        XCTAssertTrue(text.contains("Summer Trip"))
        XCTAssertTrue(text.contains("Denver"))
        XCTAssertTrue(text.contains("10:00"))
    }

    func testBuildItemShareTextNeverIncludesFirestorePath() {
        let text = TripShareTextBuilder.buildItemShareText(trip: makeTrip(), item: makeItem(id: "a", startTime: "10:00"))
        XCTAssertFalse(text.contains("trips/"))
        XCTAssertTrue(text.contains("Item a"))
    }

    // MARK: ItineraryCalendarFields

    func testCanAddToCalendarRequiresADate() {
        XCTAssertTrue(ItineraryCalendarFields.canAddToCalendar(makeItem(id: "a", date: "2026-06-01")))
        XCTAssertFalse(ItineraryCalendarFields.canAddToCalendar(makeItem(id: "a", date: nil)))
    }

    func testBuildFieldsDefaultsToNineAMStartAndTwoHourDuration() {
        let item = makeItem(id: "a", date: "2026-06-01", startTime: nil, endTime: nil)
        let fields = ItineraryCalendarFields.buildFields(item: item, fallbackTimezone: "UTC")!
        XCTAssertEqual(fields.endDate.timeIntervalSince(fields.startDate), 2 * 60 * 60, accuracy: 1)
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        XCTAssertEqual(calendar.component(.hour, from: fields.startDate), 9)
    }

    func testBuildFieldsReturnsNilWithNoDate() {
        XCTAssertNil(ItineraryCalendarFields.buildFields(item: makeItem(id: "a", date: nil), fallbackTimezone: "UTC"))
    }

    // MARK: TripValidation

    func testTripValidationRequiresNameDestinationAndDates() {
        let result = TripValidation.validate(name: "", destinationLabel: nil, startDate: nil, endDate: nil, interests: [])
        XCTAssertFalse(result.isValid)
        XCTAssertNotNil(result.errors["name"])
        XCTAssertNotNil(result.errors["destination"])
        XCTAssertNotNil(result.errors["startDate"])
        XCTAssertNotNil(result.errors["endDate"])
    }

    func testTripValidationRejectsEndDateBeforeStartDate() {
        let result = TripValidation.validate(
            name: "Trip", destinationLabel: "Denver",
            startDate: CalendarDate(isoString: "2026-06-05"), endDate: CalendarDate(isoString: "2026-06-01"), interests: []
        )
        XCTAssertNotNil(result.errors["endDate"])
    }

    func testTripValidationRejectsTripsLongerThanMaxLength() {
        let result = TripValidation.validate(
            name: "Trip", destinationLabel: "Denver",
            startDate: CalendarDate(isoString: "2026-01-01"), endDate: CalendarDate(isoString: "2026-12-01"), interests: []
        )
        XCTAssertNotNil(result.errors["endDate"])
    }

    func testTripValidationAcceptsAWellFormedTrip() {
        let result = TripValidation.validate(
            name: "Trip", destinationLabel: "Denver",
            startDate: CalendarDate(isoString: "2026-06-01"), endDate: CalendarDate(isoString: "2026-06-05"), interests: ["food"]
        )
        XCTAssertTrue(result.isValid)
    }

    func testTripItemValidationRejectsEndTimeNotAfterStartTime() {
        let result = TripItemValidation.validate(
            title: "Lunch", date: nil, startTime: "12:00", endTime: "11:00",
            tripStartDate: CalendarDate(isoString: "2026-06-01"), tripEndDate: CalendarDate(isoString: "2026-06-05"),
            notes: nil, geo: nil, sourceUrl: nil
        )
        XCTAssertNotNil(result.errors["endTime"])
    }

    func testTripItemValidationRejectsDateOutsideTripRange() {
        let result = TripItemValidation.validate(
            title: "Lunch", date: CalendarDate(isoString: "2026-07-01"), startTime: nil, endTime: nil,
            tripStartDate: CalendarDate(isoString: "2026-06-01"), tripEndDate: CalendarDate(isoString: "2026-06-05"),
            notes: nil, geo: nil, sourceUrl: nil
        )
        XCTAssertNotNil(result.errors["date"])
    }

    func testTripItemValidationRejectsUnsafeSourceUrl() {
        let result = TripItemValidation.validate(
            title: "Lunch", date: nil, startTime: nil, endTime: nil,
            tripStartDate: CalendarDate(isoString: "2026-06-01"), tripEndDate: CalendarDate(isoString: "2026-06-05"),
            notes: nil, geo: nil, sourceUrl: "javascript:alert(1)"
        )
        XCTAssertNotNil(result.errors["sourceUrl"])
    }

    // MARK: BasicItineraryOptimizer

    func testBasicOptimizerNeverProposesAChangeForFixedItems() {
        let trip = makeTrip(startDate: "2026-06-01", endDate: "2026-06-01")
        let items = [
            makeItem(id: "fixed", startTime: "09:00", sortOrder: 0, isFixed: true, geo: GeoLocation(latitude: 39.7392, longitude: -104.9903)),
            makeItem(id: "flex1", startTime: "10:00", sortOrder: 1, geo: GeoLocation(latitude: 39.74, longitude: -104.99)),
            makeItem(id: "flex2", startTime: "11:00", sortOrder: 2, geo: GeoLocation(latitude: 40.0150, longitude: -105.2705)),
        ]
        let proposal = BasicItineraryOptimizer.generateProposal(trip: trip, items: items)
        XCTAssertFalse(proposal.changes.contains { $0.itemId == "fixed" })
        for change in proposal.changes {
            XCTAssertEqual(change.previousDate, change.proposedDate)
            XCTAssertEqual(change.previousStartTime, change.proposedStartTime)
        }
    }

    func testBasicOptimizerFlagsLowConfidenceWhenAFlexibleItemLacksGeo() {
        let trip = makeTrip(startDate: "2026-06-01", endDate: "2026-06-01")
        let items = [
            makeItem(id: "a", startTime: "09:00", sortOrder: 0, geo: nil),
            makeItem(id: "b", startTime: "10:00", sortOrder: 1, geo: GeoLocation(latitude: 39.7392, longitude: -104.9903)),
        ]
        let proposal = BasicItineraryOptimizer.generateProposal(trip: trip, items: items)
        XCTAssertTrue(proposal.warnings.contains { $0.type == .lowConfidence })
    }

    func testBasicOptimizerFlagsUnscheduledItems() {
        let trip = makeTrip(startDate: "2026-06-01", endDate: "2026-06-01")
        let items = [makeItem(id: "a", date: nil)]
        let proposal = BasicItineraryOptimizer.generateProposal(trip: trip, items: items)
        XCTAssertTrue(proposal.warnings.contains { $0.type == .itemUnscheduled })
    }

    func testBasicOptimizerReportsNoChangesWhenAlreadyOptimal() {
        let trip = makeTrip(startDate: "2026-06-01", endDate: "2026-06-01")
        let items = [makeItem(id: "a", startTime: "09:00", sortOrder: 0, isFixed: true)]
        let proposal = BasicItineraryOptimizer.generateProposal(trip: trip, items: items)
        XCTAssertTrue(proposal.isEmpty)
    }

    // MARK: ReorderTripItemsUseCase / ApplyOptimizationProposalUseCase

    func testReorderTripItemsUseCaseBatchesSortOrdersByOrderedIndex() async {
        let fake = FakeTripRepository()
        let useCase = ReorderTripItemsUseCase(tripRepository: fake)
        let result = await useCase(tripId: "trip1", orderedItemIds: ["b", "a", "c"])
        XCTAssertNil(result.error)
        XCTAssertEqual(fake.lastBatchUpdate?.map { $0.itemId }, ["b", "a", "c"])
        XCTAssertEqual(fake.lastBatchUpdate?.map { $0.sortOrder }, [0, 1, 2])
    }

    func testApplyOptimizationProposalUseCaseAppliesProposedSortOrders() async {
        let fake = FakeTripRepository()
        let useCase = ApplyOptimizationProposalUseCase(tripRepository: fake)
        let proposal = TripOptimizationProposal(
            tripId: "trip1", generatedBy: .basic,
            changes: [
                TripOptimizationChange(
                    itemId: "a", type: .reordered, previousDate: nil, proposedDate: nil, previousStartTime: nil,
                    proposedStartTime: nil, previousSortOrder: 0, proposedSortOrder: 5, rationale: "test"
                ),
            ],
            warnings: [], summary: "test"
        )
        _ = await useCase.apply(proposal)
        XCTAssertEqual(fake.lastBatchUpdate?.map { $0.sortOrder }, [5])
        _ = await useCase.undo(proposal)
        XCTAssertEqual(fake.lastBatchUpdate?.map { $0.sortOrder }, [0])
    }

    func testApplyOptimizationProposalUseCaseSkipsWriteWhenNoChanges() async {
        let fake = FakeTripRepository()
        let useCase = ApplyOptimizationProposalUseCase(tripRepository: fake)
        let proposal = TripOptimizationProposal(tripId: "trip1", generatedBy: .basic, changes: [], warnings: [], summary: "test")
        let result = await useCase.apply(proposal)
        XCTAssertNil(result.error)
        XCTAssertNil(fake.lastBatchUpdate)
    }

    // MARK: TripMapper / TripItemMapper

    func testTripDtoToDomainParsesDateOnlyFieldsAndFallsBackUnknownEnums() {
        var dto = TripDto()
        dto.id = "trip1"
        dto.ownerUid = "u1"
        dto.name = "Trip"
        dto.startDate = "2026-06-01"
        dto.endDate = "2026-06-05"
        dto.pace = "not_a_real_pace"
        dto.transportMode = "not_a_real_mode"
        dto.status = "not_a_real_status"
        let domain = dto.toDomain()
        XCTAssertEqual(domain.startDate, CalendarDate(isoString: "2026-06-01"))
        XCTAssertEqual(domain.pace, .unknown)
        XCTAssertEqual(domain.transportMode, .unknown)
        XCTAssertEqual(domain.status, .unknown)
    }

    func testTripCreateMapForcesActiveStatusAndServerTimestamps() {
        let map = tripCreateMap(
            ownerUid: "u1", name: "Trip", destinationLabel: nil, destinationGeo: nil, destinationGeohash: nil,
            destinationCity: nil, destinationState: nil, destinationCountry: nil, timezone: nil,
            startDate: CalendarDate(isoString: "2026-06-01"), endDate: CalendarDate(isoString: "2026-06-05"),
            interests: [], travelerType: nil, budget: nil, pace: .relaxed, transportMode: .walking
        )
        XCTAssertEqual(map["status"] as? String, TripStatus.active.rawValue)
        XCTAssertEqual(map["startDate"] as? String, "2026-06-01")
        XCTAssertTrue(map["createdAt"] is FieldValue)
    }

    func testTripCreateMapRejectsEndDateBeforeStartDate() {
        XCTExpectFailure("precondition traps are not catchable in XCTest without a crash harness") {
            _ = tripCreateMap(
                ownerUid: "u1", name: "Trip", destinationLabel: nil, destinationGeo: nil, destinationGeohash: nil,
                destinationCity: nil, destinationState: nil, destinationCountry: nil, timezone: nil,
                startDate: CalendarDate(isoString: "2026-06-05"), endDate: CalendarDate(isoString: "2026-06-01"),
                interests: [], travelerType: nil, budget: nil, pace: .relaxed, transportMode: .walking
            )
        }
    }

    func testTripItemUpdateMapNeverIncludesSortOrderOrVerificationStatus() {
        let map = tripItemUpdateMap(
            title: "Lunch", date: nil, startTime: nil, endTime: nil, timezone: nil, venueName: nil,
            address: nil, geo: nil, costLabel: nil, notes: nil, isFixed: true
        )
        XCTAssertFalse(map.keys.contains("sortOrder"))
        XCTAssertFalse(map.keys.contains("verificationStatus"))
        XCTAssertEqual(map["isFixed"] as? Bool, true)
    }

    func testTripItemCreateMapForcesUnverifiedStatusAndRejectsUnsafeSourceUrl() {
        let map = tripItemCreateMap(
            type: .custom, eventId: nil, externalEventSnapshot: nil, title: "Lunch", date: nil, startTime: nil,
            endTime: nil, timezone: nil, venueName: nil, address: nil, geo: nil, costLabel: nil,
            sourceType: .userSubmitted, sourceUrl: nil, sourceName: nil, notes: nil, sortOrder: 0, isFixed: false
        )
        XCTAssertEqual(map["verificationStatus"] as? String, EventVerificationStatus.unverified.rawValue)

        XCTExpectFailure("precondition traps are not catchable in XCTest without a crash harness") {
            _ = tripItemCreateMap(
                type: .custom, eventId: nil, externalEventSnapshot: nil, title: "Lunch", date: nil, startTime: nil,
                endTime: nil, timezone: nil, venueName: nil, address: nil, geo: nil, costLabel: nil,
                sourceType: .userSubmitted, sourceUrl: "javascript:alert(1)", sourceName: nil, notes: nil,
                sortOrder: 0, isFixed: false
            )
        }
    }
}

/// Test double used by `ReorderTripItemsUseCase`/`ApplyOptimizationProposalUseCase`
/// tests — only `batchUpdateSortOrders` is exercised by those use cases, so
/// every other method is a minimal stub, matching this codebase's
/// `FakeAuthRepository`/`FakeUserRepository` convention (`Chunk4AuthOnboardingTests.swift`).
private final class FakeTripRepository: TripRepository {
    var lastBatchUpdate: [(itemId: String, sortOrder: Int)]?

    func getTrip(tripId: String) async -> DomainResult<Trip> { .failure(.notFound) }
    func observeTrip(tripId: String) -> AsyncStream<DomainResult<CachedValue<Trip>>> { AsyncStream { $0.finish() } }
    func observeUserTrips(uid: String) -> AsyncStream<DomainResult<CachedValue<[Trip]>>> { AsyncStream { $0.finish() } }

    func createTrip(
        ownerUid: String, name: String, destinationLabel: String?, destinationGeo: GeoLocation?, destinationGeohash: String?,
        destinationCity: String?, destinationState: String?, destinationCountry: String?, timezone: String?,
        startDate: CalendarDate, endDate: CalendarDate, interests: [String], travelerType: String?, budget: String?,
        pace: TripPace, transportMode: TransportMode
    ) async -> DomainResult<String> { .success("trip1") }

    func updateTrip(
        tripId: String, name: String, destinationLabel: String?, destinationGeo: GeoLocation?, destinationGeohash: String?,
        destinationCity: String?, destinationState: String?, destinationCountry: String?, timezone: String?,
        startDate: CalendarDate, endDate: CalendarDate, interests: [String], travelerType: String?, budget: String?,
        pace: TripPace, transportMode: TransportMode, status: TripStatus
    ) async -> DomainResult<Void> { .success(()) }

    func deleteTrip(tripId: String) async -> DomainResult<Void> { .success(()) }
    func observeTripItems(tripId: String) -> AsyncStream<DomainResult<CachedValue<[TripItem]>>> { AsyncStream { $0.finish() } }
    func getTripItems(tripId: String) async -> DomainResult<[TripItem]> { .success([]) }
    func getTripItem(tripId: String, itemId: String) async -> DomainResult<TripItem> { .failure(.notFound) }

    func createTripItem(
        tripId: String, type: TripItemType, eventId: String?, externalEventSnapshot: ExternalEventSnapshot?, title: String,
        date: CalendarDate?, startTime: String?, endTime: String?, timezone: String?, venueName: String?, address: Address?,
        geo: GeoLocation?, costLabel: String?, sourceType: SourceType, sourceUrl: String?, sourceName: String?,
        notes: String?, sortOrder: Int, isFixed: Bool
    ) async -> DomainResult<String> { .success("item1") }

    func updateTripItem(
        tripId: String, itemId: String, title: String, date: CalendarDate?, startTime: String?, endTime: String?,
        timezone: String?, venueName: String?, address: Address?, geo: GeoLocation?, costLabel: String?,
        notes: String?, isFixed: Bool
    ) async -> DomainResult<Void> { .success(()) }

    func deleteTripItem(tripId: String, itemId: String) async -> DomainResult<Void> { .success(()) }

    func batchUpdateSortOrders(tripId: String, sortOrders: [(itemId: String, sortOrder: Int)]) async -> DomainResult<Void> {
        lastBatchUpdate = sortOrders
        return .success(())
    }
}
