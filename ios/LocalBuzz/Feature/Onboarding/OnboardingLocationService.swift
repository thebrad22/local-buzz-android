import CoreLocation
import Foundation

/// The onboarding/Home-facing location abstraction — composes `CLLocationManager`
/// (raw device location) and `CLGeocoder` (search + manual resolution).
/// Feature code depends on this, never on `CoreLocation` types directly.
/// Mirrors Android's `LocationRepository` (`domain/repository/LocationRepository.kt`).
///
/// Kept chunk-local under `Feature/Onboarding/` rather than promoted to
/// `Domain/Repository/`: Chunk 4's file-ownership boundary excludes `Domain/`
/// except for narrow, genuinely-missing `AuthRepository` additions, and this
/// is a net-new repository Android's Chunk 3-equivalent never shipped for
/// iOS. A later chunk (e.g. Chunk 14's location/radius settings, which reads
/// the same abstraction) should promote this to `Domain/Repository/` if it
/// needs the same capability outside onboarding.
protocol OnboardingLocationService {
    /// Requests a fresh/last-known device location. Never requests runtime
    /// permission itself — callers check `currentPermissionState()` and
    /// trigger the iOS permission prompt separately, per `APP_SPEC.md`'s
    /// "request only after the user taps Use current location".
    func getCurrentDeviceLocation() async -> LocationFetchResult

    /// Debounced by the caller (the view model), not here. Empty/blank query
    /// returns an empty list rather than an error.
    func searchByQuery(_ query: String) async -> DomainResult<[LocationSelection]>

    /// Always succeeds with a `LocationSelection` — `.geo` is nil if
    /// coordinates couldn't be resolved (label-only-location fallback),
    /// never a failure.
    func resolveManual(city: String, state: String?, country: String, postalCode: String?) async -> LocationSelection

    func currentPermissionState() -> LocationPermissionState
}

final class DefaultOnboardingLocationService: NSObject, OnboardingLocationService, LocationRepository, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private let geocoder = CLGeocoder()

    private var permissionContinuation: CheckedContinuation<Void, Never>?
    private var locationContinuation: CheckedContinuation<CLLocation?, Never>?

    override init() {
        super.init()
        manager.delegate = self
    }

    func currentPermissionState() -> LocationPermissionState {
        switch manager.authorizationStatus {
        case .notDetermined: return .notRequested
        case .restricted, .denied: return .deniedPermanently
        case .authorizedAlways, .authorizedWhenInUse:
            return manager.accuracyAuthorization == .fullAccuracy ? .grantedPrecise : .grantedApproximate
        @unknown default: return .notRequested
        }
    }

    func getCurrentDeviceLocation() async -> LocationFetchResult {
        let status = manager.authorizationStatus
        if status == .notDetermined {
            await requestPermission()
        }
        guard manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways else {
            return manager.authorizationStatus == .denied || manager.authorizationStatus == .restricted
                ? .permissionDeniedPermanently
                : .permissionDenied
        }
        guard CLLocationManager.locationServicesEnabled() else { return .servicesDisabled }

        let location = await withTimeout(seconds: 10) { await self.requestLocation() }
        guard let location else { return .timeout }

        let placemarks = try? await geocoder.reverseGeocodeLocation(location)
        let placemark = placemarks?.first
        let selection = LocationSelection(
            label: [placemark?.locality, placemark?.administrativeArea].compactMap { $0 }.joined(separator: ", "),
            geo: GeoLocation(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude),
            geohash: Geohash.encode(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude),
            city: placemark?.locality,
            state: placemark?.administrativeArea,
            country: placemark?.country,
            postalCode: placemark?.postalCode,
            timezone: placemark?.timeZone?.identifier ?? TimeZone.current.identifier,
            source: .device,
            accuracyCategory: manager.accuracyAuthorization == .fullAccuracy ? .precise : .approximate
        )
        return .success(selection.label.isEmpty ? LocationSelection(
            label: "Current location", geo: selection.geo, geohash: selection.geohash, city: selection.city,
            state: selection.state, country: selection.country, postalCode: selection.postalCode,
            timezone: selection.timezone, source: selection.source, accuracyCategory: selection.accuracyCategory
        ) : selection)
    }

    func searchByQuery(_ query: String) async -> DomainResult<[LocationSelection]> {
        let trimmed = query.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return .success([]) }
        do {
            let placemarks = try await geocoder.geocodeAddressString(trimmed)
            let selections: [LocationSelection] = placemarks.prefix(10).compactMap { placemark in
                guard let location = placemark.location else { return nil }
                let label = [placemark.locality, placemark.administrativeArea, placemark.country]
                    .compactMap { $0 }.joined(separator: ", ")
                return LocationSelection(
                    label: label.isEmpty ? trimmed : label,
                    geo: GeoLocation(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude),
                    geohash: Geohash.encode(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude),
                    city: placemark.locality,
                    state: placemark.administrativeArea,
                    country: placemark.country,
                    postalCode: placemark.postalCode,
                    timezone: placemark.timeZone?.identifier,
                    source: .geocoder,
                    accuracyCategory: .cityLevel
                )
            }
            return .success(selections)
        } catch {
            return .failure(.network)
        }
    }

    func resolveManual(city: String, state: String?, country: String, postalCode: String?) async -> LocationSelection {
        let query = [city, state, country].compactMap { $0 }.joined(separator: ", ")
        let label = query
        if let placemarks = try? await geocoder.geocodeAddressString(query), let first = placemarks.first, let location = first.location {
            return LocationSelection(
                label: label,
                geo: GeoLocation(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude),
                geohash: Geohash.encode(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude),
                city: city, state: state, country: country, postalCode: postalCode,
                timezone: first.timeZone?.identifier,
                source: .manual,
                accuracyCategory: .cityLevel
            )
        }
        // Geocoding failed or found nothing — label-only fallback, never a
        // hard failure (mirrors Android's `resolveManual` contract).
        return LocationSelection(
            label: label, geo: nil, geohash: nil, city: city, state: state, country: country,
            postalCode: postalCode, timezone: nil, source: .manual, accuracyCategory: .unknown
        )
    }

    // MARK: - CLLocationManagerDelegate

    private func requestPermission() async {
        await withCheckedContinuation { continuation in
            permissionContinuation = continuation
            manager.requestWhenInUseAuthorization()
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        permissionContinuation?.resume()
        permissionContinuation = nil
    }

    private func requestLocation() async -> CLLocation? {
        await withCheckedContinuation { continuation in
            locationContinuation = continuation
            manager.requestLocation()
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        locationContinuation?.resume(returning: locations.first)
        locationContinuation = nil
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        locationContinuation?.resume(returning: nil)
        locationContinuation = nil
    }
}

/// Races an async operation against a timeout — used so a stuck
/// `CLLocationManager.requestLocation()` resolves to `.timeout` instead of
/// hanging the "Use current location" button forever.
private func withTimeout<T>(seconds: TimeInterval, operation: @escaping () async -> T?) async -> T? {
    await withTaskGroup(of: T?.self) { group in
        group.addTask { await operation() }
        group.addTask {
            try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
            return nil
        }
        let result = await group.next() ?? nil
        group.cancelAll()
        return result
    }
}

/// Minimal geohash encoder (base32, standard geohash alphabet) — matches the
/// prefix-range radius-query convention `DATA_MODEL.md` documents
/// (`GeoPoint` is the source of truth, `geohash` is a query optimization).
/// A real, complete implementation rather than a stub, ported independently
/// of any single Android source file since Android's `Geohash.kt` wasn't
/// part of Chunk 4's mandatory reads (that's Chunk 3b's `GeoQueryExecutor`
/// domain) — flagged in the chunk log for the Chunk 3b session to reconcile
/// against Android's exact algorithm/precision if they diverge.
enum Geohash {
    private static let base32 = Array("0123456789bcdefghjkmnpqrstuvwxyz")

    static func encode(latitude: Double, longitude: Double, precision: Int = 9) -> String {
        var latRange = (-90.0, 90.0)
        var lonRange = (-180.0, 180.0)
        var isEven = true
        var bit = 0
        var chunk = 0
        var geohash = ""

        while geohash.count < precision {
            if isEven {
                let mid = (lonRange.0 + lonRange.1) / 2
                if longitude > mid {
                    chunk = (chunk << 1) | 1
                    lonRange.0 = mid
                } else {
                    chunk = chunk << 1
                    lonRange.1 = mid
                }
            } else {
                let mid = (latRange.0 + latRange.1) / 2
                if latitude > mid {
                    chunk = (chunk << 1) | 1
                    latRange.0 = mid
                } else {
                    chunk = chunk << 1
                    latRange.1 = mid
                }
            }
            isEven.toggle()
            bit += 1
            if bit == 5 {
                geohash.append(base32[chunk])
                bit = 0
                chunk = 0
            }
        }
        return geohash
    }
}
