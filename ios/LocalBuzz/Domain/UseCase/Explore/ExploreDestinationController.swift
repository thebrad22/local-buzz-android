import Foundation

/// Explore's own destination-selection orchestrator — deliberately separate
/// from Home's own location store. Browsing another city in Explore never
/// overwrites Home's active location or the user's onboarding-set default
/// unless the user explicitly confirms `setAsDefault`. Mirrors Android's
/// `domain.usecase.explore.ExploreDestinationController`.
struct ExploreDestinationController {
    let locationRepository: LocationRepository
    let exploreDestinationStore: ExploreDestinationStore
    let userRepository: UserRepository

    func activeDestination() async -> LocationSelection? {
        await exploreDestinationStore.loadActiveDestination()
    }

    func recentDestinations() async -> [LocationSelection] {
        await exploreDestinationStore.loadRecentDestinations()
    }

    /// Never requests runtime permission itself — the UI checks/requests
    /// permission separately.
    func useCurrentLocation() async -> LocationFetchResult {
        let result = await locationRepository.getCurrentDeviceLocation()
        if case .success(let selection) = result {
            await selectDestination(selection)
        }
        return result
    }

    func search(_ query: String) async -> DomainResult<[LocationSelection]> {
        await locationRepository.searchByQuery(query)
    }

    func resolveManual(city: String, state: String?, country: String, postalCode: String?) async -> LocationSelection {
        let selection = await locationRepository.resolveManual(city: city, state: state, country: country, postalCode: postalCode)
        await selectDestination(selection)
        return selection
    }

    func selectDestination(_ selection: LocationSelection) async {
        await exploreDestinationStore.saveActiveDestination(selection)
        await exploreDestinationStore.addRecentDestination(selection)
    }

    /// Reverts Explore's browsing location back to `defaultLocation` (the
    /// user's real onboarding-set default, or nil for a signed-out/no-default
    /// user) — never touches Home's own active location.
    func clearToDefault(_ defaultLocation: LocationSelection?) async {
        await exploreDestinationStore.clearActiveDestination()
        if let defaultLocation {
            await exploreDestinationStore.saveActiveDestination(defaultLocation)
        }
    }

    /// Writes the currently-active Explore destination into the user's real
    /// default location — the same write path Home's own "Set as Default"
    /// action uses, so both features converge on one source of truth.
    /// Requires an explicit confirmation from the UI before being called.
    func setAsDefault(uid: String) async -> DomainResult<Void> {
        guard let destination = await exploreDestinationStore.loadActiveDestination() else {
            return .failure(.validation(message: "No destination selected yet."))
        }
        let profileResult = await userRepository.getPrivateProfile(uid: uid)
        switch profileResult {
        case .success(let profile):
            return await userRepository.updatePrivateProfile(
                uid: uid,
                homeLocationLabel: destination.label,
                homeGeo: destination.geo,
                homeGeohash: destination.geohash,
                homeCity: destination.city,
                homeState: destination.state,
                homeCountry: destination.country,
                timezone: destination.timezone,
                searchRadiusMiles: profile.searchRadiusMiles,
                interests: profile.interests,
                notificationPreferences: profile.notificationPreferences,
                dateOfBirth: profile.dateOfBirth,
                gender: profile.gender
            )
        case .failure(let error):
            return .failure(error)
        }
    }
}
