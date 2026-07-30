import Foundation

/// Per-collection fetch state — independent of the other two collections,
/// so one collection failing never fails the others. `hasMore` reflects the
/// *raw* fetched-match count against the requested `limitPerType` (before
/// any in-memory filter trims it). Mirrors Android's
/// `domain.usecase.explore.ExploreTypeFetchState`.
struct ExploreTypeFetchState {
    let requested: Bool
    let succeeded: Bool
    let isFromCache: Bool
    let hasMore: Bool
    var error: DomainError?
}

/// Mirrors Android's `domain.usecase.explore.ExploreResultsOutcome`.
struct ExploreResultsOutcome {
    let items: [FeedItem]
    let eventsState: ExploreTypeFetchState
    let specialsState: ExploreTypeFetchState
    let businessesState: ExploreTypeFetchState

    var anySucceeded: Bool { eventsState.succeeded || specialsState.succeeded || businessesState.succeeded }
    var anyFromCache: Bool { eventsState.isFromCache || specialsState.isFromCache || businessesState.isFromCache }
    var anyRequestedFailed: Bool { [eventsState, specialsState, businessesState].contains { $0.requested && !$0.succeeded } }
    var firstError: DomainError? { eventsState.error ?? specialsState.error ?? businessesState.error }
    var hasAnyMore: Bool { eventsState.hasMore || specialsState.hasMore || businessesState.hasMore }
}
