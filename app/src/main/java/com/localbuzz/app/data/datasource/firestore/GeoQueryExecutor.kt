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
 * Implements the geohash query flow documented in `DATA_MODEL.md`: validate
 * → geohash bounds → bounded Firestore queries (run concurrently, one per
 * bound) → merge by document ID → exact-distance filter → sort. Callers
 * still need to map each [DocumentSnapshot] to their own DTO/domain type —
 * this only handles the geo part, which is identical across every
 * `geo`/`geohash`-tagged collection (businesses, events, specials).
 *
 * Pagination limitation (see `DATA_MODEL.md`): this fetches every matching
 * document within the bounded geohash cells and filters/sorts in memory —
 * there is no `startAfter` cursor across the merged, sorted-by-distance
 * result set, since Firestore itself has no notion of "distance" to
 * paginate on. Large-radius, high-density queries should shrink the radius
 * or add other filters rather than relying on this for deep pagination.
 */
object GeoQueryExecutor {

    suspend fun queryWithinRadius(
        collection: CollectionReference,
        applyFilters: (Query) -> Query,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        geoFieldName: String = "geo",
    ): List<DocumentSnapshot> = coroutineScope {
        val bounds = Geohash.queryBounds(centerLatitude, centerLongitude, radiusMiles)

        val resultLists = bounds.map { bound ->
            async {
                val query = applyFilters(collection)
                    .whereGreaterThanOrEqualTo("geohash", bound.start)
                    .whereLessThan("geohash", bound.end)
                query.get().await().documents
            }
        }.map { it.await() }

        val merged = GeoDistance.mergeUniqueById(resultLists) { it.id }

        merged
            .mapNotNull { doc ->
                val geoPoint = doc.get(geoFieldName) as? GeoPoint ?: return@mapNotNull null
                val distanceMiles = GeoDistance.haversineDistanceMiles(
                    centerLatitude, centerLongitude, geoPoint.latitude, geoPoint.longitude,
                )
                doc to distanceMiles
            }
            .filter { (_, distanceMiles) -> GeoDistance.isWithinRadiusMiles(distanceMiles, radiusMiles) }
            .sortedBy { (_, distanceMiles) -> distanceMiles }
            .map { (doc, _) -> doc }
    }
}
