package com.localbuzz.app.core.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Exact-distance math and coordinate validation supporting the
 * geohash-bounded query flow (see [Geohash]): validate → geohash bounds →
 * bounded queries → merge by document ID → exact-distance filter → sort →
 * paginate.
 */
object GeoDistance {

    private const val EARTH_RADIUS_KM = 6371.0
    private const val KM_PER_MILE = 1.609344

    fun isValidLatitude(latitude: Double): Boolean = latitude in -90.0..90.0

    fun isValidLongitude(longitude: Double): Boolean = longitude in -180.0..180.0

    fun milesToKm(miles: Double): Double = miles * KM_PER_MILE

    fun kmToMiles(km: Double): Double = km / KM_PER_MILE

    /** Great-circle distance in kilometers. */
    fun haversineDistanceKm(
        latitude1: Double,
        longitude1: Double,
        latitude2: Double,
        longitude2: Double,
    ): Double {
        require(isValidLatitude(latitude1)) { "Invalid latitude: $latitude1" }
        require(isValidLatitude(latitude2)) { "Invalid latitude: $latitude2" }
        require(isValidLongitude(longitude1)) { "Invalid longitude: $longitude1" }
        require(isValidLongitude(longitude2)) { "Invalid longitude: $longitude2" }

        val lat1Rad = Math.toRadians(latitude1)
        val lat2Rad = Math.toRadians(latitude2)
        val deltaLatRad = Math.toRadians(latitude2 - latitude1)
        val deltaLonRad = Math.toRadians(longitude2 - longitude1)

        val a = sin(deltaLatRad / 2) * sin(deltaLatRad / 2) +
            cos(lat1Rad) * cos(lat2Rad) * sin(deltaLonRad / 2) * sin(deltaLonRad / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun haversineDistanceMiles(
        latitude1: Double,
        longitude1: Double,
        latitude2: Double,
        longitude2: Double,
    ): Double = kmToMiles(haversineDistanceKm(latitude1, longitude1, latitude2, longitude2))

    /** Inclusive boundary: a point exactly at the radius counts as within it. */
    fun isWithinRadiusMiles(distanceMiles: Double, radiusMiles: Double): Boolean =
        distanceMiles <= radiusMiles

    /**
     * Flattens results from multiple geohash-bounded queries into a single
     * deduplicated list, keeping the first occurrence of each ID — a
     * document can legitimately appear in more than one of [Geohash]'s
     * neighbor-cell query results near a cell boundary.
     */
    fun <T> mergeUniqueById(resultLists: List<List<T>>, idSelector: (T) -> String): List<T> {
        val seenIds = HashSet<String>()
        val merged = ArrayList<T>()
        for (results in resultLists) {
            for (item in results) {
                val id = idSelector(item)
                if (seenIds.add(id)) {
                    merged.add(item)
                }
            }
        }
        return merged
    }
}
