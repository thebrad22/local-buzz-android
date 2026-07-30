import Foundation

/// One map pin — built from a `FeedItem` at render time, never a separate
/// query. Mirrors Android's `domain.usecase.explore.ExploreMapMarker`.
struct ExploreMapMarker: Identifiable {
    let id: String
    let position: GeoLocation
    let type: ExploreResultType
    let title: String
    let category: String?
}
