import Foundation

/// The onboarding/Home/Explore-facing location abstraction. Mirrors
/// Android's `domain.repository.LocationRepository` and is
/// method-for-method identical to Chunk 4's `OnboardingLocationService`
/// (`Feature/Onboarding/OnboardingLocationService.swift`) — that protocol
/// was kept chunk-local with an explicit note that "a later chunk... should
/// promote this to `Domain/Repository/` if it needs the same capability
/// outside onboarding." Chunk 6 (Explore's `ExploreDestinationController`)
/// is exactly that later chunk. `DefaultOnboardingLocationService` now
/// conforms to both protocols — no behavior changed, just the promotion
/// Chunk 4 flagged.
protocol LocationRepository {
    func getCurrentDeviceLocation() async -> LocationFetchResult
    func searchByQuery(_ query: String) async -> DomainResult<[LocationSelection]>
    func resolveManual(city: String, state: String?, country: String, postalCode: String?) async -> LocationSelection
    func currentPermissionState() -> LocationPermissionState
}
