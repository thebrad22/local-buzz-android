package com.localbuzz.app.core.location

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class GeoDistanceTest {

    @Test
    fun `distance from a point to itself is zero`() {
        val distance = GeoDistance.haversineDistanceKm(39.7392, -104.9903, 39.7392, -104.9903)
        assertThat(distance).isWithin(0.0001).of(0.0)
    }

    @Test
    fun `known city-to-city distance approximation - Denver to Boulder`() {
        // Denver, CO (39.7392, -104.9903) to Boulder, CO (40.0150, -105.2705) — ~40 km / ~25 miles.
        val distanceKm = GeoDistance.haversineDistanceKm(39.7392, -104.9903, 40.0150, -105.2705)
        assertThat(distanceKm).isWithin(2.0).of(40.0)
    }

    @Test
    fun `known city-to-city distance approximation - New York to Los Angeles`() {
        // ~3936 km (~2446 miles) great-circle distance.
        val distanceKm = GeoDistance.haversineDistanceKm(40.7128, -74.0060, 34.0522, -118.2437)
        assertThat(distanceKm).isWithin(20.0).of(3936.0)
    }

    @Test
    fun `boundary distance exactly at the radius is included`() {
        assertThat(GeoDistance.isWithinRadiusMiles(distanceMiles = 25.0, radiusMiles = 25.0)).isTrue()
    }

    @Test
    fun `boundary distance just past the radius is excluded`() {
        assertThat(GeoDistance.isWithinRadiusMiles(distanceMiles = 25.0001, radiusMiles = 25.0)).isFalse()
    }

    @Test
    fun `distance well within the radius is included`() {
        assertThat(GeoDistance.isWithinRadiusMiles(distanceMiles = 10.0, radiusMiles = 25.0)).isTrue()
    }

    @Test
    fun `rejects invalid latitude`() {
        assertThrows(IllegalArgumentException::class.java) {
            GeoDistance.haversineDistanceKm(91.0, 0.0, 0.0, 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GeoDistance.haversineDistanceKm(0.0, 0.0, -91.0, 0.0)
        }
    }

    @Test
    fun `rejects invalid longitude`() {
        assertThrows(IllegalArgumentException::class.java) {
            GeoDistance.haversineDistanceKm(0.0, 181.0, 0.0, 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GeoDistance.haversineDistanceKm(0.0, 0.0, 0.0, -181.0)
        }
    }

    @Test
    fun `accepts boundary-valid coordinates`() {
        assertThat(GeoDistance.isValidLatitude(90.0)).isTrue()
        assertThat(GeoDistance.isValidLatitude(-90.0)).isTrue()
        assertThat(GeoDistance.isValidLongitude(180.0)).isTrue()
        assertThat(GeoDistance.isValidLongitude(-180.0)).isTrue()
    }

    @Test
    fun `mile to km and back round-trips`() {
        val km = GeoDistance.milesToKm(25.0)
        assertThat(km).isWithin(0.001).of(40.2336)
        assertThat(GeoDistance.kmToMiles(km)).isWithin(0.0001).of(25.0)
    }

    @Test
    fun `mergeUniqueById drops duplicates across multiple result lists, keeping first occurrence`() {
        data class Item(val id: String, val label: String)

        val listA = listOf(Item("1", "from-a"), Item("2", "from-a"))
        val listB = listOf(Item("2", "from-b"), Item("3", "from-b"))

        val merged = GeoDistance.mergeUniqueById(listOf(listA, listB)) { it.id }

        assertThat(merged.map { it.id }).containsExactly("1", "2", "3").inOrder()
        assertThat(merged.first { it.id == "2" }.label).isEqualTo("from-a")
    }

    @Test
    fun `mergeUniqueById handles empty input`() {
        val merged = GeoDistance.mergeUniqueById(emptyList<List<String>>()) { it }
        assertThat(merged).isEmpty()
    }
}
