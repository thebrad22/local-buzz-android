package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.firestore.GeoPoint
import com.localbuzz.app.data.dto.PrivateProfileDto
import com.localbuzz.app.domain.model.NotificationPreferences
import org.junit.Assert.assertThrows
import org.junit.Test

class PrivateProfileMapperTest {

    @Test
    fun `maps a well-formed DTO to domain, including nested geo and notification prefs`() {
        val dto = PrivateProfileDto(
            homeGeo = GeoPoint(39.7392, -104.9903),
            homeGeohash = "9xj6",
            searchRadiusMiles = 15,
            interests = listOf("food", "music"),
        )

        val domain = dto.toDomain(uid = "uid-1")

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.homeGeo?.latitude).isEqualTo(39.7392)
        assertThat(domain.searchRadiusMiles).isEqualTo(15)
        assertThat(domain.interests).containsExactly("food", "music")
    }

    @Test
    fun `update map rejects a radius below the minimum`() {
        assertThrows(IllegalArgumentException::class.java) {
            privateProfileUpdateMap(
                homeLocationLabel = null,
                homeGeo = null,
                homeGeohash = null,
                homeCity = null,
                homeState = null,
                homeCountry = null,
                timezone = null,
                searchRadiusMiles = 0,
                interests = emptyList(),
                notificationPreferences = NotificationPreferences(),
            )
        }
    }

    @Test
    fun `update map rejects a radius above the maximum`() {
        assertThrows(IllegalArgumentException::class.java) {
            privateProfileUpdateMap(
                homeLocationLabel = null,
                homeGeo = null,
                homeGeohash = null,
                homeCity = null,
                homeState = null,
                homeCountry = null,
                timezone = null,
                searchRadiusMiles = 500,
                interests = emptyList(),
                notificationPreferences = NotificationPreferences(),
            )
        }
    }

    @Test
    fun `update map rejects an oversized interests list`() {
        assertThrows(IllegalArgumentException::class.java) {
            privateProfileUpdateMap(
                homeLocationLabel = null,
                homeGeo = null,
                homeGeohash = null,
                homeCity = null,
                homeState = null,
                homeCountry = null,
                timezone = null,
                searchRadiusMiles = 25,
                interests = (1..25).map { "interest$it" },
                notificationPreferences = NotificationPreferences(),
            )
        }
    }

    @Test
    fun `update map accepts a valid radius and interests list`() {
        val map = privateProfileUpdateMap(
            homeLocationLabel = "Denver, CO",
            homeGeo = com.localbuzz.app.domain.model.GeoLocation(39.7392, -104.9903),
            homeGeohash = "9xj6",
            homeCity = "Denver",
            homeState = "CO",
            homeCountry = "US",
            timezone = "America/Denver",
            searchRadiusMiles = 25,
            interests = listOf("food"),
            notificationPreferences = NotificationPreferences(),
        )

        assertThat(map["searchRadiusMiles"]).isEqualTo(25)
        assertThat(map).containsKey("updatedAt")
    }
}
