package com.localbuzz.app.core.location

/**
 * Standard base32 geohash encode/decode, plus geohash-based radius query
 * bounds for Firestore range queries (`where(geohash >= start).where(geohash
 * < end)`).
 *
 * This intentionally does **not** try to build the minimal set of merged
 * geohash ranges the way Firebase's own GeoFire library does (bit-level
 * neighbor-range coalescing) — that's a meaningful amount of additional
 * complexity for a data-model-foundation chunk. Instead, [queryBounds]
 * returns one prefix-range bound per cell in the 3x3 neighborhood around the
 * search center (center cell + up to 8 neighbors, deduplicated), which is
 * still correct (every matching document's geohash falls in exactly one of
 * these ranges) — just not range-count-optimal. Revisit if query volume
 * becomes a real cost concern.
 *
 * Every query built from these bounds is a **superset** of the true result
 * (a geohash "false positive" — see [GeoDistance.isWithinRadius]). Callers
 * MUST post-filter by exact Haversine distance; never trust geohash
 * membership alone as the final radius check.
 */
object Geohash {

    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private const val DEFAULT_PRECISION = 9
    private const val MAX_PRECISION = 9
    private const val MIN_PRECISION = 1

    /**
     * Encodes a coordinate into a base32 geohash string. Interleaves
     * longitude/latitude bits (longitude first, standard geohash bit
     * order), 5 bits per output character.
     */
    fun encode(latitude: Double, longitude: Double, precision: Int = DEFAULT_PRECISION): String {
        require(GeoDistance.isValidLatitude(latitude)) { "Invalid latitude: $latitude" }
        require(GeoDistance.isValidLongitude(longitude)) { "Invalid longitude: $longitude" }
        require(precision in MIN_PRECISION..MAX_PRECISION) { "precision must be 1..9, was $precision" }

        var latRange = -90.0..90.0
        var lonRange = -180.0..180.0
        val result = StringBuilder(precision)
        var bit = 0
        var charBits = 0
        var evenBit = true // longitude first

        while (result.length < precision) {
            if (evenBit) {
                val mid = (lonRange.start + lonRange.endInclusive) / 2.0
                if (longitude >= mid) {
                    charBits = (charBits shl 1) or 1
                    lonRange = mid..lonRange.endInclusive
                } else {
                    charBits = charBits shl 1
                    lonRange = lonRange.start..mid
                }
            } else {
                val mid = (latRange.start + latRange.endInclusive) / 2.0
                if (latitude >= mid) {
                    charBits = (charBits shl 1) or 1
                    latRange = mid..latRange.endInclusive
                } else {
                    charBits = charBits shl 1
                    latRange = latRange.start..mid
                }
            }
            evenBit = !evenBit
            bit++
            if (bit == 5) {
                result.append(BASE32[charBits])
                bit = 0
                charBits = 0
            }
        }
        return result.toString()
    }

    /** The lat/lon bounding box a geohash string covers. */
    data class BoundingBox(val latRange: ClosedFloatingPointRange<Double>, val lonRange: ClosedFloatingPointRange<Double>) {
        val centerLatitude: Double get() = (latRange.start + latRange.endInclusive) / 2.0
        val centerLongitude: Double get() = (lonRange.start + lonRange.endInclusive) / 2.0
    }

    fun decode(geohash: String): BoundingBox {
        require(geohash.isNotEmpty()) { "geohash must not be empty" }
        var latRange = -90.0..90.0
        var lonRange = -180.0..180.0
        var evenBit = true

        for (char in geohash) {
            val charIndex = BASE32.indexOf(char)
            require(charIndex >= 0) { "Invalid geohash character: $char" }
            for (bitIndex in 4 downTo 0) {
                val bit = (charIndex shr bitIndex) and 1
                if (evenBit) {
                    val mid = (lonRange.start + lonRange.endInclusive) / 2.0
                    lonRange = if (bit == 1) mid..lonRange.endInclusive else lonRange.start..mid
                } else {
                    val mid = (latRange.start + latRange.endInclusive) / 2.0
                    latRange = if (bit == 1) mid..latRange.endInclusive else latRange.start..mid
                }
                evenBit = !evenBit
            }
        }
        return BoundingBox(latRange, lonRange)
    }

    /** One Firestore range-query bound: `geohash >= start AND geohash < end`. */
    data class QueryBound(val start: String, val end: String)

    /**
     * Query bounds covering every geohash cell within [radiusMiles] of
     * (`centerLatitude`, `centerLongitude`) — see the class doc for why this
     * is a 3x3-neighborhood approach rather than merged bit-ranges. Returns
     * up to 9 bounds (fewer near the poles/antimeridian, where some
     * neighbor cells coincide).
     */
    fun queryBounds(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double): List<QueryBound> {
        require(GeoDistance.isValidLatitude(centerLatitude)) { "Invalid latitude: $centerLatitude" }
        require(GeoDistance.isValidLongitude(centerLongitude)) { "Invalid longitude: $centerLongitude" }
        require(radiusMiles > 0) { "radiusMiles must be positive, was $radiusMiles" }

        val radiusKm = GeoDistance.milesToKm(radiusMiles)
        val precision = choosePrecision(radiusKm)
        val centerHash = encode(centerLatitude, centerLongitude, precision)
        val centerBox = decode(centerHash)

        val latStep = centerBox.latRange.endInclusive - centerBox.latRange.start
        val lonStep = centerBox.lonRange.endInclusive - centerBox.lonRange.start

        val hashes = LinkedHashSet<String>()
        for (latOffset in -1..1) {
            for (lonOffset in -1..1) {
                val neighborLat = (centerBox.centerLatitude + latOffset * latStep)
                    .coerceIn(-90.0 + EPSILON, 90.0 - EPSILON)
                val neighborLon = wrapLongitude(centerBox.centerLongitude + lonOffset * lonStep)
                hashes.add(encode(neighborLat, neighborLon, precision))
            }
        }

        return hashes.map { hash -> QueryBound(start = hash, end = hash + PREFIX_RANGE_SENTINEL) }
    }

    /**
     * Largest precision (finest cells) whose cell size is still >= the
     * search radius in both dimensions, so the 3x3 neighborhood fully
     * covers the radius from any point within the center cell. Falls back
     * to precision 1 for radii larger than the widest cell.
     */
    private fun choosePrecision(radiusKm: Double): Int {
        for (precision in MAX_PRECISION downTo MIN_PRECISION) {
            val cellSizeKm = MIN_CELL_SIZE_KM_BY_PRECISION.getValue(precision)
            if (cellSizeKm >= radiusKm) {
                return precision
            }
        }
        return MIN_PRECISION
    }

    private fun wrapLongitude(longitude: Double): Double {
        var wrapped = longitude
        while (wrapped > 180.0) wrapped -= 360.0
        while (wrapped < -180.0) wrapped += 360.0
        return wrapped
    }

    // Sorts after every valid base32 character ('z' is the last one), so
    // `hash + "~"` is an exclusive upper bound matching every geohash with
    // `hash` as a prefix (i.e. every finer-precision descendant of that cell).
    private const val PREFIX_RANGE_SENTINEL = "~"
    private const val EPSILON = 1e-9

    // Conservative (smaller of height/width) cell size per precision, in km
    // — a standard, widely published geohash reference table.
    private val MIN_CELL_SIZE_KM_BY_PRECISION: Map<Int, Double> = mapOf(
        1 to 4992.6,
        2 to 624.1,
        3 to 156.0,
        4 to 19.5,
        5 to 4.89,
        6 to 0.61,
        7 to 0.153,
        8 to 0.0191,
        9 to 0.00477,
    )
}
