import Foundation

/// Exact-distance math and coordinate validation supporting the
/// geohash-bounded query flow (see `Geohash`): validate -> geohash bounds ->
/// bounded queries -> merge by document ID -> exact-distance filter -> sort
/// -> paginate. Mirrors Android's `GeoDistance`.
enum GeoDistance {
    private static let earthRadiusKm = 6371.0
    private static let kmPerMile = 1.609344

    static func isValidLatitude(_ latitude: Double) -> Bool { (-90.0...90.0).contains(latitude) }

    static func isValidLongitude(_ longitude: Double) -> Bool { (-180.0...180.0).contains(longitude) }

    static func milesToKm(_ miles: Double) -> Double { miles * kmPerMile }

    static func kmToMiles(_ km: Double) -> Double { km / kmPerMile }

    /// Great-circle distance in kilometers.
    static func haversineDistanceKm(
        latitude1: Double, longitude1: Double, latitude2: Double, longitude2: Double
    ) -> Double {
        precondition(isValidLatitude(latitude1), "Invalid latitude: \(latitude1)")
        precondition(isValidLatitude(latitude2), "Invalid latitude: \(latitude2)")
        precondition(isValidLongitude(longitude1), "Invalid longitude: \(longitude1)")
        precondition(isValidLongitude(longitude2), "Invalid longitude: \(longitude2)")

        let lat1Rad = latitude1 * .pi / 180
        let lat2Rad = latitude2 * .pi / 180
        let deltaLatRad = (latitude2 - latitude1) * .pi / 180
        let deltaLonRad = (longitude2 - longitude1) * .pi / 180

        let a = sin(deltaLatRad / 2) * sin(deltaLatRad / 2)
            + cos(lat1Rad) * cos(lat2Rad) * sin(deltaLonRad / 2) * sin(deltaLonRad / 2)
        let c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    static func haversineDistanceMiles(
        latitude1: Double, longitude1: Double, latitude2: Double, longitude2: Double
    ) -> Double {
        kmToMiles(haversineDistanceKm(latitude1: latitude1, longitude1: longitude1, latitude2: latitude2, longitude2: longitude2))
    }

    /// Inclusive boundary: a point exactly at the radius counts as within it.
    static func isWithinRadiusMiles(_ distanceMiles: Double, radiusMiles: Double) -> Bool {
        distanceMiles <= radiusMiles
    }

    /// Flattens results from multiple geohash-bounded queries into a single
    /// deduplicated list, keeping the first occurrence of each ID — a
    /// document can legitimately appear in more than one of `Geohash`'s
    /// neighbor-cell query results near a cell boundary.
    static func mergeUniqueById<T>(_ resultLists: [[T]], idSelector: (T) -> String) -> [T] {
        var seenIds = Set<String>()
        var merged: [T] = []
        for results in resultLists {
            for item in results {
                let id = idSelector(item)
                if seenIds.insert(id).inserted {
                    merged.append(item)
                }
            }
        }
        return merged
    }
}
