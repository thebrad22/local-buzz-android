import Foundation

/// Distance (miles) from one item to the next within a single day's ordered
/// list. `nil` when either endpoint has no coordinates — never guessed.
/// Mirrors Android's `ItinerarySegment`.
struct ItinerarySegment {
    let fromItemId: String
    let toItemId: String
    let distanceMiles: Double?
}

/// Straight-line (Haversine) distance between consecutive geolocated items
/// in a day's itinerary — deliberately never presented as driving/transit
/// time (no routing provider is configured). Mirrors Android's
/// `ItineraryDistanceCalculator`.
enum ItineraryDistanceCalculator {
    static func computeDaySegments(dayItemsInOrder: [TripItem]) -> [ItinerarySegment] {
        guard dayItemsInOrder.count > 1 else { return [] }
        return zip(dayItemsInOrder, dayItemsInOrder.dropFirst()).map { from, to in
            let distance: Double?
            if let fromGeo = from.geo, let toGeo = to.geo {
                distance = GeoDistance.haversineDistanceMiles(
                    latitude1: fromGeo.latitude, longitude1: fromGeo.longitude,
                    latitude2: toGeo.latitude, longitude2: toGeo.longitude
                )
            } else {
                distance = nil
            }
            return ItinerarySegment(fromItemId: from.id, toItemId: to.id, distanceMiles: distance)
        }
    }
}
