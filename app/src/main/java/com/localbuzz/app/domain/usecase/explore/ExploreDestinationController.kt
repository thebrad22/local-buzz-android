package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.data.datasource.explore.ExploreDestinationStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.UserRepository
import javax.inject.Inject

/**
 * Explore's own destination-selection orchestrator -- deliberately separate
 * from `feature.home.usecase.HomeLocationController`/its `HomeLocationStore`.
 * Browsing another city in Explore never overwrites Home's active location
 * or the user's onboarding-set default (`PrivateProfile.homeGeo` etc)
 * unless the user explicitly confirms [setAsDefault].
 */
class ExploreDestinationController @Inject constructor(
    private val locationRepository: LocationRepository,
    private val exploreDestinationStore: ExploreDestinationStore,
    private val userRepository: UserRepository,
) {
    suspend fun activeDestination(): LocationSelection? = exploreDestinationStore.loadActiveDestination()

    suspend fun recentDestinations(): List<LocationSelection> = exploreDestinationStore.loadRecentDestinations()

    /** Never requests runtime permission itself -- the UI checks/requests
     * permission separately, matching [LocationRepository]'s own contract. */
    suspend fun useCurrentLocation(): LocationFetchResult {
        val result = locationRepository.getCurrentDeviceLocation()
        if (result is LocationFetchResult.Success) {
            selectDestination(result.selection)
        }
        return result
    }

    suspend fun search(query: String): DomainResult<List<LocationSelection>> = locationRepository.searchByQuery(query)

    suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?): LocationSelection {
        val selection = locationRepository.resolveManual(city, state, country, postalCode)
        selectDestination(selection)
        return selection
    }

    suspend fun selectDestination(selection: LocationSelection) {
        exploreDestinationStore.saveActiveDestination(selection)
        exploreDestinationStore.addRecentDestination(selection)
    }

    /** Reverts Explore's browsing location back to [defaultLocation] (the
     * user's real onboarding-set default, or `null` for a signed-out/
     * no-default user) -- never touches Home's own active location, which
     * Explore doesn't read or write at all. */
    suspend fun clearToDefault(defaultLocation: LocationSelection?) {
        exploreDestinationStore.clearActiveDestination()
        if (defaultLocation != null) {
            exploreDestinationStore.saveActiveDestination(defaultLocation)
        }
    }

    /** Writes the currently-active Explore destination into the user's real
     * default location ([UserRepository.updatePrivateProfile]) -- the same
     * write path `HomeLocationController.setAsDefault` uses, so both
     * features' "Set as Default" actions converge on one source of truth
     * ([com.localbuzz.app.domain.model.PrivateProfile]). Requires an
     * explicit confirmation from the UI before being called. */
    suspend fun setAsDefault(uid: String): DomainResult<Unit> {
        val destination = exploreDestinationStore.loadActiveDestination()
            ?: return DomainResult.Failure(DomainError.Validation("No destination selected yet."))
        return when (val profileResult = userRepository.getPrivateProfile(uid)) {
            is DomainResult.Success -> {
                val profile = profileResult.value
                userRepository.updatePrivateProfile(
                    uid = uid,
                    homeLocationLabel = destination.label,
                    homeGeo = destination.geo,
                    homeGeohash = destination.geohash,
                    homeCity = destination.city,
                    homeState = destination.state,
                    homeCountry = destination.country,
                    timezone = destination.timezone,
                    searchRadiusMiles = profile.searchRadiusMiles,
                    interests = profile.interests,
                    notificationPreferences = profile.notificationPreferences,
                    dateOfBirth = profile.dateOfBirth,
                    gender = profile.gender,
                )
            }
            is DomainResult.Failure -> profileResult
        }
    }
}
