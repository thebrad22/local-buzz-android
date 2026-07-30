import XCTest
@testable import LocalBuzz

/// Unit tests for Chunk 6 (Explore) — mirrors the coverage intent of
/// Android's `QueryNormalizer`/`ExploreResultFilter`/`ExploreRelevanceScorer`/
/// `ExploreResultSorter`/`ExploreResultsBuilder`/`ExploreFilters`/
/// `ExploreSortOption`/`toMapMarkers` unit tests, plus round-trip coverage
/// for the ported Home card-support pieces (`FeedItem`, formatters) this
/// chunk also shipped as a necessary boundary extension.
final class Chunk6ExploreTests: XCTestCase {

    // MARK: Fixtures

    private func makeCost(type: CostType, minAmount: Double? = nil, maxAmount: Double? = nil) -> Cost {
        Cost(type: type, minAmount: minAmount, maxAmount: maxAmount, currency: "USD", displayLabel: nil)
    }

    private func makeEvent(
        id: String = "event-1", title: String = "Sample Food Truck Friday",
        category: EventCategory = .food, startAt: Date = Date(timeIntervalSince1970: 1_700_000_000),
        endAt: Date? = nil, cost: Cost? = nil, familyFriendly: Bool? = true,
        verificationStatus: EventVerificationStatus = .businessVerified,
        sourceType: SourceType = .business, status: EventStatus = .published,
        sponsored: Bool = false, popularityScore: Double = 50, createdAt: Date? = nil, geo: GeoLocation? = GeoLocation(latitude: 39.7392, longitude: -104.9903)
    ) -> Event {
        Event(
            id: id, schemaVersion: 1, ownerUid: "owner", businessId: "biz", organizerName: "Demo Cafe",
            title: title, normalizedTitle: title.lowercased(), description: nil, category: category, imageUrl: nil,
            venueName: "Demo Park", address: nil, geo: geo, geohash: nil, city: "Denver", state: "CO",
            country: "US", timezone: "America/Denver", startAt: startAt, endAt: endAt, recurrence: nil,
            cost: cost ?? makeCost(type: .free), ticketUrl: nil, familyFriendly: familyFriendly, ageRestriction: nil, capacity: nil,
            sourceType: sourceType, sourceUrl: nil, sourceName: nil, sourceRetrievedAt: nil, sourceConfidence: nil,
            verificationStatus: verificationStatus, status: status, sponsored: sponsored, popularityScore: popularityScore,
            createdAt: createdAt, updatedAt: nil, publishedAt: nil, cancelledAt: nil
        )
    }

    private func makeSpecial(
        id: String = "special-1", title: String = "Sample Happy Hour",
        originalPrice: Double? = 12, offerPrice: Double? = 8,
        startsAt: Date = Date(timeIntervalSince1970: 1_700_000_000), expiresAt: Date = Date(timeIntervalSince1970: 1_700_050_000),
        status: SpecialStatus = .published, sponsored: Bool = false, popularityScore: Double = 20, createdAt: Date? = nil
    ) -> Special {
        Special(
            id: id, schemaVersion: 1, ownerUid: "owner", businessId: "biz", title: title, normalizedTitle: title.lowercased(),
            description: nil, imageUrl: nil, originalPrice: originalPrice, offerPrice: offerPrice, currency: "USD",
            couponCode: nil, terms: nil, startsAt: startsAt, expiresAt: expiresAt, redemptionUrl: nil,
            redemptionInstructions: nil, inStore: true, online: false, quantityCap: nil, address: nil,
            geo: GeoLocation(latitude: 39.7392, longitude: -104.9903), geohash: nil, city: "Denver", state: "CO",
            country: "US", timezone: "America/Denver", status: status, sponsored: sponsored, popularityScore: popularityScore,
            createdAt: createdAt, updatedAt: nil, publishedAt: nil
        )
    }

    private func makeBusiness(
        id: String = "business-1", name: String = "Sample Coffee House", category: String = "Food & Drink",
        verificationStatus: BusinessVerificationStatus = .verified, createdAt: Date? = nil
    ) -> Business {
        Business(
            id: id, schemaVersion: 1, ownerUid: "owner", managerUids: [], name: name, normalizedName: name.lowercased(),
            slug: "sample", category: category, description: nil, email: nil, phone: "+15551234567",
            websiteUrl: "https://example.com", socialLinks: SocialLinks(), address: nil,
            geo: GeoLocation(latitude: 39.7392, longitude: -104.9903), geohash: nil, city: "Denver", state: "CO",
            country: "US", timezone: "America/Denver", hours: nil, logoUrl: nil, coverImageUrl: nil,
            verificationStatus: verificationStatus, verificationMethod: nil, status: .active, profileCompleteness: 80,
            createdAt: createdAt, updatedAt: nil, publishedAt: nil
        )
    }

    // MARK: QueryNormalizer

    func testNormalizeTrimsLowercasesAndCollapsesWhitespace() {
        XCTAssertEqual(QueryNormalizer.normalize("  Jazz   Night  "), "jazz night")
    }

    func testMatchesWholeTitlePrefixAndWordPrefix() {
        XCTAssertTrue(QueryNormalizer.matches(normalizedTitle: "downtown jazz night", normalizedQuery: ""))
        XCTAssertTrue(QueryNormalizer.matches(normalizedTitle: "downtown jazz night", normalizedQuery: "downtown"))
        XCTAssertTrue(QueryNormalizer.matches(normalizedTitle: "downtown jazz night", normalizedQuery: "jazz"))
        XCTAssertFalse(QueryNormalizer.matches(normalizedTitle: "downtown jazz night", normalizedQuery: "rock"))
    }

    // MARK: ExploreFilters

    func testActiveCountOnlyCountsFieldsRelevantToSelectedResultTypes() {
        var filters = ExploreFilters()
        XCTAssertEqual(filters.activeCount, 0)

        filters.openNowOnly = true // businesses not included by default? default includes all types.
        XCTAssertEqual(filters.activeCount, 1)

        filters.resultTypes = [.events]
        // resultTypes no longer the default set (+1); openNowOnly no longer
        // counts once businesses aren't included, so the net total is still 1.
        XCTAssertEqual(filters.activeCount, 1)
    }

    func testActiveCountIgnoresPriceFilterWhenNoPricingTypeSelected() {
        var filters = ExploreFilters(resultTypes: [.businesses])
        filters.priceFilter = .free
        XCTAssertEqual(filters.activeCount, 1, "price filter shouldn't count toward the badge when only businesses are selected")
    }

    // MARK: ExploreSortOption

    func testAvailableForHidesEventOnlySortingForBusinessOnlyResults() {
        let options = ExploreSortOption.availableFor([.businesses])
        XCTAssertFalse(options.contains(.soonest))
        XCTAssertFalse(options.contains(.priceLowToHigh))
        XCTAssertTrue(options.contains(.nearest))
    }

    // MARK: ExploreResultFilter

    func testMatchesEventPriceFreeOnlyMatchesFreeCost() {
        XCTAssertTrue(ExploreResultFilter.matchesEventPrice(makeCost(type: .free), filter: .free))
        XCTAssertFalse(ExploreResultFilter.matchesEventPrice(makeCost(type: .fixed, minAmount: 10), filter: .free))
    }

    func testMatchesSourceBackedExcludesSourceBackedWhenToggleOff() {
        let event = makeEvent(verificationStatus: .sourceBacked)
        XCTAssertFalse(ExploreResultFilter.matchesSourceBacked(event, includeSourceBacked: false))
        XCTAssertTrue(ExploreResultFilter.matchesSourceBacked(event, includeSourceBacked: true))
    }

    func testMatchesFamilyFriendlyRequiresExplicitTrue() {
        let event = makeEvent(familyFriendly: nil)
        XCTAssertFalse(ExploreResultFilter.matchesFamilyFriendly(event, familyFriendlyOnly: true))
        XCTAssertTrue(ExploreResultFilter.matchesFamilyFriendly(event, familyFriendlyOnly: false))
    }

    // MARK: ExploreRelevanceScorer / ExploreResultSorter

    func testRecommendedSortRanksNearerHigherScoreFirst() {
        let near = FeedItem.event(FeedItem.EventItem(event: makeEvent(id: "near"), distanceMiles: 1, sponsored: false))
        let far = FeedItem.event(FeedItem.EventItem(event: makeEvent(id: "far"), distanceMiles: 20, sponsored: false))
        let sorted = ExploreResultSorter.sort(items: [far, near], sort: .recommended, normalizedQuery: "", now: Date(), radiusMiles: 25)
        XCTAssertEqual(sorted.first?.id, "event_near")
    }

    func testNearestSortOrdersByDistanceAscending() {
        let near = FeedItem.business(FeedItem.BusinessItem(business: makeBusiness(id: "near"), distanceMiles: 2))
        let far = FeedItem.business(FeedItem.BusinessItem(business: makeBusiness(id: "far"), distanceMiles: 8))
        let sorted = ExploreResultSorter.sort(items: [far, near], sort: .nearest, normalizedQuery: "", now: Date(), radiusMiles: 25)
        XCTAssertEqual(sorted.map(\.id), ["business_near", "business_far"])
    }

    func testPriceLowToHighSortsNilPriceLast() {
        let priced = FeedItem.event(FeedItem.EventItem(event: makeEvent(id: "priced", cost: makeCost(type: .fixed, minAmount: 10)), distanceMiles: 1, sponsored: false))
        let unpriced = FeedItem.business(FeedItem.BusinessItem(business: makeBusiness(id: "unpriced"), distanceMiles: 1))
        let sorted = ExploreResultSorter.sort(items: [unpriced, priced], sort: .priceLowToHigh, normalizedQuery: "", now: Date(), radiusMiles: 25)
        XCTAssertEqual(sorted.first?.id, "event_priced")
    }

    // MARK: toMapMarkers

    func testToMapMarkersExcludesItemsWithoutCoordinatesAndCapsCount() {
        let withGeo = FeedItem.event(FeedItem.EventItem(event: makeEvent(id: "geo"), distanceMiles: 1, sponsored: false))
        let withoutGeo = FeedItem.event(FeedItem.EventItem(event: makeEvent(id: "no-geo", geo: nil), distanceMiles: 1, sponsored: false))
        let markers = [withGeo, withoutGeo].toMapMarkers()
        XCTAssertEqual(markers.count, 1)
        XCTAssertEqual(markers.first?.id, "event_geo")
    }

    func testToMapMarkersRespectsMaxMarkersCap() {
        let items = (0..<100).map { index in
            FeedItem.event(FeedItem.EventItem(event: makeEvent(id: "e\(index)"), distanceMiles: 1, sponsored: false))
        }
        XCTAssertEqual(items.toMapMarkers(maxMarkers: 60).count, 60)
    }

    // MARK: ExploreResultsBuilder (via ExploreSearchBundle)

    func testResultsBuilderFiltersByTextAndReportsHasMore() {
        let matchingEvent = NearbyMatch(item: makeEvent(id: "jazz", title: "Downtown Jazz Night"), distanceMiles: 1)
        let nonMatchingEvent = NearbyMatch(item: makeEvent(id: "rock", title: "Rock Show"), distanceMiles: 2)
        let bundle = ExploreSearchBundle(
            events: .success(NearbyQueryPage(matches: [matchingEvent, nonMatchingEvent], isFromCache: false)),
            specials: nil, businesses: nil
        )
        let query = ExploreSearchQuery(
            searchText: "jazz", filters: ExploreFilters(resultTypes: [.events]), sort: .recommended,
            center: GeoLocation(latitude: 39.7392, longitude: -104.9903), limitPerType: 2
        )
        let outcome = ExploreResultsBuilder.build(bundle: bundle, query: query, zone: .current, now: Date())
        XCTAssertEqual(outcome.items.count, 1)
        XCTAssertEqual(outcome.items.first?.id, "event_jazz")
        // Raw fetched-match count (2) >= limitPerType (2) even though the
        // post-filter on-screen count is 1 — matches EXPLORE.md's documented
        // "hasMore reflects the raw count, not the filtered count" behavior.
        XCTAssertTrue(outcome.eventsState.hasMore)
    }

    func testResultsBuilderOneCollectionFailingDoesNotFailOthers() {
        let bundle = ExploreSearchBundle(
            events: .failure(.network),
            specials: .success(NearbyQueryPage(matches: [NearbyMatch(item: makeSpecial(), distanceMiles: 1)], isFromCache: false)),
            businesses: nil
        )
        let query = ExploreSearchQuery(
            searchText: "", filters: ExploreFilters(resultTypes: [.events, .specials]), sort: .recommended,
            center: GeoLocation(latitude: 39.7392, longitude: -104.9903)
        )
        let outcome = ExploreResultsBuilder.build(bundle: bundle, query: query, zone: .current, now: Date())
        XCTAssertTrue(outcome.anySucceeded)
        XCTAssertTrue(outcome.eventsState.requested && !outcome.eventsState.succeeded)
        XCTAssertTrue(outcome.specialsState.succeeded)
        XCTAssertEqual(outcome.items.count, 1)
    }

    // MARK: ExploreStateHandleStore

    func testStateHandleStoreRoundTripsThroughUserDefaults() {
        let defaults = UserDefaults(suiteName: #function)!
        defaults.removePersistentDomain(forName: #function)
        var filters = ExploreFilters(resultTypes: [.events, .businesses])
        filters.category = "food"
        filters.radiusMiles = 10
        filters.priceFilter = .customRange(minPrice: 5, maxPrice: 40)

        ExploreStateHandleStore.save(searchQuery: "jazz", filters: filters, sort: .nearest, displayMode: .map, defaults: defaults)
        let restored = ExploreStateHandleStore.restore(defaults: defaults)

        XCTAssertEqual(restored?.searchQuery, "jazz")
        XCTAssertEqual(restored?.filters.resultTypes, [.events, .businesses])
        XCTAssertEqual(restored?.filters.category, "food")
        XCTAssertEqual(restored?.filters.radiusMiles, 10)
        XCTAssertEqual(restored?.filters.priceFilter, .customRange(minPrice: 5, maxPrice: 40))
        XCTAssertEqual(restored?.sort, .nearest)
        XCTAssertEqual(restored?.displayMode, .map)
    }

    func testStateHandleStoreRestoreReturnsNilWhenNothingSaved() {
        let defaults = UserDefaults(suiteName: #function)!
        defaults.removePersistentDomain(forName: #function)
        XCTAssertNil(ExploreStateHandleStore.restore(defaults: defaults))
    }
}
