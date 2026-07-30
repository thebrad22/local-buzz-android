import Foundation

/// Every outcome of "Use current location" — the onboarding-style enum, not
/// a generic error banner, since each case needs different UI (e.g.
/// permanently-denied deep-links to Settings). Mirrors Android's
/// `feature.home.usecase.HomeLocationOutcome`.
enum HomeLocationOutcome {
    case selected(LocationSelection)
    case permissionDenied
    case permissionDeniedPermanently
    case servicesDisabled
    case unavailable
    case timeout
}

/// Combines the "ChangeDiscoveryLocation"/"ChangeDiscoveryRadius" use cases
/// (`APP_SPEC.md`) into one cohesive type — location, radius, recents, and
/// "set as default" are tightly coupled orchestration around
/// `HomeLocationStore` + `LocationRepository`, so splitting each into its own
/// single-method use case would only add ceremony (`HOME_FEED.md` records
/// this as a deliberate consolidation, matching the project's existing
/// preference for cohesive classes over one-class-per-verb).
///
/// Every selection here updates the *active discovery location* only — the
/// onboarding-set default in `PrivateProfile` is untouched unless the caller
/// explicitly invokes `setAsDefault`. Mirrors Android's
/// `feature.home.usecase.HomeLocationController`.
struct HomeLocationController {
    static let minRadiusMiles = 1
    static let maxRadiusMiles = 100
    static let presetRadiiMiles = [5, 10, 25, 50]

    let locationRepository: LocationRepository
    let homeLocationStore: HomeLocationStore
    let userRepository: UserRepository

    func useCurrentLocation() async -> HomeLocationOutcome {
        switch await locationRepository.getCurrentDeviceLocation() {
        case .success(let selection):
            await persistActive(selection)
            return .selected(selection)
        case .permissionDenied: return .permissionDenied
        case .permissionDeniedPermanently: return .permissionDeniedPermanently
        case .servicesDisabled: return .servicesDisabled
        case .unavailable: return .unavailable
        case .timeout: return .timeout
        }
    }

    func search(_ query: String) async -> DomainResult<[LocationSelection]> {
        await locationRepository.searchByQuery(query)
    }

    func resolveManual(city: String, state: String?, country: String, postalCode: String?) async -> LocationSelection {
        let selection = await locationRepository.resolveManual(city: city, state: state, country: country, postalCode: postalCode)
        await persistActive(selection)
        return selection
    }

    func selectLocation(_ selection: LocationSelection) async {
        await persistActive(selection)
    }

    func changeRadius(_ radiusMiles: Int) async {
        await homeLocationStore.saveActiveRadiusMiles(min(max(radiusMiles, Self.minRadiusMiles), Self.maxRadiusMiles))
    }

    /// Reverts to the onboarding-set default location — the caller re-reads
    /// `PrivateProfile.homeGeo` on the next load once this clears.
    func clearTemporaryLocation() async {
        await homeLocationStore.clearActiveLocation()
    }

    /// The one explicit action that overwrites `PrivateProfile`'s home
    /// location — reads the current profile first so every other field
    /// (interests, notification preferences, optional details) is preserved
    /// untouched, since `UserRepository.updatePrivateProfile` writes the
    /// whole document, not a partial patch.
    func setAsDefault(uid: String, selection: LocationSelection, radiusMiles: Int) async -> DomainResult<Void> {
        let currentResult = await userRepository.getPrivateProfile(uid: uid)
        switch currentResult {
        case .success(let current):
            return await userRepository.updatePrivateProfile(
                uid: uid,
                homeLocationLabel: selection.label,
                homeGeo: selection.geo,
                homeGeohash: selection.geohash,
                homeCity: selection.city,
                homeState: selection.state,
                homeCountry: selection.country,
                timezone: selection.timezone,
                searchRadiusMiles: radiusMiles,
                interests: current.interests,
                notificationPreferences: current.notificationPreferences,
                dateOfBirth: current.dateOfBirth,
                gender: current.gender
            )
        case .failure(let error):
            return .failure(error)
        }
    }

    func recentLocations() async -> [LocationSelection] {
        await homeLocationStore.loadRecentLocations()
    }

    private func persistActive(_ selection: LocationSelection) async {
        await homeLocationStore.saveActiveLocation(selection)
        await homeLocationStore.addRecentLocation(selection)
    }
}
