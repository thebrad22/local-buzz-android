import Foundation

/// A remembered search. Stores only search text, an approximate destination
/// label, the selected result type, and a timestamp — never exact
/// residential coordinates. Mirrors Android's
/// `domain.usecase.explore.RecentSearchEntry`.
struct RecentSearchEntry: Identifiable, Equatable {
    static let maxEntries = 10

    let id: String
    let searchText: String
    let destinationLabel: String?
    let resultType: ExploreResultType?
    let timestamp: Date
}
