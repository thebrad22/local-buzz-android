import FirebaseFirestore
import Foundation

/// Implements the geohash query flow documented in `DATA_MODEL.md`/
/// `HOME_FEED.md`: validate -> geohash bounds -> bounded Firestore queries
/// (run concurrently, one per bound, each capped with `.limit(limit)`) ->
/// merge by document ID -> exact-distance filter -> sort -> truncate to
/// `limit`. Callers still need to map each `DocumentSnapshot` to their own
/// DTO/domain type — this only handles the geo part, which is identical
/// across every `geo`/`geohash`-tagged collection (businesses, events,
/// specials). Mirrors Android's `GeoQueryExecutor`.
///
/// **Pagination strategy**: each of the (up to 9) bounded per-cell queries is
/// capped with `.limit(limit)`, so a single call never scans a whole
/// collection — but there is no persistent cursor across the merged,
/// sorted-by-distance result set. "Load more" is a fresh call with a larger
/// `limit`, not a true incremental cursor.
enum GeoQueryExecutor {
    /// One geo-query match: the raw document plus its exact Haversine
    /// distance (miles) from the query center.
    struct GeoMatch {
        let document: DocumentSnapshot
        let distanceMiles: Double
    }

    /// `isFromCache` is true if *any* of the (up to 9) bounded queries was
    /// answered from Firestore's local persistence cache rather than the
    /// server — used by Home's offline/stale-data banner. A partially-cached
    /// merge is reported as cached: never claim "fresh" when even one
    /// bound's data might be stale.
    struct GeoQueryPage {
        let matches: [GeoMatch]
        let isFromCache: Bool
    }

    static func queryWithinRadius(
        collection: CollectionReference,
        applyFilters: (Query) -> Query,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
        geoFieldName: String = "geo"
    ) async throws -> GeoQueryPage {
        let bounds = Geohash.queryBounds(centerLatitude: centerLatitude, centerLongitude: centerLongitude, radiusMiles: radiusMiles)

        let snapshots = try await withThrowingTaskGroup(of: (Int, QuerySnapshot).self) { group in
            for (index, bound) in bounds.enumerated() {
                group.addTask {
                    let query = applyFilters(collection)
                        .whereField("geohash", isGreaterThanOrEqualTo: bound.start)
                        .whereField("geohash", isLessThan: bound.end)
                        .limit(to: limit)
                    let snapshot = try await query.getDocuments()
                    return (index, snapshot)
                }
            }
            var results = [(Int, QuerySnapshot)]()
            for try await result in group {
                results.append(result)
            }
            return results.sorted { $0.0 < $1.0 }.map { $0.1 }
        }

        let isFromCache = snapshots.contains { $0.metadata.isFromCache }
        let merged = GeoDistance.mergeUniqueById(snapshots.map { $0.documents }) { $0.documentID }

        let matches = merged
            .compactMap { doc -> GeoMatch? in
                guard let geoPoint = doc.get(geoFieldName) as? GeoPoint else { return nil }
                let distanceMiles = GeoDistance.haversineDistanceMiles(
                    latitude1: centerLatitude, longitude1: centerLongitude,
                    latitude2: geoPoint.latitude, longitude2: geoPoint.longitude
                )
                return GeoMatch(document: doc, distanceMiles: distanceMiles)
            }
            .filter { GeoDistance.isWithinRadiusMiles($0.distanceMiles, radiusMiles: radiusMiles) }
            .sorted { $0.distanceMiles < $1.distanceMiles }
            .prefix(limit)

        return GeoQueryPage(matches: Array(matches), isFromCache: isFromCache)
    }
}
