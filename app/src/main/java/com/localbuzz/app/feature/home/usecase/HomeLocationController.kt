package com.localbuzz.app.feature.home.usecase

import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.UserRepository
import javax.inject.Inject

/** Every outcome of "Use current location" — the onboarding-style sealed
 * result, not a generic error banner, since each case needs different UI
 * (e.g. permanently-denied deep-links to Settings). */
sealed interface HomeLocationOutcome {
    data class Selected(val selection: LocationSelection) : HomeLocationOutcome
    data object PermissionDenied : HomeLocationOutcome
    data object PermissionDeniedPermanently : HomeLocationOutcome
    data object ServicesDisabled : HomeLocationOutcome
    data object Unavailable : HomeLocationOutcome
    data object Timeout : HomeLocationOutcome
}

/**
 * Combines the "ChangeDiscoveryLocation"/"ChangeDiscoveryRadius" use cases
 * (`APP_SPEC.md`) into one cohesive class — location, radius, recents, and
 * "set as default" are tightly coupled orchestration around
 * [HomeLocationStore] + [LocationRepository], so splitting each into its own
 * single-method use-case class would only add ceremony (`HOME_FEED.md`
 * records this as a deliberate consolidation, matching the project's
 * existing preference for cohesive classes over one-class-per-verb).
 *
 * Every selection here updates the *active discovery location* only — the
 * onboarding-set default in `PrivateProfile` is untouched unless the caller
 * explicitly invokes [setAsDefault].
 */
class HomeLocationController @Inject constructor(
    private val locationRepository: LocationRepository,
    private val homeLocationStore: HomeLocationStore,
    private val userRepository: UserRepository,
) {
    suspend fun useCurrentLocation(): HomeLocationOutcome =
        when (val result = locationRepository.getCurrentDeviceLocation()) {
            is LocationFetchResult.Success -> {
                persistActive(result.selection)
                HomeLocationOutcome.Selected(result.selection)
            }
            LocationFetchResult.PermissionDenied -> HomeLocationOutcome.PermissionDenied
            LocationFetchResult.PermissionDeniedPermanently -> HomeLocationOutcome.PermissionDeniedPermanently
            LocationFetchResult.ServicesDisabled -> HomeLocationOutcome.ServicesDisabled
            LocationFetchResult.Unavailable -> HomeLocationOutcome.Unavailable
            LocationFetchResult.Timeout -> HomeLocationOutcome.Timeout
        }

    suspend fun search(query: String): DomainResult<List<LocationSelection>> =
        locationRepository.searchByQuery(query)

    suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?): LocationSelection {
        val selection = locationRepository.resolveManual(city, state, country, postalCode)
        persistActive(selection)
        return selection
    }

    suspend fun selectLocation(selection: LocationSelection) {
        persistActive(selection)
    }

    suspend fun changeRadius(radiusMiles: Int) {
        homeLocationStore.saveActiveRadiusMiles(radiusMiles.coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES))
    }

    /** Reverts to the onboarding-set default location — the caller re-reads
     * `PrivateProfile.homeGeo` on the next load once this clears. */
    suspend fun clearTemporaryLocation() {
        homeLocationStore.clearActiveLocation()
    }

    /**
     * The one explicit action that overwrites `PrivateProfile`'s home
     * location — reads the current profile first so every other field
     * (interests, notification preferences, optional details) is preserved
     * untouched, since [UserRepository.updatePrivateProfile] writes the
     * whole document, not a partial patch.
     */
    suspend fun setAsDefault(uid: String, selection: LocationSelection, radiusMiles: Int): DomainResult<Unit> {
        return when (val currentResult = userRepository.getPrivateProfile(uid)) {
            is DomainResult.Success -> {
                val current = currentResult.value
                userRepository.updatePrivateProfile(
                    uid = uid,
                    homeLocationLabel = selection.label,
                    homeGeo = selection.geo,
                    homeGeohash = selection.geohash,
                    homeCity = selection.city,
                    homeState = selection.state,
                    homeCountry = selection.country,
                    timezone = selection.timezone,
                    searchRadiusMiles = radiusMiles,
                    interests = current.interests,
                    notificationPreferences = current.notificationPreferences,
                    dateOfBirth = current.dateOfBirth,
                    gender = current.gender,
                )
            }
            is DomainResult.Failure -> currentResult
        }
    }

    suspend fun recentLocations(): List<LocationSelection> = homeLocationStore.loadRecentLocations()

    private suspend fun persistActive(selection: LocationSelection) {
        homeLocationStore.saveActiveLocation(selection)
        homeLocationStore.addRecentLocation(selection)
    }

    companion object {
        const val MIN_RADIUS_MILES = 1
        const val MAX_RADIUS_MILES = 100
        val PRESET_RADII_MILES = listOf(5, 10, 25, 50)
    }
}
