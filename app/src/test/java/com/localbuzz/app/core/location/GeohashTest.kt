package com.localbuzz.app.core.location

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class GeohashTest {

    @Test
    fun `encodes a known coordinate to its known geohash prefix`() {
        // Well-known reference value: 39.7392,-104.9903 (Denver) begins with "9xj6" at typical precisions.
        val hash = Geohash.encode(39.7392, -104.9903, precision = 6)
        assertThat(hash).hasLength(6)
        assertThat(hash).startsWith("9xj6")
    }

    @Test
    fun `decoding an encoded geohash bounding box contains the original point`() {
        val latitude = 39.7392
        val longitude = -104.9903
        val hash = Geohash.encode(latitude, longitude, precision = 9)
        val box = Geohash.decode(hash)

        assertThat(box.latRange.contains(latitude)).isTrue()
        assertThat(box.lonRange.contains(longitude)).isTrue()
    }

    @Test
    fun `higher precision produces a smaller bounding box`() {
        val coarse = Geohash.decode(Geohash.encode(39.7392, -104.9903, precision = 3))
        val fine = Geohash.decode(Geohash.encode(39.7392, -104.9903, precision = 8))

        val coarseLatSpan = coarse.latRange.endInclusive - coarse.latRange.start
        val fineLatSpan = fine.latRange.endInclusive - fine.latRange.start
        assertThat(fineLatSpan).isLessThan(coarseLatSpan)
    }

    @Test
    fun `rejects invalid latitude`() {
        assertThrows(IllegalArgumentException::class.java) {
            Geohash.encode(90.1, 0.0)
        }
    }

    @Test
    fun `rejects invalid longitude`() {
        assertThrows(IllegalArgumentException::class.java) {
            Geohash.encode(0.0, 180.1)
        }
    }

    @Test
    fun `queryBounds returns at most 9 bounds for a typical search radius`() {
        val bounds = Geohash.queryBounds(centerLatitude = 39.7392, centerLongitude = -104.9903, radiusMiles = 25.0)
        assertThat(bounds).isNotEmpty()
        assertThat(bounds.size).isAtMost(9)
    }

    @Test
    fun `queryBounds start is always lexicographically before its end`() {
        val bounds = Geohash.queryBounds(centerLatitude = 39.7392, centerLongitude = -104.9903, radiusMiles = 25.0)
        for (bound in bounds) {
            assertThat(bound.start < bound.end).isTrue()
        }
    }

    @Test
    fun `queryBounds prefix range includes the center hash itself`() {
        val latitude = 39.7392
        val longitude = -104.9903
        val radiusMiles = 25.0
        val bounds = Geohash.queryBounds(latitude, longitude, radiusMiles)

        // The center point's own geohash (at whatever precision queryBounds chose
        // internally) must fall inside exactly one of the returned prefix ranges.
        val matchesSomeBound = bounds.any { bound ->
            // A hash falls in [start, start + "~") when it has `start` as a prefix,
            // since "~" sorts after every base32 character.
            val candidateHash = Geohash.encode(latitude, longitude, precision = bound.start.length)
            candidateHash >= bound.start && candidateHash < bound.end
        }
        assertThat(matchesSomeBound).isTrue()
    }

    @Test
    fun `queryBounds rejects a non-positive radius`() {
        assertThrows(IllegalArgumentException::class.java) {
            Geohash.queryBounds(0.0, 0.0, radiusMiles = 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Geohash.queryBounds(0.0, 0.0, radiusMiles = -5.0)
        }
    }

    @Test
    fun `queryBounds handles a center near the poles without throwing`() {
        val bounds = Geohash.queryBounds(centerLatitude = 89.9, centerLongitude = 0.0, radiusMiles = 25.0)
        assertThat(bounds).isNotEmpty()
    }

    @Test
    fun `queryBounds handles a center near the antimeridian without throwing`() {
        val bounds = Geohash.queryBounds(centerLatitude = 21.3, centerLongitude = 179.9, radiusMiles = 25.0)
        assertThat(bounds).isNotEmpty()
    }
}
