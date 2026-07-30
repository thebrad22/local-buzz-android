import Foundation

/// Pure filter+sort step over an already-fetched `ExploreSearchBundle` —
/// deliberately separate from `SearchAndFilterExploreResultsUseCase` (which
/// also performs the network fetch) so a change that only affects in-memory
/// filtering/sorting can be re-applied to an already-fetched batch with no
/// new Firestore query. Mirrors Android's
/// `domain.usecase.explore.ExploreResultsBuilder`.
enum ExploreResultsBuilder {
    static func build(bundle: ExploreSearchBundle, query: ExploreSearchQuery, zone: TimeZone, now: Date) -> ExploreResultsOutcome {
        let normalizedQuery = QueryNormalizer.normalize(query.searchText)
        let filters = query.filters

        let eventsMatches = bundle.events?.value?.matches ?? []
        let specialsMatches = bundle.specials?.value?.matches ?? []
        let businessesMatches = bundle.businesses?.value?.matches ?? []

        let filteredEvents = eventsMatches.filter { match in
            let event = match.item
            return QueryNormalizer.matches(normalizedTitle: event.normalizedTitle, normalizedQuery: normalizedQuery)
                && ExploreResultFilter.matchesEventDate(event, filter: filters.dateFilter, fallbackZone: zone, now: now)
                && ExploreResultFilter.matchesEventPrice(event.cost, filter: filters.priceFilter)
                && ExploreResultFilter.matchesFamilyFriendly(event, familyFriendlyOnly: filters.familyFriendlyOnly)
                && ExploreResultFilter.matchesEventVerified(event, verifiedOnly: filters.verifiedOnly)
                && ExploreResultFilter.matchesSourceBacked(event, includeSourceBacked: filters.includeSourceBacked)
        }
        let filteredSpecials = specialsMatches.filter { match in
            let special = match.item
            return QueryNormalizer.matches(normalizedTitle: special.normalizedTitle, normalizedQuery: normalizedQuery)
                && ExploreResultFilter.matchesSpecialDate(special, filter: filters.dateFilter, fallbackZone: zone, now: now)
                && ExploreResultFilter.matchesSpecialPrice(originalPrice: special.originalPrice, offerPrice: special.offerPrice, filter: filters.priceFilter)
        }
        let filteredBusinesses = businessesMatches.filter { match in
            let business = match.item
            return QueryNormalizer.matches(normalizedTitle: business.normalizedName, normalizedQuery: normalizedQuery)
                && ExploreResultFilter.matchesBusinessVerified(business, verifiedOnly: filters.verifiedOnly)
                && ExploreResultFilter.matchesOpenNow(business, openNowOnly: filters.openNowOnly, now: now)
        }

        var combined: [FeedItem] = []
        if filters.eventsIncluded {
            combined.append(contentsOf: filteredEvents.map { .event(FeedItem.EventItem(event: $0.item, distanceMiles: $0.distanceMiles, sponsored: $0.item.sponsored)) })
        }
        if filters.specialsIncluded {
            combined.append(contentsOf: filteredSpecials.map { .special(FeedItem.SpecialItem(special: $0.item, distanceMiles: $0.distanceMiles, sponsored: $0.item.sponsored)) })
        }
        if filters.businessesIncluded {
            combined.append(contentsOf: filteredBusinesses.map { .business(FeedItem.BusinessItem(business: $0.item, distanceMiles: $0.distanceMiles)) })
        }

        let sorted = ExploreResultSorter.sort(items: combined, sort: query.sort, normalizedQuery: normalizedQuery, now: now, radiusMiles: Double(filters.radiusMiles))

        return ExploreResultsOutcome(
            items: sorted,
            eventsState: fetchState(requested: filters.eventsIncluded, result: bundle.events, limitPerType: query.limitPerType),
            specialsState: fetchState(requested: filters.specialsIncluded, result: bundle.specials, limitPerType: query.limitPerType),
            businessesState: fetchState(requested: filters.businessesIncluded, result: bundle.businesses, limitPerType: query.limitPerType)
        )
    }

    private static func fetchState<T>(requested: Bool, result: DomainResult<NearbyQueryPage<T>>?, limitPerType: Int) -> ExploreTypeFetchState {
        guard requested else {
            return ExploreTypeFetchState(requested: false, succeeded: false, isFromCache: false, hasMore: false)
        }
        let page = result?.value
        return ExploreTypeFetchState(
            requested: true,
            succeeded: page != nil,
            isFromCache: page?.isFromCache ?? false,
            hasMore: (page?.matches.count ?? 0) >= limitPerType,
            error: result?.error
        )
    }
}
