package com.localbuzz.app.data.datasource.firestore

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.core.location.Geohash
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

/**
 * Implements the geohash query flow documented in `DATA_MODEL.md`/
 * `HOME_FEED.md`: validate → geohash bounds → bounded Firestore queries (run
 * concurrently, one per bound, each capped with `.limit(limit)`) → merge by
 * document ID → exact-distance filter → sort → truncate to [limit]. Callers
 * still need to map each [DocumentSnapshot] to their own DTO/domain type —
 * this only handles the geo part, which is identical across every
 * `geo`/`geohash`-tagged collection (businesses, events, specials).
 *
 * **Pagination strategy** (see `HOME_FEED.md` for the full writeup): each of
 * the (up to 9) bounded per-cell queries is capped with `.limit(limit)`, so
 * a single call never scans a whole collection — but there is no persistent
 * cursor across the merged, sorted-by-distance result set, since Firestore
 * itself has no notion of "distance" to paginate on and a per-bound
 * `startAfter` cursor can't be composed into one global page boundary once
 * results from different bounds are interleaved by distance. "Load more"
 * for Home is therefore a fresh call with a larger [limit] (bounded local
 * re-fetch + re-sort), not a true incremental cursor — large-radius,
 * high-density queries should shrink the radius or add other filters rather
 * than relying on this for deep pagination.
 */
object GeoQueryExecutor {

    /** One geo-query match: the raw document plus its exact Haversine
     * distance (miles) from the query center. */
    data class GeoMatch(val document: DocumentSnapshot, val distanceMiles: Double)

    /** [isFromCache] is true if *any* of the (up to 9) bounded queries was
     * answered from Firestore's local persistence cache rather than the
     * server — used by Home's offline/stale-data banner (`HOME_FEED.md`).
     * A partially-cached merge is reported as cached: never claim "fresh"
     * when even one bound's data might be stale. */
    data class GeoQueryPage(val matches: List<GeoMatch>, val isFromCache: Boolean)

    suspend fun queryWithinRadius(
        collection: CollectionReference,
        applyFilters: (Query) -> Query,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
        geoFieldName: String = "geo",
    ): GeoQueryPage = coroutineScope {
        val bounds = Geohash.queryBounds(centerLatitude, centerLongitude, radiusMiles)

        val snapshots = bounds.map { bound ->
            async {
                val query = applyFilters(collection)
                    .whereGreaterThanOrEqualTo("geohash", bound.start)
                    .whereLessThan("geohash", bound.end)
                    .limit(limit.toLong())
                query.get().await()
            }
        }.map { it.await() }

        val isFromCache = snapshots.any { it.metadata.isFromCache }
        val merged = GeoDistance.mergeUniqueById(snapshots.map { it.documents }) { it.id }

        val matches = merged
            .mapNotNull { doc ->
                val geoPoint = doc.get(geoFieldName) as? GeoPoint ?: return@mapNotNull null
                val distanceMiles = GeoDistance.haversineDistanceMiles(
                    centerLatitude, centerLongitude, geoPoint.latitude, geoPoint.longitude,
                )
                GeoMatch(doc, distanceMiles)
            }
            .filter { GeoDistance.isWithinRadiusMiles(it.distanceMiles, radiusMiles) }
            .sortedBy { it.distanceMiles }
            .take(limit)

        GeoQueryPage(matches, isFromCache)
    }
}
