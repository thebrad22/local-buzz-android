package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.datasource.explore.ExploreDestinationStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.UserRepository
import kotlinx.coroutines.test.runTest
import org.junit.Test

private fun destination(label: String, geo: GeoLocation? = GeoLocation(30.2672, -97.7431)) = LocationSelection(
    label = label,
    geo = geo,
    geohash = "9v6mg",
    city = label,
    state = "TX",
    country = "US",
    postalCode = null,
    timezone = "America/Chicago",
    source = LocationSource.MANUAL,
    accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
)

private fun privateProfile(homeGeo: GeoLocation? = GeoLocation(39.7392, -104.9903)) = PrivateProfile(
    uid = "uid-1",
    schemaVersion = 1,
    dateOfBirth = null,
    gender = null,
    homeLocationLabel = "Denver, CO",
    homeGeo = homeGeo,
    homeGeohash = "9xj64fk",
    homeCity = "Denver",
    homeState = "CO",
    homeCountry = "US",
    timezone = "America/Denver",
    searchRadiusMiles = 25,
    interests = listOf("food"),
    notificationPreferences = NotificationPreferences(),
    recentLocationLabels = emptyList(),
    createdAt = null,
    updatedAt = null,
)

private class FakeLocationRepository : LocationRepository {
    var deviceLocationResult: LocationFetchResult = LocationFetchResult.Unavailable
    override suspend fun getCurrentDeviceLocation() = deviceLocationResult
    override suspend fun searchByQuery(query: String) = DomainResult.Success(emptyList<LocationSelection>())
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?) = destination(city)
    override fun currentPermissionState() = LocationPermissionState.NOT_REQUESTED
}

private class FakeExploreDestinationStore : ExploreDestinationStore {
    var active: LocationSelection? = null
    var recent: List<LocationSelection> = emptyList()
    override suspend fun loadActiveDestination() = active
    override suspend fun saveActiveDestination(selection: LocationSelection) {
        active = selection
    }
    override suspend fun clearActiveDestination() {
        active = null
    }
    override suspend fun loadRecentDestinations() = recent
    override suspend fun addRecentDestination(selection: LocationSelection) {
        recent = listOf(selection) + recent
    }
}

private class FakeUserRepository(var profile: DomainResult<PrivateProfile>) : UserRepository {
    var lastUpdateCall: Map<String, Any?>? = null
    override suspend fun getUserAccount(uid: String) = error("not needed")
    override fun observeUserAccount(uid: String) = error("not needed")
    override suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) = error("not needed")
    override suspend fun updateUserAccountSelfService(uid: String, displayName: String?, photoUrl: String?, onboardingComplete: Boolean?) =
        error("not needed")
    override suspend fun provisionUserIfMissing(displayName: String?) = error("not needed")
    override suspend fun updateLastActive(uid: String) = error("not needed")
    override suspend fun getPrivateProfile(uid: String) = profile
    override fun observePrivateProfile(uid: String) = error("not needed")
    override suspend fun createPrivateProfile(uid: String) = error("not needed")
    override suspend fun updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ): DomainResult<Unit> {
        lastUpdateCall = mapOf(
            "homeLocationLabel" to homeLocationLabel,
            "homeGeo" to homeGeo,
            "searchRadiusMiles" to searchRadiusMiles,
            "interests" to interests,
        )
        return DomainResult.Success(Unit)
    }
    override suspend fun completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ) = error("not needed")
}

class ExploreDestinationControllerTest {

    private val locationRepository = FakeLocationRepository()
    private val destinationStore = FakeExploreDestinationStore()
    private val userRepository = FakeUserRepository(DomainResult.Success(privateProfile()))
    private val controller = ExploreDestinationController(locationRepository, destinationStore, userRepository)

    @Test
    fun `active destination is independent of the user's default location`() = runTest {
        assertThat(controller.activeDestination()).isNull()

        controller.selectDestination(destination("Austin"))

        assertThat(controller.activeDestination()?.label).isEqualTo("Austin")
        // The user's actual default (their onboarding-set profile location) is untouched.
        assertThat((userRepository.profile as DomainResult.Success).value.homeLocationLabel).isEqualTo("Denver, CO")
    }

    @Test
    fun `selecting a destination also records it in recents`() = runTest {
        controller.selectDestination(destination("Austin"))
        controller.selectDestination(destination("Boulder"))

        val recents = controller.recentDestinations()
        assertThat(recents.map { it.label }).containsExactly("Boulder", "Austin").inOrder()
    }

    @Test
    fun `clearToDefault reverts the active destination to the provided default and clears the store otherwise`() = runTest {
        controller.selectDestination(destination("Austin"))
        val fallback = destination("Denver, CO", geo = GeoLocation(39.7392, -104.9903))

        controller.clearToDefault(fallback)

        assertThat(controller.activeDestination()?.label).isEqualTo("Denver, CO")
    }

    @Test
    fun `clearToDefault with no fallback leaves no active destination`() = runTest {
        controller.selectDestination(destination("Austin"))

        controller.clearToDefault(null)

        assertThat(controller.activeDestination()).isNull()
    }

    @Test
    fun `setAsDefault writes the active destination into the user's private profile, preserving other fields`() = runTest {
        controller.selectDestination(destination("Austin"))

        val result = controller.setAsDefault("uid-1")

        assertThat(result).isInstanceOf(DomainResult.Success::class.java)
        assertThat(userRepository.lastUpdateCall?.get("homeLocationLabel")).isEqualTo("Austin")
        assertThat(userRepository.lastUpdateCall?.get("interests")).isEqualTo(listOf("food"))
    }

    @Test
    fun `setAsDefault fails cleanly when no destination has been chosen yet`() = runTest {
        val result = controller.setAsDefault("uid-1")
        assertThat(result).isInstanceOf(DomainResult.Failure::class.java)
    }

    @Test
    fun `useCurrentLocation stores the resolved location as the active destination`() = runTest {
        locationRepository.deviceLocationResult = LocationFetchResult.Success(destination("Current Spot"))

        val outcome = controller.useCurrentLocation()

        assertThat(outcome).isInstanceOf(LocationFetchResult.Success::class.java)
        assertThat(controller.activeDestination()?.label).isEqualTo("Current Spot")
    }

    @Test
    fun `useCurrentLocation propagates a permission-denied outcome without changing the active destination`() = runTest {
        locationRepository.deviceLocationResult = LocationFetchResult.PermissionDenied

        val outcome = controller.useCurrentLocation()

        assertThat(outcome).isEqualTo(LocationFetchResult.PermissionDenied)
        assertThat(controller.activeDestination()).isNull()
    }
}
